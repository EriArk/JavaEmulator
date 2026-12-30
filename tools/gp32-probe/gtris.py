#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Play a Gtris line and its near miss from a verified local yAnl slot on Linux."""
import argparse
from contextlib import contextmanager
from hashlib import sha256
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from zlib import crc32

from yanl import GAME, START, UP, DOWN, LEFT, core, require


DROP = LEFT | START
ZERO, ONE_LINE = 0xb606ab95, 0xe0847f19  # Two counters (0, 0) and (1, 75).
STATES = {
    'start':  '8599809cf56c896d834f23157fb865fec53f4fa5220d8392d19a5f400a620d31',
    'ready':  '5f115688baa82788f93c3f1a5e565b05e5cc5bc3f1514469959c8147aa071769',
    'clear':  '9b62057e7ee0a2a759af347935aae943a2d16afc4684489ea4803ed651e14927',
    'miss':   '00d4f6379607a89e75e1b564d9dcbcc88797b05ed9ecbd52826d6590e42e5370',
    'placed': 'fc23b63c9007210bc7ff78784666ee5258d61b3b0ff4993e2aff4cb64f267249',
    'peer':   'f5845b3698c327ca9d6c695f6967c6103f906d356e5abc525a378314703b4246',
    'overlap': '8287531acd269d6770bfc29e032dd946460c9886004d9d2f9b482fdf6423e742',
}

# Zero-based frame of each input change. Falling pieces travel to screen left.
APPROACH = {
    1160: DROP | UP, 1162: DROP, 1183: 0, 1186: DROP, 1200: 0,
    1203: DROP, 1211: 0, 1213: DOWN, 1215: 0, 1217: DOWN, 1219: 0, 1221: DROP,
    1246: 0, 1249: DROP, 1258: 0, 1260: UP, 1262: 0, 1264: UP, 1266: 0,
    1268: UP, 1270: 0, 1272: DROP, 1296: 0, 1299: DROP, 1308: 0,
    1310: START, 1312: 0, 1314: START, 1316: 0, 1318: DOWN, 1320: 0,
    1322: DOWN, 1324: 0, 1326: DOWN, 1328: 0, 1330: DOWN, 1332: 0,
}
FINISH = {1334: DROP, 1357: 0}
PLACE = {1418: 0, 1420: DOWN, 1422: 0, 1424: DOWN, 1426: 0, 1428: DROP, 1458: 0}


def counters():
    raw = memoryview(core.pixels).cast('B')
    return crc32(b''.join(raw[1280*y + 4*226:1280*y + 4*255] for y in range(4, 48)))


def field():
    # Sample the inner outline of a falling cell and the outer one of a fixed cell.
    pixels = core.pixels
    return tuple(''.join(str(i) for i in range(8) if
                         pixels[(74 + 17*i)*320 + x + 3] == 0 or
                         pixels[(63 + 17*i)*320 + x] == 0) or '-'
                 for x in range(41, 297, 17))


@contextmanager
def session(game, state, alias):
    with TemporaryDirectory() as folder:
        root = Path(folder)
        other = root / 'plain.fxe'
        other.symlink_to(game.resolve())
        active, rival = (other, game) if alias else (game, other)
        saves = root / 'saves'
        saves.mkdir()
        require(core.lib.gp_open(bytes(active), bytes(saves)), 'open failed')
        try:
            require(core.restore(state), 'restore failed')
            require(core.checkpoint() == state, 'slot changed on load')
            require(not core.lib.gp_open(bytes(rival), bytes(saves)), 'replaced active game')
            require(core.checkpoint() == state, 'rival open altered the slot')
            yield
        finally:
            core.lib.gp_close()
        require(not list(saves.iterdir()), 'unexpected save file')


def check_frame(stage, n, hud, board):
    if stage == 'clear':
        if n in (1356, 1359, 1377):
            require(board[1] == '01234567', f'incomplete line at {n}')
        if n >= 1406:
            require(board[:4] == ('2356', '013567', '01', '-'), f'bad collapse at {n}')
        if 1359 <= n < 1377:
            return  # The score is counting up.
    if stage == 'miss' and n >= 1359:
        require(board[:4] == ('2356', '0123456', '0136', '01456'), f'bad miss at {n}')
    if stage == 'placed' and n >= 1459:
        require(board[:4] == ('2356', '013567', '01567', '7'), f'bad landing at {n}')
    scored = stage in ('placed', 'overlap') or (stage == 'clear' and n >= 1377)
    require(hud == (ONE_LINE if scored else ZERO), f'unexpected counters at {n}')


def play(stage, inputs, stop):
    key = 0
    for n in range(min(inputs), stop):
        key = inputs.get(n, key)
        core.lib.gp_frame(key, core.pixels, core.stereo)
        hud, board = counters(), field()
        check_frame(stage, n, hud, board)
        print(stage, n, key, f'{crc32(core.pixels):08x} {crc32(core.stereo):08x} {hud:08x}', *board)
    return core.checkpoint()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path, help='Local plaintext yAnl.gxb')
    parser.add_argument('work', type=Path, help='Private directory containing start.slot (pre-1160)')
    parser.add_argument('stage', choices=['ready', 'clear', 'miss', 'placed', 'overlap', 'peer'])
    args = parser.parse_args()
    game, work, stage = args.game, args.work, args.stage
    require(game.suffix.lower() == '.gxb' and sha256(game.read_bytes()).hexdigest() == GAME,
            'wrong yAnl release')
    source, moves, stop = {
        'ready': ('start', APPROACH, 1334),
        'clear': ('ready', FINISH, 1418),
        'miss': ('ready', {**FINISH, 1341: DROP | UP, 1343: DROP}, 1418),
        'placed': ('clear', PLACE, 1464),
        'overlap': ('placed', {1464: DROP, 1474: 0}, 1477),
        'peer': ('miss', {1418: START, 1421: 0}, 1425),
    }[stage]
    state = (work / f'{source}.slot').read_bytes()
    require(sha256(state).hexdigest() == STATES[source], f'wrong {source} slot')
    with session(game, state, stage in ('placed', 'peer')):
        if stage == 'overlap':
            # Keep the GXB open while another process plays the missed line under
            # the raw FXE name. Both inherit the host runner's single CPU affinity.
            subprocess.run([sys.executable, '-B', '-S', __file__, game, work, 'peer'], check=True)
            require(core.checkpoint() == state, 'GXB changed while the other process ran')
        final = play(stage, moves, stop)
    digest = sha256(final).hexdigest()
    require(digest == STATES[stage], f'{stage} end state differs: {digest}')
    if stage not in ('overlap', 'peer'):
        with (work / f'{stage}.slot').open('xb') as out:
            out.write(final)
    print(stage, 'before frame', stop, digest)


if __name__ == '__main__':
    main()
