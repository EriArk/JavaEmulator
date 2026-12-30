#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare Calculator 1.2.0 taps with and without a frame before release."""
import argparse
from hashlib import sha256
from pathlib import Path
import sys
from zlib import crc32


def play(vxp, out, operation, split, tail):
    from test import PROGRAMS, frame, lib, pixels, require

    require(sha256(vxp.read_bytes()).hexdigest() == PROGRAMS['Calculator.vxp'],
            'Expected the pinned Calculator 1.2.0')
    out.mkdir(mode=0o700)
    drives = out / 'drives'
    drives.mkdir()
    require(lib.mre_open(bytes(vxp), bytes(drives)), 'Calculator open')
    try:
        # Keep the down events at the same ticks in both runs. Tick 1 is
        # the first frame after down, including when up was already sent.
        y = 235 if operation == 'add' else 134
        print(f'open {frame(6):08x}')
        for name, args in [('7', (55,)), ('op', (212, y)), ('5', (53,)), ('eq', (212, 271))]:
            send, down, up = (lib.mre_key, 2, 1) if len(args) == 1 else (lib.mre_pen, 1, 2)
            send(down, *args)
            checks = []
            for tick in range(1, (tail if name == 'eq' else 6) + 1):
                if tick == 1 + split:
                    send(up, *args)
                checks.append(f'{frame():08x}')
                if tick == 6 or name == 'eq':
                    (out / f'{name}-{tick:02}.rgb').write_bytes(bytes(pixels))
            print(name, *checks)
    finally:
        lib.mre_close()
    require(not lib.mre_error(), 'Calculator close')


def compare(root, operation, early, settled, operator_y):
    # No library or guest needed here. Compare complete native frames before
    # attributing any pixel differences to the three right-column buttons.
    paired = root / f'{operation}-paired'
    split = root / f'{operation}-split'
    for step in ('7', 'op', '5'):
        name = f'{step}-06.rgb'
        sample = (split / name).read_bytes()
        if len(sample) != 240 * 320 * 2 or (paired / name).read_bytes() != sample:
            raise AssertionError(f'{operation} input mismatch at {step}')
    frames = [(split / f'eq-{i:02}.rgb').read_bytes() for i in range(1, 41)]
    if any(len(f) != 240 * 320 * 2 for f in frames):
        raise AssertionError('Expected 240 x 320 RGB565')
    overlap = len(list(paired.glob('eq-*.rgb')))
    if overlap != 40 and (operation != 'add' or overlap != 24):
        raise AssertionError(f'Incomplete paired {operation} run')
    for tick, data in enumerate(frames[:overlap], 1):
        if (paired / f'eq-{tick:02}.rgb').read_bytes() != data:
            raise AssertionError(f'{operation} release timing mismatch at {tick}')
    before, after = frames[5], frames[29]
    if (crc32(before), crc32(after)) != (early, settled):
        raise AssertionError(f'{operation} CRC at tick 6 or 30')
    if after in frames[:29] or any(f != after for f in frames[30:]):
        raise AssertionError(f'{operation} expected first stable image at tick 30')
    tops = (82, operator_y, 257)
    counts = [0, 0, 0]
    last = [0, 0, 0]
    buttons = {y: i for i, top in enumerate(tops) for y in range(top, top + 32)}
    final = memoryview(after).cast('H')
    for tick, data in enumerate(frames[:29], 1):
        for index, (a, b) in enumerate(zip(memoryview(data).cast('H'), final)):
            if a == b:
                continue
            y, x = divmod(index, 240)
            if y not in buttons or not 193 <= x <= 235:
                raise AssertionError(f'{operation} tick {tick} changed ({x}, {y})')
            last[buttons[y]] = tick
            if tick == 6:
                counts[buttons[y]] += 1
    print(f'{operation} paired = split through tick {overlap}, {early:08x} -> {settled:08x}, '
          f'display rows 39-76 {crc32(after[39 * 480:77 * 480]):08x}')
    print(f'  button tops {tops}, changed pixels at 6 {counts}, last differing ticks {last}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest='command', required=True)
    record = modes.add_parser('record', help='play one input sequence')
    record.add_argument('vxp', type=Path)
    record.add_argument('root', type=Path, help='existing private parent directory')
    record.add_argument('operation', choices=['add', 'divide'])
    record.add_argument('mode', choices=['paired', 'split'])
    record.add_argument('--tail', type=int, choices=[24, 40], default=40)
    modes.add_parser('compare', help='check saved frames only').add_argument('root', type=Path)
    args = parser.parse_args()
    if sys.byteorder != 'little':
        parser.error('RGB565 checks require a little-endian host')
    if args.command == 'record':
        out = args.root / f'{args.operation}-{args.mode}'
        if args.tail == 24 and out.name != 'add-paired':
            parser.error('only the initial paired addition trace was shorter')
        play(args.vxp, out, args.operation, args.mode == 'split', args.tail)
    else:
        compare(args.root, 'add', 0x04cfd378, 0xd6d2b129, 222)
        compare(args.root, 'divide', 0xed03574a, 0x16379f9b, 117)
