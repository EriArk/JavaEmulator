#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""One short, offline slice of the two pinned games. See replay.sh."""
from hashlib import sha256
from pathlib import Path
import os
import sys
from zlib import crc32

from check import Phone

GAMES = {
    'alien': (63, b'alienblaster', '4162a2859920ffb9b444a49d8dfe600ddc0f68fa65d8c8310dc60d32f1146f74'),
    'quest13': (64, b'/usr/bin/questtoofar.sh',
                'b3aa506f5e084430f6cd948b88c3f3429efc80fe9ff3d55d472c1b92c0c1ea09'),
}


def taps(symbol, *ticks):
    return [(t+up, -symbol if up else symbol) for t in ticks for up in (0, 1)]


# Name, ticks, SDL key transitions, expected new presentations and final panel.
TRIALS = {
    'alien': [
        ('menu', 10, [], 4, 'f9df9f41'),
        ('difficulty', 14, taps(271, 0, 7), 4, 'a419360f'),
        ('flight', 11, [(0, 271), (3, -271)], 8, '39090622'),
        ('neutral', 10, [], 10, None),
        ('fire', 10, [(0, 275), (0, 306), (8, -275), (8, -306)], 10, '5abfc39a'),
    ],
    'quest13': [
        ('start', 32, [], 0, '-'),
        *[(f'init{i}', 48, [], 0, '-') for i in range(4)],
        ('title', 48, [], 1, '9b12d67e'),
        ('cave', 43, taps(32, 0, 28), 2, 'b767e678'),
        ('map', 50, taps(273, 0, 11, 22, 33, 44), 4, '8996b289'),
        ('encounter', 38, taps(273, 0, 11, 22, 33), 5, '18189acd'),
    ]
}


def require(ok, detail):
    if not ok:
        raise AssertionError(detail)


def replay(folder, output, game, index):
    shelf, entry, digest = GAMES[game]
    card = folder / (game + '.deb')
    require(card.stat().st_size <= 32 << 20 and sha256(card.read_bytes()).hexdigest() == digest,
            f'Unexpected {game} package')
    work = output / game
    work.mkdir(exist_ok=True)
    p = Phone(shelf, card, work, entry)
    require(p.open(), p.lib.error())
    trials = TRIALS[game]
    repeat = index == len(trials)
    name, ticks, keys, count, expected = trials[-1 if repeat else index]
    previous = work / 'panel.txt'
    try:
        def panel():
            return f'{crc32(p.screen):08x}' if p.lib.screen(p.screen, len(p.screen)) else '-'

        if index:
            require(p.lib.checkpoint(False), 'Could not read the previous process state')
            require(panel() == previous.read_text(), f'{name} failed to restore the panel')
            require(p.lib.presented() == 0, 'Restore counted as a new frame')
        frames, audio, peak = [], 0, 0
        for tick in range(ticks):
            for at, key in keys:
                if tick == at:
                    p.lib.key(abs(key), key > 0)
            if p.step():
                frames.append((tick, f'{crc32(p.screen):08x}'))
            audio = crc32(p.pcm, audio)
            peak = max(peak, max(p.pcm), -min(p.pcm))
        screen = panel()
        report = f'{name} ticks={ticks} new={len(frames)} panel={screen} peak={peak} pcm={audio:08x}'
        print(game, report, 'repeat' if repeat else '', flush=True)
        require(p.lib.presented() == len(frames) == count, frames)
        require(expected is None or screen == expected, frames)
        require((peak > 0) == (shelf == 63), 'Unexpected PCM activity')
        record = work / (name + '.txt')
        trace = f'{report}\n{frames}\n'
        if repeat:
            require(record.read_text() == trace, 'Non-repeatable frame or audio sequence')
            return
        record.write_text(trace)
        if name == 'fire':
            neutral = (work / 'neutral.txt').read_text().splitlines()[0]
            require('panel=' + screen not in neutral, 'Same panel with and without controls')
            require(f'pcm={audio:08x}' not in neutral, 'Same audio with and without fire')
        if screen != '-' and os.getenv('NOKIA_CAPTURES') == '1':
            from PIL import Image
            Image.frombytes('RGBA', (p.width, 480), bytes(p.screen), 'raw', 'BGRA').save(work / (name+'.png'))
        if name != 'neutral' and index < len(trials)-1:
            require(p.lib.checkpoint(True), 'Could not save the next process state')
            previous.write_text(screen)
    finally:
        require(p.lib.close(), p.lib.error())


if __name__ == '__main__':
    replay(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3], int(sys.argv[4]))
