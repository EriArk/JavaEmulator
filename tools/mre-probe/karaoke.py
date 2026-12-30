#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise ABookPlayer 1.3 auto-match, timing controls and seek on Linux."""
import argparse
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import struct
import wave
from zlib import crc32

from test import (PROGRAMS, capture, check_audio, frame, key, lib, load, pixels,
                  require, save, tap, track_block)


def run(app, root, exact, cold, captures):
    require(sha256(app.read_bytes()).hexdigest() == PROGRAMS['ABookPlayer-v1-3.vxp'],
            'Wrong ABookPlayer')
    drive = root / 'fs/c'
    slot = root / 'slot.mrestate'
    name = 'Pilot.lrc' if exact else 'Pilot.LRC'
    cues = b'[00:00.00]BEGIN\r\n[00:00.50]MIDDLE\r\n[00:01.00]END\r\n'
    track = BytesIO()
    with wave.open(track, 'wb') as wav:
        wav.setparams((2, 2, 44100, 0, 'NONE', ''))
        wav.writeframes(b''.join(track_block(0, i) for i in range(60)))
    if not cold:
        drive.mkdir(parents=True)
        (drive / name).write_bytes(cues)
        (drive / 'Pilot.wav').write_bytes(track.getvalue())
    require({p.name for p in drive.iterdir()} == {name, 'Pilot.wav'}, 'Unexpected drive entries')
    require(lib.mre_open(bytes(app), bytes(root)), 'ABookPlayer launch')
    try:
        if cold:
            data = slot.read_bytes()
            require(load(data) and save() == data, 'Modes menu restore')
        else:
            frame()
            key(-5)
            check_audio(track_block(0, 0), 'Play Pilot')
            for code in [-6, -2, -2, -2, -5]:  # Options > Modes
                key(code)
            # The guest still has to open the LRC file after a cold load.
            data = save()
            slot.write_bytes(data)
        require(struct.unpack_from('<I', data, 4)[0] == 1, 'Expected v1 slot')
        print(name, len(data), sha256(data).hexdigest())

        # RGB565 rows [40,66) contain the signed offset and [66,266) the cues.
        # Reference values use the pinned font and an exact-name sidecar.
        zero, plus, minus = 0x8b3b71d9, 0x16f96a57, 0x45c324dd
        begin, middle, end = 0x98a33420, 0x248d6d19, 0x682f714b
        steps = [
            (-5, 1, zero, begin),           # OK opens Karaoke Mode
            ((216, 50), 2, plus, middle),   # Tap +500 ms
            (-2, 3, zero, begin),           # Down
            ((150, 50), 4, minus, begin),   # Tap -500 ms
            (-1, 5, zero, begin),           # Up
            ((120, 272), 30, zero, end),    # Tap halfway along the two-second track
        ]
        audio = 0
        errors = []
        for i, (action, block, offset, cue) in enumerate(steps):
            if isinstance(action, tuple):
                tap(*action)
            else:
                key(action)
            audio = crc32(check_audio(track_block(0, block), f'Block {block}'), audio)
            capture(captures, i)
            screen = bytes(pixels)
            actual = crc32(screen[40*480:66*480]), crc32(screen[66*480:266*480])
            print(i, f'{actual[0]:08x} {actual[1]:08x} {crc32(screen[22*480:]):08x}')
            if actual[0] != offset:
                errors.append(f'offset {i}')
            if actual[1] != cue:
                errors.append(f'cue {i}')
        print(f'PCM {audio:08x}')
    finally:
        lib.mre_close()
    require(not lib.mre_error(), 'ABookPlayer shutdown')
    require((drive / name).read_bytes() == cues and (drive / 'Pilot.wav').read_bytes() == track.getvalue(),
            'Changed track or cue file')
    require(not errors, 'Karaoke mismatch in ' + ', '.join(errors))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('app', type=Path)
    parser.add_argument('root', type=Path)
    parser.add_argument('--exact', action='store_true', help='use the lowercase .lrc control')
    parser.add_argument('--cold', action='store_true', help='resume before the LRC lookup')
    parser.add_argument('--captures', type=Path)
    args = parser.parse_args()
    run(args.app, args.root, args.exact, args.cold, args.captures)
