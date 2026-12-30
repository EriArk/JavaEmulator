#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Play LittleDues 0.2.4 across separate Linux processes using its own save."""
import argparse
import ctypes
from hashlib import sha256
from pathlib import Path
import struct
from zlib import crc32

from test import PROGRAMS, capture, frame, lib, pcm, pixels, require, tap


# Test-only clock link and cached inputs in docs/checks/2026-12-30-mre-title.md.
START = 1798588800
ITEMS = (120, 270)  # Also Back on the inventory screen.
EMPTY = (0, 0, 0, 0)
FULL = (1, 1, 3, 3)
REMAINING = (1, 0, 0, 3)
# Elapsed seconds, bytes correlated with the two bars, row-major item IDs.
VISITS = {
    'new': (0, 70, 70, EMPTY),
    'collect': (21601, 47, 49, FULL),
    'feed': (21602, 47, 57, REMAINING),
    'resume': (21603, 47, 57, REMAINING),
}


def view(root, name, ticks=6, touch=None):
    if touch:
        tap(*touch)
    for _ in range(ticks):
        frame()
        require(not any(pcm), f'Unexpected audio during {name}')
    capture(root, name)
    print(f'{name} {crc32(pixels):08x}')
    return bytes(pixels)


def crop(screen, x, y, width, height):
    first = 2 * (y * 240 + x)
    return b''.join(screen[i:i + 2 * width] for i in range(first, first + 480 * height, 480))


def bars(screen, left, right):
    # Verify the full 24-pixel width of each gauge and its fill from the bottom.
    for x, color, height in ((20, 0xf6ec, left), (196, 0xf339, right)):
        filled = struct.pack('<H', color) * 24 * height
        require(crop(screen, x, 204 - height, 24, height) == filled and
                crop(screen, x, 94, 24, 110 - height) == screen[:2] * (24 * (110 - height)),
                f'Expected a {height}-pixel bar at x={x}')


def inventory(root, name, slots):
    screen = view(root, name, touch=ITEMS)
    empty = (root / 'empty.rgb').read_bytes()
    full = (root / 'full.rgb').read_bytes()
    # Match all four cells separately. The guest leaves holes after feeding.
    for index, item in enumerate(slots):
        cell = (120 * (index % 2), 110 * (index // 2), 120, 110)
        require(crop(screen, *cell) == crop(full if item else empty, *cell),
                f'{name} slot {index + 1} expected {item}')
    require(screen[220 * 480:] == empty[220 * 480:], f'{name} Back button')
    return screen


def play(root, visit):
    screen = view(root, visit)
    if visit == 'new':
        bars(screen, 110, 110)
        hearts = view(root, 'hearts', touch=(120, 140))
        require(crc32(hearts) == 0xf33136b4, 'Petting animation')
        require(crc32(view(root, 'empty', touch=ITEMS)) == 0x2a5ef5f8, 'Initial inventory')
    elif visit == 'collect':
        bars(screen, 74, 77)
        full = view(root, 'full', touch=ITEMS)
        require(crc32(full) == 0xbead0895, 'Expected two matching pairs of items')
        view(root, 'back', touch=ITEMS)
        bars(view(root, 'idle', 54), 74, 77)
        require(view(root, 'reopened', touch=ITEMS) == full, 'Back consumed an item')
    elif visit == 'feed':
        require(screen == (root / 'collect.rgb').read_bytes(), 'Pet changed on relaunch')
        inventory(root, 'before', FULL)
        for name, xy, animation, height, slots in [
            ('upper-right', (180, 55), 0x861ac75a, 85, (1, 0, 3, 3)),
            ('lower-left', (60, 165), 0x0075ee23, 90, REMAINING),
        ]:
            require(crc32(view(root, name, touch=xy)) == animation, f'{name} animation')
            bars(view(root, name + '-end', 54), 74, height)
            inventory(root, name + '-items', slots)
    else:
        bars(screen, 74, 90)
        restored = inventory(root, 'restored', REMAINING)
        require(restored == (root / 'lower-left-items.rgb').read_bytes(), 'Cold inventory')
        # The empty cell and Back change their background colors on a tap.
        spent = view(root, 'spent', touch=(180, 55))
        require(crc32(spent) == 0xa69d4a68, 'Empty slot feedback')
        view(root, 'return', touch=ITEMS)
        bars(view(root, 'settled', 54), 74, 90)
        require(view(root, 'remaining', touch=ITEMS) == restored, 'Empty slot changed inventory')


def check_save(session, visit):
    seconds, left, right, slots = VISITS[visit]
    data = (session / 'fs/c/ld_pet.sav').read_bytes()
    require(len(data) == 34, 'Save size')
    # Observed layout for this release. The float tracks elapsed hours.
    fields = struct.unpack('<I4BfI4I2B', data)
    require(fields[:5] == (0, left, 86, right, 79), f'{visit} pet bytes {fields[:5]}')
    require(abs(fields[5] * 3600 - seconds) < 0.002, f'{visit} elapsed time {fields[5]}')
    require(fields[6] == START + seconds and
            (session / 'fs/.rtc').read_bytes() == data[12:16], f'{visit} drive clock')
    require(fields[7:] == (*slots, 0, 0), f'{visit} inventory {fields[7:]}')
    return data


def run(game, root, visit):
    require(sha256(game.read_bytes()).hexdigest() == PROGRAMS['LittleDues.vxp'], 'Wrong LittleDues')
    session = root / 'session'
    # Freeze wall time after the first gap. The drive supplies subsequent seconds.
    clock = ctypes.c_long.in_dll(lib, 'littledues_utc')
    clock.value = START if visit == 'new' else START + 21601
    if visit == 'new':
        root.mkdir()
        session.mkdir()
    else:
        order = tuple(VISITS)
        previous = order[order.index(visit) - 1]
        require(check_save(session, previous) == (root / f'{previous}.sav').read_bytes(),
                'Save changed between processes')
    require(lib.mre_open(bytes(game), bytes(session)), 'LittleDues launch')
    try:
        play(root, visit)
    finally:
        lib.mre_close()
    require(not lib.mre_error(), 'LittleDues shutdown')
    data = check_save(session, visit)
    (root / f'{visit}.sav').write_bytes(data)
    print(visit, 'save', data.hex(), sha256(data).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path)
    parser.add_argument('root', type=Path, help='new evidence directory, reused for subsequent visits')
    parser.add_argument('visit', choices=VISITS, help='run each visit in order in a separate process')
    args = parser.parse_args()
    run(args.game, args.root, args.visit)
