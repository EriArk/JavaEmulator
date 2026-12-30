#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Replay a held Sharp key across two host libraries with a generated LCD mask."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

import fixtures
from test import Core, SHARP, write_command


def compare(previous, candidate, folder):
    game, command = folder / 'glass', folder / 'lcd.portable'
    for model, (width, _) in SHARP.items():
        tiger = model == 'tbatmana'
        button = 8 if tiger else 4096  # Start or On
        marks = (b"<rect x='8' width='1' height='1' fill='white'/>"
                 b"<rect x='9' width='1' height='1' fill='#6496c8'/>"
                 b"<rect x='10' width='1' height='1' fill='white' opacity='0.5'/>")
        # Add a translucent edge to the switched group as well as the three fixed marks.
        image = fixtures.sharp(model, width)
        edge = b"<rect x='11' width='1' height='1' opacity='0.5'/>"
        image = image.replace(b'</g>', edge + b'</g>')
        game.write_bytes(image.replace(b'</svg>', marks + b'</svg>'))
        write_command(command, model, '', game)
        assert previous.open(command) and candidate.open(command), model
        active, idle = (0xff000000, 0xffd5d9c7) if tiger else (0xffff333a, 0xff000000)
        # Save while pressed. LCD persistence keeps A0 visible for one release frame.
        for n, keys in enumerate((0, button, button, 0, 0, 0)):
            previous.step(keys, previous.frame, previous.pcm)
            candidate.step(keys, candidate.frame, candidate.pcm)
            expected = bytearray(previous.frame.raw)
            pixels = memoryview(expected).cast('I')
            lit = 1 <= n <= 3
            if not tiger:
                # Half opacity may quantize to 127 or 128. Preserve the red channel.
                assert ((pixels[10] >> 16) & 255) in (127, 128), (model, n, 'opacity')
                pixels[8], pixels[9] = 0xffff333a, 0xff641e2e
                pixels[10] = (pixels[10] & 0xffff0000) | 0x191d
                assert pixels[11] == (pixels[10] if lit else idle), (model, n, 'edge')
            assert candidate.frame.raw == expected, (model, n, 'frame')
            assert pixels[0] == (active if lit else idle), (model, n, 'A0')
            assert candidate.pcm.raw == previous.pcm.raw, (model, n, 'audio')
            state = previous.save()
            assert candidate.save() == state, (model, n, 'state')
            if n == 2:
                candidate.close()
                assert candidate.open(command) and candidate.load(state), model
                assert candidate.save() == state, (model, 'restored state')
        previous.close()
        candidate.close()
        print('PASS', model, len(state), 'bytes, held key, restore and release')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('previous', type=Path)
    parser.add_argument('candidate', type=Path)
    args = parser.parse_args()
    if not __debug__ or args.previous.samefile(args.candidate):
        parser.error('Use two separate host libraries and enable assertions')
    with TemporaryDirectory() as temp:
        compare(Core(args.previous.resolve()), Core(args.candidate.resolve()), Path(temp).resolve())
