#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Play a finite series of turns or compare a Bellwake run across two processes."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import sys
from tempfile import TemporaryDirectory

import bellwake as art

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from test import Core, write_command


# Machine key IDs, after the frontend swap. S is Start.
MASK = dict(R=128, L=64, D=32, U=16, A=1, B=256, S=8)
HEADS = [art.heading(i) for i in range(4)]
COUNTERS = [art.inverse(art.text(f'{i:02}', 10)) for i in range(33)]
CAPTIONS = [art.inverse(art.text(line, 61)) for line in art.PROMPTS]
TILES = dict(zip(map(art.columns, art.TILES), '.#|=oH@'))
INK = {0x85968e: 0, 0x1b2022: 1}


def read_lcd(frame):
    """Recognize only the guest's pixels, using its artwork as a dictionary."""
    bits = bytes(INK[p] for p in memoryview(frame).cast('I'))
    pages = [bytes(sum(bits[y * 61 + x] << (y % 8) for y in range(top, top + 8))
                   for x in range(61)) for top in range(0, 64, 8)]
    score = HEADS.index(pages[0][:51])
    left = COUNTERS.index(pages[0][51:])
    prompt = art.PROMPTS[CAPTIONS.index(pages[-1])]
    chart = ''
    for page in pages[1:7]:
        assert page[:2] == b'\xff\0' and page[-3:] == b'\0\0\xff'
        chart += ''.join(TILES[page[x:x + 8]] for x in range(2, 58, 8))
    assert chart.count('@') == 1
    y, x = divmod(chart.index('@'), 7)
    return f'{chr(65 + x)}{y + 1}', score, left, prompt, chart


def show(frame):
    pixels = memoryview(frame).cast('I')
    for y in range(0, 64, 2):
        print(''.join(' ▀▄█'[INK[pixels[y * 61 + x]] + 2 * INK[pixels[(y + 1) * 61 + x]]]
                      for x in range(61)))
    pos, score, left, prompt, _ = read_lcd(frame)
    print(f'{pos}  |  {score}/3 bells  |  {left} strokes left  |  {prompt}')


def step(core, keys):
    core.step(sum(MASK[k] for k in keys), core.frame, core.pcm)
    return core.frame.raw, core.pcm.raw


def play(core, keys):
    # Finite input only. An empty string shows the opening screen.
    step(core, '')
    for key in keys:
        for buttons in (key, key, key, key, '', ''):
            step(core, buttons)
    show(core.frame.raw)


class Trial:
    def __init__(self, core, folder, recording):
        self.core = core
        self.folder = folder
        self.recording = recording
        self.video = bytearray()
        self.audio = bytearray()

    def evidence(self, name, data):
        path = self.folder / name
        if self.recording:
            with path.open('xb') as f:
                f.write(data)
        else:
            assert path.read_bytes() == data, name
        print(name, len(data), sha256(data).hexdigest())

    def hold(self, keys, count):
        for _ in range(count):
            frame, pcm = step(self.core, keys)
            assert set(memoryview(pcm).cast('I')) <= {0, 0x40004000}
            self.video.extend(frame)
            self.audio.extend(pcm)

    def check(self, keys, pos, score, left, prompt, name=None):
        frame = self.core.frame.raw
        seen = read_lcd(frame)
        # Independent route landmarks. Both sluices and every unoccupied
        # cell must agree, including cells the boat has just vacated.
        rows = ['..1#..2', '.#.h.#.', '...#...', '##.#.#.', '...l..3', 'H..#..#']
        chart = ''.join(rows).replace('h', '=' if score % 2 else '|')
        chart = chart.replace('l', '|' if score % 2 else '=')
        for i in range(1, 4):
            chart = chart.replace(str(i), 'o' if i > score else '.')
        n = (int(pos[1]) - 1) * 7 + ord(pos[0]) - 65
        chart = chart[:n] + '@' + chart[n + 1:]
        expected = pos, score, left, prompt, chart
        assert seen == expected, (keys, seen, expected)
        print(f'{len(self.audio) // 3200:3} {keys:8}', *seen)
        if name:
            self.evidence(name + '.xrgb', frame)

    def turns(self, keys, pos, score, left, prompt='FIND BELLS', name=None, pulses=0):
        start = len(self.audio)
        for key in keys:
            self.hold(key, 4)
            self.hold('', 2)
        self.check(keys, pos, score, left, prompt, name)
        # Both channels are identical. One low-to-high transition per period.
        samples = memoryview(self.audio)[start:].cast('I')
        rises = sum(a == 0 and b != 0 for a, b in zip(samples, samples[1:]))
        assert rises == pulses and not samples[-1], (keys, rises, pulses)

    def opening(self):
        self.hold('', 1)
        self.check('boot', 'A6', 0, 32, 'FIND BELLS', 'opening')
        self.turns('B', 'A6', 0, 32, 'NO UNDO', pulses=8)
        self.turns('L', 'A6', 0, 32, 'REEF!', pulses=8)
        self.turns('R', 'B6', 0, 31)
        self.turns('A', 'B6', 0, 31, 'NO BELL', pulses=8)
        self.turns('RUUUU', 'C2', 0, 26)
        self.turns('R', 'C2', 0, 26, 'GATE SHUT', 'closed', 8)
        self.turns('U', 'C1', 0, 25, 'A RING  B UNDO', 'bell')
        self.turns('A', 'C1', 1, 25, name='high', pulses=24)
        self.turns('A', 'C1', 1, 25, 'NO BELL', pulses=8)
        self.turns('B', 'C1', 0, 25, 'A RING  B UNDO')
        self.turns('A', 'C1', 1, 25, pulses=24)
        self.turns('DR', 'D2', 1, 23)
        self.turns('RUR', 'F1', 1, 20)
        self.hold('R', 1)
        self.check('R', 'G1', 1, 19, 'A RING  B UNDO')
        self.hold('RA', 1)
        self.check('R+A', 'G1', 2, 19, 'FIND BELLS', 'second')
        assert any(self.audio[-3200:])
        self.evidence('before.pcm', self.audio)
        return self.core.save()

    def finish(self):
        # The loaded press is still down. Finish the same tone and release
        # Right first. Neither key may retrigger a move or a failed ring.
        self.hold('RA', 3)
        self.hold('A', 1)
        self.hold('', 1)
        self.check('held', 'G1', 2, 19, 'FIND BELLS')
        assert self.video[:15616] == (self.folder / 'second.xrgb').read_bytes()
        assert any(self.audio[:3200]) and not any(self.audio[6400:])
        note = (self.folder / 'before.pcm').read_bytes()[-3200:] + self.audio
        samples = memoryview(note).cast('I')
        assert sum(a == 0 and b != 0 for a, b in zip(samples, samples[1:])) == 30
        self.turns('DDDD', 'G5', 2, 15, 'A RING  B UNDO')
        self.turns('A', 'G5', 3, 15, 'BACK TO PORT', 'third', 36)
        self.turns('LL', 'E5', 3, 13, 'BACK TO PORT')
        self.turns('L', 'E5', 3, 13, 'GATE SHUT', pulses=8)
        self.turns('UUULL', 'C2', 3, 8, 'BACK TO PORT')
        self.turns('DDDDL', 'B6', 3, 3, 'BACK TO PORT')
        self.turns('RL', 'B6', 3, 1, 'BACK TO PORT')
        self.turns('U', 'B5', 3, 0, 'DRY! B UNDO', 'dry')
        self.turns('L', 'B5', 3, 0, 'DRY! B UNDO')
        self.turns('B', 'B6', 3, 1, 'BACK TO PORT', 'undo')
        self.turns('L', 'A6', 3, 0, 'WIN!  START', 'win', 78)
        self.evidence('win.v1', self.core.save())
        self.turns('R', 'A6', 3, 0, 'WIN!  START')
        self.turns('S', 'A6', 0, 32, name='reset')
        assert self.core.frame.raw == (self.folder / 'opening.xrgb').read_bytes()
        self.turns('RRUR', 'D5', 0, 28)
        self.evidence('suffix.xrgb', self.video)
        self.evidence('suffix.pcm', self.audio)
        self.evidence('final.v1', self.core.save())


def run(core, args):
    if args.mode == 'play':
        play(core, args.keys)
        return
    recording = args.mode == 'record'
    check = Trial(core, args.session, recording)
    if recording:
        args.session.mkdir()
        state = check.opening()
    else:
        state = (args.session / 'checkpoint.v1').read_bytes()
        assert core.load(state) and core.save() == state
    assert len(state) == 3836 and state[:12] == b'PCKT\1\0\0\0\3\0\0\0'
    check.evidence('checkpoint.v1', state)
    Trial(core, args.session, recording).finish()
    print(args.mode, 'passed')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', required=True, type=Path)
    actions = parser.add_subparsers(dest='mode', required=True)
    actions.add_parser('play').add_argument('keys', nargs='?', default='',
                                            help='UDLR move, A ring, B undo, S restart')
    for mode in ('record', 'restore'):
        actions.add_parser(mode).add_argument('session', type=Path)
    args = parser.parse_args()
    if not __debug__:
        parser.error('Run without -O to enable the host checks.')
    if args.mode == 'play' and set(args.keys) - MASK.keys():
        parser.error('Use only UDLRABS.')
    print('Bellwake 1.0', args.mode, 'pid', os.getpid())
    print('host', sha256(args.lib.read_bytes()).hexdigest())
    core = Core(args.lib.resolve())
    with TemporaryDirectory() as tmp:
        root = Path(tmp).resolve()
        stub, cart, cmd = root / 'reset.bin', root / 'bellwake.gm', root / 'boot.portable'
        for path, data in zip((stub, cart), art.images()):
            print(path.name, len(data), sha256(data).hexdigest())
            path.write_bytes(data)
        write_command(cmd, 'gmaster', stub, cart)
        assert core.open(cmd)
        try:
            run(core, args)
        finally:
            core.close()


if __name__ == '__main__':
    main()
