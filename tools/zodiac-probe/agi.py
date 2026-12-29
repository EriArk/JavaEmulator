#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run a generated, interactive AGI v2 scene on the original Zodiac module."""
import argparse
import hashlib
from pathlib import Path
import struct
import sys
import tempfile
from zipfile import ZipFile

sys.dont_write_bytecode = True
from check import BUNDLE, DETAILED
from openquest import BASE, Game, capture, digest, pixels


def scene(folder):
    """Original logic and two vector pictures. No text, sound or view resources."""
    def record(data):
        return b'\x12\x34\0' + struct.pack('<H', len(data)) + data

    def branch(test, body):
        return b'\xff' + bytes(test) + b'\xff' + struct.pack('<H', len(body)) + bytes(body)

    def show(index):
        # Assign the picture number to v101, load, draw, show and discard.
        return [3, 101, index, 24, 101, 25, 101, 26, 27, 101]

    # Logic 0. On first entry set v100, select normal speed and draw red.
    # The have.key test also accepts a stylus click in the AGI backend.
    code = (branch([1, 100, 0], [3, 100, 1, 3, 10, 1, *show(0)]) +
            branch([13], show(1)) + b'\0')
    volume = record(struct.pack('<H', len(code)) + code + bytes([0, 2, 0]))
    offsets = bytearray()
    for color in (12, 10):
        offsets.extend(len(volume).to_bytes(3, 'big'))
        # Blue background, then an outline from (45,60) to (115,108).
        volume += record(bytes([0xf0, 1, 0xf8, 0, 0, 0xf0, color, 0xf6, 45, 60, 115, 60,
                                115, 108, 45, 108, 45, 60, 0xff]))
    folder.mkdir(parents=True)
    for name, data in {
        'logdir': bytes(3), 'picdir': offsets, 'vol.0': volume,
        'viewdir': b'\xff' * 3, 'snddir': b'\xff' * 3,
        'object': bytes([3, 0, 0, 3, 0, 0, 0]), 'words.tok': bytes(52),
    }.items():
        (folder / name).write_bytes(data)


def expect_outline(game, name, color):
    # In normal mode each AGI pixel is two display pixels wide. Avoid the
    # pointer and verify all four sides and the unchanged blue interior.
    while True:
        frame = game.frame
        if (frame is not None and
                all(pixels(frame, x, y, w, h) == color * (w * h) for x, y, w, h in
                    [(170, 120, 142, 1), (170, 168, 142, 1), (170, 120, 2, 49), (310, 120, 2, 49)])):
            assert pixels(frame, 205, 130, 60, 25) == b'\x00\x00\xac\xff' * (60 * 25)
            capture(game.evidence / (name + '.png'), frame)
            print('PASS', name, 'frame', game.frames, flush=True)
            return
        game.wait(b'F')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage', type=Path)
    parser.add_argument('--scummvm', required=True, type=Path)
    parser.add_argument('--wall-seconds', type=int, default=15)
    args = parser.parse_args()
    if not __debug__:
        parser.error('Run checks with Python assertions enabled')
    assert digest(args.scummvm) == BUNDLE, 'Wrong ScummVM Zodiac ZIP'
    with ZipFile(args.scummvm) as archive:
        module = archive.read('Mods/agi.engine')
    assert hashlib.sha256(module).hexdigest() == DETAILED['agi'][0]
    stage = args.stage.resolve()
    work = Path(tempfile.mkdtemp(prefix='agi-', dir=stage))
    print('Evidence', work, flush=True)
    (work / 'agi.engine').write_bytes(module)
    card = work / 'card' / BASE
    scene(card / 'Signal')
    (card / 'Saved').mkdir()
    (card / 'scummvm.ini').write_text(
        f'[scummvm]\ngui_theme=classic\noutput_rate=11025\nsavepath=/{BASE}/Saved\n'
        f'\n[signal]\ngameid=agi\ndescription=Signal\nplatform=pc\npath=/{BASE}/Signal/\n')
    command = [stage / 'host/libzodiac_portable.so', '--scummvm-arg', 'signal', 'agi.engine']
    game = Game(command, work, work, args.wall_seconds)
    try:
        assert game.wait(b'R') == struct.pack('<II', 480, 320)
        expect_outline(game, 'red', b'\xff\x55\x52\xff')
        game.blocks(20)
        game.tap(180, 141)
        expect_outline(game, 'green', b'\x52\xff\x52\xff')
        game.send('P', 1)
        assert not game.wait(b'P')
    finally:
        game.close()
    log = (card / 'scumm.log').read_bytes()
    assert b'Emulating Sierra AGI v2.917' in log and b'Running AGI script.' in log
    print('PASS AGI v2 generated scene and pen input')


if __name__ == '__main__':
    main()
