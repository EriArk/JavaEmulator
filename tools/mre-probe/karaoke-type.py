#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Locate ABookPlayer 1.3 text collisions in the original 240 x 320 layer."""
import argparse
import ctypes as ct
import gzip
from hashlib import sha256
from io import BytesIO
from pathlib import Path

import karaoke
from test import lib, require


TIME = '00:00:00 / 00:00:02'
CONTROLS = '|<  ||  >|'
OBSERVER = ct.CFUNCTYPE(None, ct.c_uint, ct.c_int, ct.c_void_p, ct.c_void_p, ct.c_uint)


def read_font(path):
    data = path.read_bytes()
    require(sha256(data).hexdigest() == 'f9c8c7802453f47be02677176aeac2342ee96d354fad7a26cedcce48e68e1d9f',
            'Expected GNU Unifont 16.0.04')
    needed = set(TIME + CONTROLS)
    glyphs = {}
    with gzip.open(BytesIO(data), 'rt', encoding='ascii') as stream:
        for line in stream:
            code, rows = line.split(':')
            ch = chr(int(code, 16))
            if ch in needed:
                glyphs[ch] = bytes.fromhex(rows)
                require(len(glyphs[ch]) == 16, 'Expected 8 x 16 ASCII')
                if glyphs.keys() == needed:
                    return glyphs
    raise ValueError('Missing glyphs')


def ink(glyphs, text, x, y):
    # Decode the original .hex rows independently of the packed C font.
    return {(x + 8*i + col, y + row) for i, ch in enumerate(text)
            for row, bits in enumerate(glyphs[ch]) for col in range(8) if bits & (128 >> col)}


def changed(before, after):
    pairs = zip(memoryview(before).cast('H'), memoryview(after).cast('H'))
    return {(i % 240, i // 240) for i, (a, b) in enumerate(pairs) if a != b}


def run(app, font, out):
    glyphs = read_font(font)
    out.mkdir()
    events = {}

    @OBSERVER
    def capture(call, after, pixels, string, length):
        text = ct.string_at(string, length * 2).decode('utf-16le', errors='replace')
        if text in (TIME, CONTROLS):
            events.setdefault(call, [text, None, None])[1 + after] = ct.string_at(pixels, 240*320*2)

    lib.observe_text.argtypes = [OBSERVER]
    lib.observe_text.restype = None
    lib.observe_text(capture)
    try:
        karaoke.run(app, out / 'session', False, False, out / 'frames')
    finally:
        lib.observe_text(OBSERVER())

    calls = list(events)
    first = next(i for i, n in enumerate(calls) if events[n][0] == CONTROLS)
    require(first >= 2, 'Expected playback dock and Karaoke time before transport')
    dock, time, controls = calls[0], calls[first-1], calls[first]
    print('Dock, Karaoke time and transport calls', dock, time, controls)
    for name, n in [('dock', dock), ('time', time), ('controls', controls)]:
        text, before, after = events[n]
        (out / f'{name}-before.rgb').write_bytes(before)
        (out / f'{name}-after.rgb').write_bytes(after)
    require(events[time][2] == events[controls][1], 'Intervening layer change')

    # These are expectations for the traced profile, never guest inputs.
    for n, x, y in [(dock, 6, 260), (time, 8, 279), (controls, 152, 279)]:
        text, before, after = events[n]
        mask = changed(before, after)
        require(mask == ink(glyphs, text, x, y), f'Unexpected ink for call {n}')
        print(n, repr(text), len(mask), 'pixels', min(mask)[0], '..', max(mask)[0])

    digit = ink(glyphs, '2', 152, 279)
    lost = digit & changed(*events[controls][1:])
    print('Last digit', len(digit), 'pixels, overwritten', len(lost), sorted(lost))
    row = slice(279*480, 295*480)
    frames = [(out / 'frames' / f'{i}.rgb').read_bytes() for i in range(6)]
    require(events[controls][2][row] == frames[0][row], 'Transport did not reach the LCD')
    for y in range(279, 295):
        right = slice(y*480 + 152*2, (y+1)*480)
        require(all(frame[right] == frames[0][right] for frame in frames), 'Changed transport')
    print('Frames below the clock', sha256(b''.join(frame[22*480:] for frame in frames)).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('app', type=Path)
    parser.add_argument('font', type=Path)
    parser.add_argument('out', type=Path)
    args = parser.parse_args()
    run(args.app, args.font, args.out)
