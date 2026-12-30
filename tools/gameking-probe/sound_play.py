#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check AntiAir scoring and a second fire request during a silent GM-218 effect."""
import argparse
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory
from zlib import crc32

import fixtures
from test import Core, EXTERNAL, write_command
from test_gameking_commands import MEMORY, SOUNDS, commands, pointer


INTRO_SLOT = '5a855cbd19de5419eabfa464e8315b50def10bf5b777feddc087ca803ef477cf'
BRANCH = 297
END = 346


def durations(data):
    table = pointer(data, 0x50)
    ticks = {}
    for index, name in enumerate(SOUNDS['antiair.gk'][1][:2]):
        entry = table + 6 * index
        start = pointer(data, entry)
        length = int.from_bytes(data[entry + 3:entry + 5], 'little')
        assert length and data[entry + 5] == data[start + length] == 0
        ticks[index] = 2 * length + 1  # includes the low half of the pad
        print(f'B {index} {name} at {start:#x}, {length} bytes, {ticks[index]} ticks')
    return ticks


def remaining(state):
    # Only the timed launcher uses this private byte count and half-byte flag.
    pos = MEMORY + 0xf30
    count = int.from_bytes(state[pos:pos + 2], 'little')
    half = state[pos + 2]
    assert half in (0, 1)
    if not state[MEMORY + 0x9b] & 8:
        assert count == half == 0
        return 0
    return 2 * count + 1 - half


def check_lcd(n, lcd, shoot):
    def ink(y):
        return [x for x, value in enumerate(lcd[192*y:192*(y+1):4]) if value != 255]

    # The first two rows distinguish the three observed scores on the 48x32 LCD.
    score = tuple(tuple(x for x in ink(y) if x < 11) for y in (0, 1))
    if n < 265:
        assert score == ((0, 1, 2, 4, 5, 6), (0, 2, 4, 6)), n  # 00
    elif n < 329 or not shoot:
        assert score == ((2, 4, 5, 6, 8, 9, 10), (2, 4, 6, 8, 10)), n  # 100
    else:
        assert score == ((0, 1, 2, 4, 5, 6, 8, 9, 10), (2, 4, 6, 8, 10)), n  # 200
    if n == 249:
        assert ink(31) == [22, 23, 24, 25] and ink(20) == [23, 24]
    if n == 315:
        assert ink(31) == [31, 32, 33, 34] and ink(20) == ([31, 32] if shoot else [])
    if n == END:
        assert ink(10) == ([] if shoot else list(range(33, 39)))


def play(core, mode, work, slot, ticks):
    record = mode == 'record'
    shoot = mode != 'control'
    start = 227 if record else BRANCH
    reference = work / 'record'
    output = work / mode
    assert len(slot) == 43232 and slot[4:8] == (1).to_bytes(4, 'little')
    assert core.load(slot) and core.save() == slot
    print(f'{mode} restored {start} {sha256(slot).hexdigest()}')
    if mode != 'replay':
        output.mkdir(mode=0o700)

    events = {229: (0x4a, 5, 255, 0), 235: (0x4b, 0, 255, 1), 265: (0x4b, 1, 255, 1)}
    expected = [(0x44, 4, 0, 0), (0x4e, 0, 0, 0), (0x4b, 3, 255, 1)]
    expected.extend(call for n, call in events.items() if n <= start)
    assert commands(slot) == expected
    if not record:
        assert remaining(slot) == 720
    checks = {228: 2, 229: 0, 235: 817, 244: 0, 265: 3845, 267: 3650,
              BRANCH: 720, 298: 623}
    if shoot:
        events.update({299: (0x4b, 0, 255, 1), 329: (0x4b, 1, 255, 1)})
        checks.update({299: 792, 307: 11, 308: 0, 329: 3821, END: 2161})
    else:
        checks.update({299: 525, 304: 37, 305: 0, END: 0})

    digest = sha256()
    for n in range(start + 1, END + 1):
        keys = 8 if 232 <= n <= 236 else 0  # Start alone
        if 268 <= n <= 305:
            keys = 128  # Right
            if shoot and n >= 298:
                keys |= 256  # A
        core.step(keys, core.frame, core.pcm)
        lcd, pcm, state = core.frame.raw, core.pcm.raw, core.save()
        assert pcm == bytes(3200), n
        check_lcd(n, lcd, shoot)
        if n in events:
            expected.append(events[n])
        assert commands(state) == expected, n
        left = remaining(state)
        if n in checks:
            assert left == checks[n], (n, left)
            print(f'{n} keys {keys} calls {len(expected)} last {expected[-1]} '
                  f'left {left} LCD {crc32(lcd):08x}')
        if n in events and events[n][0] == 0x4b:
            # At 100,000 cycles per step, rate 4 allows at most 98 ticks.
            assert 0 <= ticks[events[n][1]] - left <= 98, n

        if (record and (n >= 267 or n in (235, 249, 264, 265))) or (
                mode == 'control' and n in (299, 315, 329, END)):
            (output / f'{n}.slot').write_bytes(state)
            (output / f'{n}.xrgb').write_bytes(lcd)
        if n > BRANCH:
            if mode == 'replay':
                assert lcd == (reference / f'{n}.xrgb').read_bytes(), n
                assert state == (reference / f'{n}.slot').read_bytes(), n
            digest.update(lcd + pcm + state)
    print(f'{mode} {END-BRANCH} frames from {BRANCH+1}, silent PCM, '
          f'LCD+PCM+v1 SHA-256 {digest.hexdigest()}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('mode', choices=('record', 'replay', 'control'))
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--homebrew', type=Path, required=True)
    parser.add_argument('--work', type=Path, required=True, help='existing private directory for all three runs')
    parser.add_argument('--slot', type=Path, help='record only, timed-launcher v1 slot after frame 227')
    args = parser.parse_args()
    if not __debug__:
        parser.error('This probe requires Python assertions')
    if (args.mode == 'record') != (args.slot is not None):
        parser.error('Supply --slot for record only')
    cart = args.homebrew.resolve()
    data = cart.read_bytes()
    if sha256(data).hexdigest() != EXTERNAL['antiair.gk']:
        parser.error('Expected the pinned AntiAir Mini cartridge')
    if args.slot:
        slot = args.slot.read_bytes()
        if sha256(slot).hexdigest() != INTRO_SLOT:
            parser.error('Expected the AntiAir guest probe checkpoint after frame 227')
    else:
        slot = (args.work / 'record' / f'{BRANCH}.slot').read_bytes()
    with TemporaryDirectory(dir=args.work) as tmp:
        root = Path(tmp).resolve()
        boot, cmd = root / 'jump.bin', root / 'play.portable'
        boot.write_bytes(fixtures.jump_bank(timed_effects=True))
        write_command(cmd, 'gameking', boot, cart)
        core = Core(args.lib.resolve())
        assert core.open(cmd)
        try:
            play(core, args.mode, args.work, slot, durations(data))
        finally:
            core.close()


if __name__ == '__main__':
    main()
