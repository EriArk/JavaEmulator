#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Record a built-in Epoch puzzle run, then restore it in a fresh Linux process."""
import argparse
from hashlib import file_digest, sha256
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory

from test import Core, EXTERNAL, mask, write_command


GOAL = 'ABCDEFGHIJK.'
SHUFFLE = 'E.JKIADCFGBH'
CHECKPOINT = 'EAC.IGJDFBKH'
PREFIX = 'LLURDRUULDDL'
FINISH = 'UURDRURDDLUULL'
# The pad moves a tile towards the hole. Offsets locate the tile, not its destination.
KEYS = {'U': (4, 0, 1), 'D': (5, 0, -1), 'L': (6, 1, 0), 'R': (7, -1, 0)}
STRIDE = 75 * 4
HEADER = 8 * STRIDE


def cells(frame):
    """Fingerprint the 15 x 15 interiors, excluding grid lines and the time display."""
    for y in (13, 29, 45):
        for x in (6, 22, 38, 54):
            top = y * STRIDE + x * 4
            tile = b''.join(frame[i:i + 60] for i in range(top, top + 15 * STRIDE, STRIDE))
            yield sha256(tile).hexdigest()


def read_board(frame, alphabet):
    return ''.join(alphabet.get(cell, '?') for cell in cells(frame))


def slide(board, key):
    hole = board.index('.')
    y, x = divmod(hole, 4)
    _, dx, dy = KEYS[key]
    if not (0 <= x + dx < 4 and 0 <= y + dy < 3):
        return board
    tile = hole + 4 * dy + dx
    result = list(board)
    result[hole], result[tile] = board[tile], '.'
    return ''.join(result)


class Puzzle:
    def __init__(self, core, alphabet, start):
        self.core = core
        self.alphabet = alphabet
        self.index = start
        self.video = sha256()
        self.audio = sha256()

    def step(self, buttons=0):
        self.core.step(buttons, self.core.frame, self.core.pcm)
        self.index += 1
        frame = self.core.frame.raw
        self.video.update(frame)
        self.audio.update(self.core.pcm.raw)
        return frame

    def move(self, key):
        frame = self.core.frame.raw
        before = read_board(frame, self.alphabet)
        expected = slide(before, key)
        assert expected != before, (self.index, key, before)
        changed = {before.index('.'), expected.index('.')}
        settled = None
        for tick in range(80):
            previous = frame
            frame = self.step(1 << KEYS[key][0] if tick < 24 else 0)
            if frame[HEADER:] == previous[HEADER:]:
                continue
            actual = read_board(frame, self.alphabet)
            # Partial redraws may affect only the source and destination.
            assert all(actual[i] == before[i] for i in range(12) if i not in changed), (
                self.index, before, key, actual)
            if settled is not None:
                assert actual == expected, (self.index, actual, expected)
            elif actual == expected:
                settled = self.index
            elif '?' not in actual:
                assert actual == before, (self.index, before, key, actual, expected)
        actual = read_board(frame, self.alphabet)
        assert actual == expected and settled is not None, (self.index, key, actual, expected)
        print(f'{settled:4} {key} {actual[before.index(".")]} {actual}')


def start(core):
    for n in range(240):
        core.step(mask('puzzle', n), core.frame, core.pcm)
        if n == 179:
            # Visually identified ordered board before Start on this firmware.
            assert sha256(core.frame.raw).hexdigest() == (
                'e4b45c235fb9c4b998fe39f9494a7802f1e827e4e6d3abd1c4f98bca138086ef')
            alphabet = dict(zip(cells(core.frame.raw), GOAL))
            assert len(alphabet) == 12
    assert read_board(core.frame.raw, alphabet) == SHUFFLE
    print(' 239 shuffle', SHUFFLE)
    game = Puzzle(core, alphabet, 239)
    for key in PREFIX:
        game.move(key)
    assert game.index == 1199 and read_board(core.frame.raw, alphabet) == CHECKPOINT
    return alphabet


def continue_game(core, alphabet):
    game = Puzzle(core, alphabet, 1199)
    first = game.step()
    assert read_board(first, alphabet) == CHECKPOINT
    print('1200 neutral', CHECKPOINT)
    # No tile to the right. The clock should advance while the grid stays still.
    assert slide(CHECKPOINT, 'L') == CHECKPOINT
    for tick in range(79):
        frame = game.step(1 << KEYS['L'][0] if tick < 24 else 0)
        assert frame[HEADER:] == first[HEADER:], game.index
    assert first[:HEADER] != frame[:HEADER]
    print('1279 blocked L', read_board(frame, alphabet))
    # Retrace two moves with the pad, then redo them without reloading.
    for key in 'RUDL':
        game.move(key)
    assert read_board(core.frame.raw, alphabet) == CHECKPOINT
    for key in FINISH:
        game.move(key)
    solved = core.frame.raw
    assert read_board(solved, alphabet) == GOAL
    for _ in range(120):
        assert game.step() == solved, game.index
    print(game.index, 'unchanged for 120 frames', GOAL)
    return dict(frames=game.index - 1199, video=game.video.hexdigest(),
                pcm=game.audio.hexdigest(), final=sha256(core.save()).hexdigest())


def check(core, mode, folder):
    path = folder / 'puzzle.v1'
    report = folder / 'reference.json'
    if mode == 'record':
        folder.mkdir(mode=0o700)
        alphabet = start(core)
        state = core.save()
        assert len(state) == 3024 and int.from_bytes(state[4:8], 'little') == 1
        assert int.from_bytes(state[12:16], 'little') == 0xee1ea65d and state[16:24] == bytes(8)
        path.write_bytes(state)
        result = continue_game(core, alphabet)
        reference = dict(alphabet=alphabet, slot=sha256(state).hexdigest(), result=result)
        report.write_text(json.dumps(reference, indent=2) + '\n')
    else:
        reference = json.loads(report.read_text())
        state = path.read_bytes()
        assert sha256(state).hexdigest() == reference['slot']
        assert core.load(state) and core.save() == state
        result = continue_game(core, reference['alphabet'])
        assert result == reference['result'], (result, reference['result'])
    print(mode, 'pid', os.getpid(), 'slot', reference['slot'])
    print(json.dumps(result, sort_keys=True))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=('record', 'restore'))
    parser.add_argument('folder', type=Path, help='new private probe directory for record, same for restore')
    parser.add_argument('--lib', type=Path, required=True, help='verified portable Linux player')
    parser.add_argument('--boot', type=Path, required=True, help='authorized local egpcboot.bin')
    args = parser.parse_args()
    if not __debug__:
        parser.error('checks require Python assertions')
    with args.boot.open('rb') as firmware:
        if file_digest(firmware, 'sha256').hexdigest() != EXTERNAL['egpcboot.bin']:
            parser.error('unexpected Epoch system image')
    with TemporaryDirectory() as tmp:
        cmd = Path(tmp) / 'puzzle.portable'
        write_command(cmd, 'gamepock', args.boot.resolve(), None)
        player = Core(args.lib.resolve())
        assert player.open(cmd)
        try:
            check(player, args.mode, args.folder)
        finally:
            player.close()
