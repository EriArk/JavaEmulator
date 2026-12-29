#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the portable probe captures from ink-tide.seq and orbit-stop.seq."""
from pathlib import Path
import sys

from PIL import Image


def frame(folder, ms):
    # Little-endian XRGB8888. Each game pixel covers a 2 by 2 block.
    data = (folder / f'{ms}.xrgb').read_bytes()
    assert len(data) == 240 * 240 * 4, f'Invalid frame at {ms} ms'
    return Image.frombytes('RGB', (240, 240), data, 'raw', 'BGRX')


def counter(image, x, y):
    return image.crop((2*x, 2*y, 2*x + 14, 2*y + 10))


def ink_tide(folder):
    references = Path(__file__).resolve().parents[2] / 'archive/games/ink-tide/frames'
    start, move, second, left, reset = (frame(folder, t) for t in (96, 256, 448, 656, 880))
    for image, name in ((start, '01.png'), (second, '02.png')):
        with Image.open(references / name) as reference:
            assert image == reference.convert('RGB'), f'InkTide differs from {name}'
    # Right + A floods with green and advances the selection to cyan.
    assert move.getpixel((40, 34)) == (0, 238, 0)
    assert move.getpixel((102, 198)) == (238, 238, 204)
    assert left.crop((0, 198, 240, 224)) == start.crop((0, 198, 240, 224))
    assert counter(left, 102, 6) == counter(second, 102, 6)
    assert counter(reset, 102, 6) == counter(start, 102, 6)
    assert reset.crop((40, 34, 198, 192)) != start.crop((40, 34, 198, 192))
    return counter(move, 102, 6)


def orbit_stop(folder, one):
    start = frame(folder, 96)
    zero = counter(start, 101, 3)
    assert one != zero
    # The two score fields used to disagree at 816 ms, mid-transfer.
    assert frame(folder, 720) == frame(folder, 816) != start
    for ms, lives in ((816, 3), (864, 3), (928, 3), (1200, 2), (1376, 1), (1552, 0)):
        image = frame(folder, ms)
        expected = zero if ms == 816 else one
        assert counter(image, 101, 3) == counter(image, 70, 76) == expected, ms
        for i in range(3):
            active = image.getpixel((90 + 22*i, 96)) == (238, 0, 204)
            assert active == (i < lives), (ms, i)
    assert frame(folder, 864) != frame(folder, 928)  # Cursor moved after the hit.
    assert frame(folder, 1792) == start  # A retries with three lives.


if __name__ == '__main__':
    if len(sys.argv) != 3 or not __debug__:
        sys.exit('Run python3 test-colour.py INK_DIRECTORY ORBIT_DIRECTORY without -O')
    ink, orbit = map(Path, sys.argv[1:])
    orbit_stop(orbit, ink_tide(ink))
    for folder in (ink, orbit):
        assert not (folder / 'flash.pages').exists(), f'Unexpected save in {folder}'
    print('InkTide and OrbitStop captures passed')
