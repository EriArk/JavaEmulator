#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare GM-218 homebrew startup with immediate and timed silent effects."""
import argparse
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from zlib import crc32

import fixtures
from test import Core, EXTERNAL, write_command
from test_gameking_commands import MEMORY, SOUNDS, commands, pointer


def step(core, frame, play):
    # Tap A to start. Try Left+A during the intro, release, then try again in play.
    keys = 256 if 12 <= frame < 15 else 0
    if 36 <= frame < 48 or play <= frame < play + 12:
        keys = 256 | 64
    core.step(keys, core.frame, core.pcm)
    assert core.pcm.raw == bytes(3200)
    return core.frame.raw, core.save()


def check_scene(name, immediate, opening, moved):
    # Non-white columns on the 48-pixel LCD. Check the early projectile
    # and the player's new position and shot after the second Left+A.
    def ink(lcd, y):
        row = lcd[y * 192:(y + 1) * 192:4]
        return [x for x, value in enumerate(row) if value != 255]

    if name == 'aerial.gk':
        assert ink(immediate, 10) == [5, 6, 7, 8, 9]
        assert ink(opening, 10) == [5, 6, 7]
        assert ink(moved, 10) == [2, 3, 4, 15, 16]
    else:
        assert ink(immediate, 24) == [23, 24] and not ink(opening, 24)
        assert ink(opening, 31) == [22, 23, 24, 25]
        assert ink(moved, 31) == [19, 20, 21, 22] and ink(moved, 20) == [22, 23]


def compare(core, cart, data, root, captures):
    rate, names = SOUNDS[cart.name]
    start = names.index('start')
    entry = pointer(data, 0x50) + 6 * start
    length = int.from_bytes(data[entry + 3:entry + 5], 'little')
    assert data[pointer(data, entry) + length] == 0
    samples = length * 2 + 1
    cycles = samples * 256 * (8 - rate)
    # Each 60 Hz frame advances 100,000 cycles at 6 MHz.
    duration = cycles // 100000
    play = 12 + duration + 4
    intro = [(0x44, rate, 0, 0), (0x4e, 0, 0, 0), (0x4b, start, 255, 1)]
    music = (0x4a, names.index('bgm'), 255, 0)
    fire = (0x4b, names.index('fire'), 255, 1)

    def capture(name, lcd):
        if captures:
            (captures / (name + '.xrgb')).write_bytes(lcd)

    boot, cmd = root / 'jump.bin', root / 'game.portable'
    write_command(cmd, 'gameking', boot, cart)
    boot.write_bytes(fixtures.jump_bank(trace_sound=True))
    assert core.open(cmd)
    before = []
    for frame in range(18):
        lcd, old = step(core, frame, play)
        assert not old[MEMORY + 0x9b] & 8
        before.append((lcd, commands(old)))
    core.close()
    assert before[-1][1][:5] == intro + [music, fire]
    early = next(i for i, (_, log) in enumerate(before) if music in log)
    print(f'{cart.name} immediate return requested music at {early}, fire by frame 17')

    boot.write_bytes(fixtures.jump_bank(timed_effects=True))
    assert core.open(cmd) and not core.load(old)  # different launcher CRC
    waiting, suffix = [], {}
    checkpoint = play - 5
    for frame in range(play + 18):
        lcd, state = step(core, frame, play)
        log = commands(state)
        if frame == checkpoint:
            late = state
        if frame > checkpoint:
            suffix[frame] = lcd, state
        if music not in log and state[MEMORY + 0x9b] & 8:
            assert log == intro
            if not waiting:
                opening = lcd
                assert lcd != before[0][0]
                capture('intro', lcd)
            assert lcd == opening, frame
            waiting.append(frame)
    core.close()
    assert waiting == list(range(early, early + duration)), waiting
    resume = waiting[-1] + 1
    assert commands(suffix[resume][1]) == intro + [music]
    changed = next(i for i, (pixels, _) in suffix.items() if pixels != opening)
    assert changed >= resume
    check_scene(cart.name, before[-1][0], opening, lcd)
    capture('immediate', before[-1][0])
    capture('change', suffix[changed][0])
    print(f'{length} bytes, {samples} intervals, {cycles} cycles, busy at frames '
          f'{waiting[0]}..{waiting[-1]}, LCD {crc32(opening):08x}, music at {resume}, '
          f'first LCD change at {changed}')

    # Resume just before the last interrupt. Check input after the intro
    # and compare every LCD and v1 state across the transition and shot.
    assert len(late) == 43232 and late[4:8] == (1).to_bytes(4, 'little')
    shot = next(i for i, (_, s) in suffix.items() if fire in commands(s))
    assert shot >= play and suffix[shot][1][MEMORY + 0x9b] & 8
    assert not state[MEMORY + 0x9b] & 8 and lcd != opening
    capture('shot', suffix[shot][0])
    capture('moved', lcd)

    assert core.open(cmd) and core.load(late) and core.save() == late
    for i, expected in suffix.items():
        assert step(core, i, play) == expected, i
    core.close()
    print(f'Left+A at {play}, fire at {shot}, release at {play + 12}, '
          f'{len(suffix)} replayed frames and states matched, PCM silent')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--homebrew', type=Path, required=True)
    parser.add_argument('--captures', type=Path, help='new private directory for selected 48x32 XRGB frames')
    args = parser.parse_args()
    cart = args.homebrew.resolve()
    data = cart.read_bytes()
    if cart.name not in SOUNDS or sha256(data).hexdigest() != EXTERNAL[cart.name]:
        parser.error('Expected the pinned aerial.gk or antiair.gk')
    if args.captures:
        args.captures.mkdir()
    with TemporaryDirectory() as tmp:
        compare(Core(args.lib.resolve()), cart, data, Path(tmp), args.captures)


if __name__ == '__main__':
    main()
