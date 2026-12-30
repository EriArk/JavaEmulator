#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Make the input stream and check complete RGB565 crops against the cartridge art."""
import argparse
from hashlib import sha256
from pathlib import Path
import re
import struct

from game import FILES, GAMES

SIZE = 160 * 128 * 2


def route():
    # Physical keys, stage, move counter, player tile, crate tile. No simulation.
    yield '', 1, 0, 22, 23
    yield 'R', 1, 1, 23, 24
    yield 'R', 1, 1, 23, 24
    yield '', 1, 1, 23, 24
    yield 'B', 1, 0, 22, 23
    yield '', 1, 0, 22, 23
    yield 'R', 1, 1, 23, 24
    yield '', 1, 1, 23, 24
    yield 'R', 1, 2, 24, 25
    yield '', 1, 2, 24, 25
    yield 'R', 1, 3, 25, 26
    yield 'RA', 2, 0, 12, 22  # Right already held when A arrives
    yield '', 2, 0, 12, 22
    for count, (key, pos, box) in enumerate([
        ('D', 22, 32), ('D', 32, 42), ('L', 31, 42), ('D', 41, 42),
        ('R', 42, 43), ('R', 43, 44), ('R', 44, 45), ('R', 45, 46), ('R', 46, 47),
    ], 1):
        yield key, 2, count, pos, box
        yield '', 2, count, pos, box
    yield 'RA', 3, 1, 32, 33  # new Right and A on the same poll
    yield 'RA', 3, 1, 32, 33
    yield '', 3, 1, 32, 33
    for key, count, pos, box in [
        ('R', 2, 33, 34), ('R', 2, 33, 34),  # second push blocked at 35
        ('D', 3, 43, 34), ('R', 4, 44, 34), ('U', 5, 34, 24), ('U', 6, 24, 14),
        ('L', 7, 23, 14), ('U', 8, 13, 14), ('R', 9, 14, 15), ('R', 10, 15, 16),
        ('A', 0, 22, 23),
    ]:
        yield key, 3 if count else 1, count, pos, box
        yield '', 3 if count else 1, count, pos, box


def cartridge(name, digest):
    from PIL import Image
    path = GAMES / 'dock-push/frames' / name
    if sha256(path.read_bytes()).hexdigest() != digest:
        raise ValueError(f'Unexpected reference {path}')
    with Image.open(path) as image:
        if image.size != (160, 128):
            raise ValueError(image.size)
        colors = image.convert('RGB').getdata()
    return b''.join(struct.pack('<H', (round(r*31/255) << 11) | (round(g*63/255) << 5)
                                | round(b*31/255)) for r, g, b in colors)


def offset(tile):
    row, col = divmod(tile, 10)
    return (row * 9 + 3) * 640 + (col * 9 - 5) * 4


def verify(path):
    start = cartridge('01.png', 'a7ed391e6f4bbef053d46a3f70d4963a011648a8063ed6fa93338fb9af36b926')
    solved = cartridge('02.png', 'eb05579e79388a21b17ce3d30b8496372d5317beb40bc2c0c845c98b4b2ecce9')
    font = (GAMES / 'microkit/draw.h').read_bytes()
    if sha256(font).hexdigest() != FILES['microkit/draw.h']:
        raise ValueError('Unexpected digit source')
    digits = [int(g, 16) for g in re.findall(rb'0x[0-9a-f]{4}', font)[:10]]
    fg, bg = start[4*320+8:4*320+10], start[:2]
    stream = path.read_bytes()
    if len(stream) != SIZE * len(list(route())):
        raise ValueError(f'Unexpected capture length {len(stream)}')
    changes, previous = 0, None
    for frame, (keys, stage, count, player, crate) in enumerate(route()):
        goal, wall = [(26, 34), (47, 24), (16, 35)][stage-1]
        expected = bytearray(solved if crate == goal else start)
        # The two historical frames provide every tile, title and both footers.
        tiles = {goal: (start, 26), wall: (start, 34), player: (start, 22)}
        tiles[crate] = (solved, 26) if crate == goal else (start, 23)
        for row in range(1, 5):
            for col in range(1, 9):
                tile = 10 * row + col
                source, ref = tiles.get(tile, (start, 11))
                for y in range(16):
                    i, j = offset(tile) + 320*y, offset(ref) + 320*y
                    expected[i:i+32] = source[j:j+32]
        for left, digit in [(49, stage), (68, count//10), (72, count%10)]:
            for bit in range(15):
                y, x = divmod(bit, 3)
                color = fg if digits[digit] & (16384 >> bit) else bg
                i = (2+y)*640 + (left+x)*4
                expected[i:i+4] = expected[i+320:i+324] = color * 2
        if (frame == 0 and expected != start) or (frame == 10 and expected != solved):
            raise ValueError('Assembled reference differs from original cartridge frame')
        actual = stream[frame*SIZE:(frame+1)*SIZE]
        if expected != actual:
            byte = next(i for i, (a, b) in enumerate(zip(expected, actual)) if a != b)
            y, x = divmod(byte // 2, 160)
            raise ValueError(f'Frame {frame} ({x},{y}) expected {expected[byte]:02x}, got {actual[byte]:02x}')
        changes += previous != actual
        previous = actual
        print(frame, keys or '-', stage, count, player, crate, sha256(actual).hexdigest()[:16])
    print(len(stream) // SIZE, 'frames,', changes, 'changes including initial, SHA-256', sha256(stream).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument('--inputs', type=Path)
    action.add_argument('--verify', type=Path)
    args = parser.parse_args()
    if args.inputs:
        with args.inputs.open('xb') as output:
            output.write(bytes(sum(1 << 'UDLRAB'.index(k) for k in keys) for keys, *_ in route()))
    else:
        verify(args.verify)
