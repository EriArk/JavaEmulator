#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check yAnl tracker editing and cold resume from a local direct-boot Gtris slot."""
import argparse
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from zlib import crc32

import test as core


GAME = '6ae1e28059026200bf63061522f3aaf15be1be0a3544097f06a3f2aa603a7693'
TRACKER_SLOT = '4148ceba47ba8b8c5f548c0c02260fda12cd01d566ce3055bcbe8dc6496c700d'
B, SELECT, START, UP, DOWN, LEFT, RIGHT, A, L, R = (1 << i for i in (0, 2, 3, 4, 5, 6, 7, 8, 10, 11))

# Each entry starts at the given zero-based frame and lasts until the next entry.
INPUT = {
    760: R, 763: 0, 769: START | L, 772: 0,     # Enter edit on R release, pause.
    781: LEFT, 784: 0, 787: RIGHT | DOWN, 790: 0,
    792: B, 795: 0, 797: LEFT | UP, 800: 0,     # Copy across channels.
    802: A, 805: 0, 811: SELECT | UP, 814: 0,  # Audition, then change the period.
    817: SELECT | RIGHT, 820: 0, 823: B, 826: 0,
    829: START | L, 832: 0, 837: SELECT, 840: 0,
    845: START, 849: 0,                         # Rotate the piece back in Gtris.
}
SCREENS = {
    780: 0x16372f76, 791: 0xfad1d2df, 796: 0xbe99c97f, 801: 0x88e00a2b,
    810: 0x4df7da72, 816: 0x23d4e835, 822: 0x5d8bca39, 836: 0x0c63c855,
    844: 0x49a49e95, 852: 0xe6e00f0a,
}
UNCHANGED_SCREENS = {**SCREENS, 816: 0x4df7da72, 822: 0x93b4fb6c, 836: 0x6240fa12}


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def check_patterns(original, state, period):
    # The active M.K. module in this exact version-1 slot has 16 four-channel patterns.
    start = 0x29f08c
    require(original[start-4:start] == b'M.K.', 'unexpected module layout')
    expected = bytearray(original[start:start + 16 * 1024])
    source = 2 * 1024 + 32 * 16 + 4
    target = 2 * 1024 + 33 * 16
    require(expected[source:source+4] == bytes.fromhex('00 87 40 00'), 'unexpected source note')
    require(expected[target:target+4] == bytes.fromhex('00 00 0a 09'), 'unexpected destination')
    expected[target:target+4] = bytes((0, period, 0x40, 0))
    require(state[start:start + len(expected)] == expected, f'unexpected pattern edit at period {period}')


def check_control(reference, hashes):
    # Skip only Select + Up. The display changes while paused, before the PCM does.
    video, audio = [], []
    for i, (expected, actual) in enumerate(zip(reference[:-1], hashes[:-1]), 804):
        frame, xrgb, pcm = expected.split()
        require(frame == str(i), 'misaligned reference')
        _, observed_xrgb, observed_pcm = actual.split()
        if xrgb != observed_xrgb:
            video.append(i)
        if pcm != observed_pcm:
            audio.append(i)
    require(len(video) == 31 and video[0] == 812 and video[-1] == 847, 'unexpected video difference')
    require(audio == list(range(833, 842)), 'unexpected PCM difference')
    print('Keeping period 135 changed 31 frames and PCM blocks 833 through 841')


def play(original, run, mode):
    replay = mode != 'record'
    control = mode == 'control'
    screens = UNCHANGED_SCREENS if control else SCREENS
    slot = run / 'frame-804.slot'
    trace = run / 'trace.txt'
    if replay:
        saved = slot.read_bytes()
        require(core.restore(saved), 'could not resume audition')
        require(core.checkpoint() == saved, 'audition slot changed on restore')
        check_patterns(original, saved, 135)
    else:
        require(not run.exists(), 'record requires a new reference directory')
        require(core.restore(original), 'could not restore tracker')
    hashes = []
    buttons = A if replay else 0
    for frame in range(804 if replay else 760, 853):
        buttons = 0 if control and frame == 811 else INPUT.get(frame, buttons)
        core.lib.gp_frame(buttons, core.pixels, core.stereo)
        if frame in screens:
            require(crc32(core.pixels) == screens[frame], f'unexpected screen at {frame}')
        silent = 773 <= frame <= 802 or 805 <= frame <= 830
        if silent:
            require(not any(core.stereo), f'nonzero audio while paused at {frame}')
        else:
            require(min(core.stereo) < max(core.stereo), f'constant audio at {frame}')
        if frame == 803:
            # The first audible block has ended. A is still down for the next block.
            saved = core.checkpoint()
            check_patterns(original, saved, 135)
        if frame >= 804:
            hashes.append(f'{frame} {sha256(core.pixels).hexdigest()} {sha256(core.stereo).hexdigest()}')
    final = core.checkpoint()
    check_patterns(original, final, 135 if control else 143)
    hashes.append(sha256(final).hexdigest())
    if replay:
        reference = trace.read_text(encoding='ascii').splitlines()
        require(len(reference) == len(hashes), 'incomplete reference')
        if control:
            check_control(reference, hashes)
        else:
            for i, (expected, actual) in enumerate(zip(reference, hashes)):
                where = f'frame {804 + i}' if i < len(hashes) - 1 else 'final state'
                require(expected == actual, f'cold replay differs at {where}')
    else:
        run.mkdir()
        with slot.open('xb') as out:
            out.write(saved)
        with trace.open('x', encoding='ascii') as out:
            out.write('\n'.join(hashes) + '\n')
    print(mode, len(hashes) - 1, 'video and PCM blocks from frame 804')
    print('Audition', sha256(saved).hexdigest())
    print('Final', hashes[-1])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path)
    parser.add_argument('frame760', type=Path, help='Pre-760 slot from the fresh system palette run')
    parser.add_argument('run', type=Path, help='New reference directory for record, then reuse it')
    parser.add_argument('mode', choices=['record', 'replay', 'control'],
                        help='Record the edit, resume with A held or resume without changing pitch')
    args = parser.parse_args()
    original = args.frame760.read_bytes()
    require(sha256(original).hexdigest() == TRACKER_SLOT, 'wrong initial tracker slot')
    require(sha256(args.game.read_bytes()).hexdigest() == GAME, 'wrong yAnl release')
    with TemporaryDirectory() as saves:
        require(core.lib.gp_open(bytes(args.game), bytes(Path(saves))), 'cannot open yAnl')
        try:
            play(original, args.run, args.mode)
        finally:
            core.lib.gp_close()
