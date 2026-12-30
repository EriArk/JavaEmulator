#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Start mtmine64 with empty drives, then check its saves in another process."""
import argparse
from collections import deque
from hashlib import sha256
from pathlib import Path
import struct
from time import process_time
from zlib import crc32

from test import PROGRAMS, capture, frame, key, lib, pixels, require


SIDE = 256
PLANE = 2 * SIDE * SIDE
# dx, dy, D-pad, keypad, saved Direction
DIRECTIONS = [(0, -1, -1, 50, 0), (0, 1, -2, 56, 4),
              (-1, 0, -3, 52, 6), (1, 0, -4, 54, 2)]
DROPS = {1: (6, 4), 2: (6, 2), 3: (6, 2), 4: (4, 1)}


def route(world, x, y):
    """Find a nearby tree or cactus on the surface the guest actually made."""
    queue = deque([(x, y, [])])
    seen = {(x, y)}
    while queue:
        x, y, steps = queue.popleft()
        for dx, dy, move, chop, facing in DIRECTIONS:
            nx, ny = x + dx, y + dy
            if not (0 <= nx < SIDE and 0 <= ny < SIDE) or (nx, ny) in seen:
                continue
            index = 2 * (ny * SIDE + nx)
            bg, fg = world[index:index + 2]
            if fg in DROPS:
                return steps, x, y, move, chop, facing, index, DROPS[fg]
            if not fg and bg != 6 and len(steps) < 8:
                seen.add((nx, ny))
                queue.append((nx, ny, steps + [move]))
    raise AssertionError('No reachable resource within eight steps')


def check_world(world, player):
    require(len(world) == 2 * PLANE and len(player) == 84, 'Wrong save sizes')
    surface = set(struct.iter_unpack('BB', world[:PLANE]))
    cave = set(struct.iter_unpack('BB', world[PLANE:]))
    require(surface == {(0, 0), (0, 1), (0, 3), (1, 0), (2, 0), (3, 0),
                        (3, 4), (4, 0), (4, 2), (4, 3), (6, 0)}, 'Surface tiles')
    require(cave == {(7, 0), (7, 12), (7, 14)}, 'Cave tiles')
    x, y = struct.unpack_from('<II', player)
    require(x < SIDE and y < SIDE and player[8:] == bytes(76), 'Initial player')
    index = 2 * (y * SIDE + x)
    require(world[index] != 6 and not world[index + 1], 'Blocked spawn')
    print('Spawn', x, y, 'surface/cave CRC32', f'{crc32(world[:PLANE]):08x}',
          f'{crc32(world[PLANE:]):08x}', 'world SHA-256', sha256(world).hexdigest())
    return route(world, x, y)


def run(game, root, cold):
    require(sha256(game.read_bytes()).hexdigest() == PROGRAMS['mtmine64-local.vxp'], 'Wrong VXP')
    session = root / 'session'
    drive = session / 'fs/e/mtmine64'
    terrain, record = drive / 'world.bin', drive / 'player.bin'
    initial, spawn = root / 'initial-world.bin', root / 'initial-player.bin'
    if cold:
        # Never let a missing save turn a cold check into another generation.
        for path, saved in [(terrain, 'world'), (record, 'player')]:
            require(path.read_bytes() == (root / f'saved-{saved}.bin').read_bytes(), 'Save changed')
    else:
        root.mkdir()
        session.mkdir()
    start = process_time()
    require(lib.mre_open(bytes(game), bytes(session)), 'mtmine64 startup')
    try:
        print('Open CPU seconds', round(process_time() - start, 4), flush=True)
        first = frame()
        capture(root, 'cold' if cold else 'spawn')
        if not cold:
            initial.write_bytes(terrain.read_bytes())
            require(frame(598) == first and not record.exists(), 'Early player save or redraw')
            require(frame() == first and terrain.read_bytes() == initial.read_bytes(), 'Timer redraw or edit')
            spawn.write_bytes(record.read_bytes())  # 20 seconds at 30 Hz
        world = bytearray(initial.read_bytes())
        steps, x, y, move, chop, facing, index, drop = check_world(world, spawn.read_bytes())
        print('Steps', steps, 'at', x, y, 'key', chr(chop), 'block', world[index + 1], 'drop', drop)
        world[index + 1] = 0
        if cold:
            require(bytes(pixels) == (root / 'harvest.rgb').read_bytes(), 'Harvest frame mismatch')
        else:
            for code in steps:
                key(code)
                frame()
            key(chop)
            require(frame() != first, 'No visible harvest')
            capture(root, 'harvest')
        view = bytes(pixels)
        key(-5)
        inventory = frame()
        require(bytes(pixels) != view, 'Inventory did not open')
        capture(root, 'cold-inventory' if cold else 'inventory')
        if cold:
            require(bytes(pixels) == (root / 'inventory.rgb').read_bytes(), 'Inventory mismatch')
        key(-5)
        frame()
        require(bytes(pixels) == view, 'Returning from inventory')
        if cold:
            key(move)
            require(frame() != first, 'No move onto cleared tile')
            capture(root, 'move')
            y, x = divmod(index // 2, SIDE)
        print(f'First {first:08x}, inventory {inventory:08x}, last {crc32(pixels):08x}')
    finally:
        lib.mre_close()
    require(not lib.mre_error(), 'Shutdown')
    require(terrain.read_bytes() == world, 'Unexpected terrain change')
    expected = struct.pack('<3I3B69x', x, y, 0, facing, *drop)
    require(record.read_bytes() == expected, 'Unexpected player or inventory')
    if not cold:
        (root / 'saved-world.bin').write_bytes(world)
        (root / 'saved-player.bin').write_bytes(expected)
    print('Saved', x, y, 'world SHA-256', sha256(world).hexdigest(), 'player', sha256(expected).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path)
    parser.add_argument('root', type=Path, help='new directory for first run, same directory for --cold')
    parser.add_argument('--cold', action='store_true')
    args = parser.parse_args()
    run(args.game, args.root, args.cold)
