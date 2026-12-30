#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the local Clang 17 build of Pete Walton's GPem diagnostic on Linux."""
import argparse
from array import array
from hashlib import sha256
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from zlib import crc32

import test as core


GXB = '4185a14c813178c034b9052a15ca580fe13fda8be98280883a7752476a630318'
RIGHT, A = 0x80, 0x100
WIDTH, HEIGHT, PAIRS = 320, 240, 735


def require(ok, message):
    if not ok:
        raise AssertionError(message)


# Construct horizontal XRGB rows directly, independently of the guest's
# rotated halfword writes, LCD stride and pixel conversion.
GRADIENT = array('I')
for band in range(30):
    row = array('I', [(red << 19) | (band << 11) | ((31 - red) << 3)
                      for red in range(32) for _ in range(10)])
    GRADIENT.extend(row * 8)


def check_screen(n, x, buttons):
    expected = GRADIENT[:]

    def fill(left, top, width, height, color):
        strip = array('I', [color]) * width
        for y in range(top, top + height):
            offset = y * WIDTH + left
            expected[offset:offset + width] = strip

    fill(x, 110, 20, 20, 0xf8f8f8)
    for i in range(10):
        on = (i == 2 and buttons & RIGHT) or (i == 6 and buttons & A)
        fill(12 + 30 * i, 218, 24, 14, 0xf8f800 if on else 0x181818)
    if bytes(core.pixels) != expected.tobytes():
        i = next(i for i, value in enumerate(expected) if core.pixels[i] != value)
        raise AssertionError(f'frame {n} pixel ({i % WIDTH},{i // WIDTH}) '
                             f'{core.pixels[i]:08x} != {expected[i]:08x}')


def frame(n, buttons, onset):
    core.lib.gp_frame(buttons, core.pixels, core.stereo)
    print(f'{n:2} mask={buttons:03x} XRGB={crc32(core.pixels):08x} PCM={crc32(core.stereo):08x}')
    for i in range(PAIRS):
        pair = tuple(core.stereo[2*i:2*i+2])
        pos = n * PAIRS + i
        if onset is None and pair != (0, 0):
            onset = pos
        # IISCON 0x21 bypasses the prescaler. The first DMA pair is due on
        # the second 44.1 kHz tick at the board's initial 10 MHz PCLK.
        count = 0 if onset is None else (pos - onset + 2) * 10_000_000 // (44100 * 256)
        value = 0 if not count else 6000 if (count - 1) % 50 < 25 else -6000
        require(pair == (value, value), f'pair {pos}: {pair}, expected {value} on both channels')
    return onset


def boot():
    onset = gradient = None
    for n in range(12):
        onset = frame(n, 0, onset)
        pixels = bytes(core.pixels)
        if gradient is None and pixels == bytes(WIDTH * HEIGHT * 4):
            continue
        if pixels == GRADIENT.tobytes():
            gradient = n
            continue
        check_screen(n, 150, 0)
        require(gradient is not None and onset is not None, 'missing gradient or tone')
        print(f'gradient={gradient} ready={n} first nonzero pair={onset}')
        break
    else:
        raise AssertionError('no complete neutral screen')
    for x in (152, 154):
        n += 1
        frame(n, A | RIGHT, onset)
        check_screen(n, x, A | RIGHT)
    return n + 1, onset


def exercise(work, resume):
    slot, report = work / 'held.slot', work / 'control.json'
    if resume:
        control = json.loads(report.read_text())
        state = slot.read_bytes()
        require(sha256(state).hexdigest() == control['held'], 'wrong checkpoint')
        require(core.restore(state) and core.checkpoint() == state, 'cold restore failed')
        start, onset = control['start'], control['onset']
    else:
        work.mkdir()
        start, onset = boot()
        state = core.checkpoint()
        slot.write_bytes(state)
    held = sha256(state).hexdigest()
    print(f'before={start} bytes={len(state)} held={held}')

    # Release both, then isolate each button to catch swapped bindings.
    steps = [(A | RIGHT, 156), (0, 156), (0, 156), (A, 156), (RIGHT, 158), (0, 158)]
    for n, (buttons, x) in enumerate(steps, start):
        frame(n, buttons, onset)
        check_screen(n, x, buttons)
    final = sha256(core.checkpoint()).hexdigest()
    print(f'final={final}')
    if resume:
        require(final == control['final'], 'cold continuation diverged')
    else:
        report.write_text(json.dumps(dict(start=start, onset=onset, held=held, final=final)) + '\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('gxb', type=Path)
    parser.add_argument('work', type=Path, help='New private directory on the first run')
    parser.add_argument('--resume', action='store_true', help='Check the slot in a fresh process')
    args = parser.parse_args()
    require(sha256(args.gxb.read_bytes()).hexdigest() == GXB, 'wrong GPem test build')
    with TemporaryDirectory() as saves:
        require(core.lib.gp_open(bytes(args.gxb), saves.encode()), 'direct boot failed')
        try:
            exercise(args.work, args.resume)
        finally:
            core.lib.gp_close()
        require(not list(Path(saves).iterdir()), 'unexpected card or save file')


if __name__ == '__main__':
    main()
