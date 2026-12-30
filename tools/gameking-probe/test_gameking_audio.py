#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check ST2204 DAC reloads or trace a homebrew call to the test launcher's silent stub."""
import argparse
from hashlib import sha256
from pathlib import Path
from tempfile import TemporaryDirectory

import fixtures
from test import Core, EXTERNAL, write_command


def diagnostic(mode, pitch):
    # Four LDA immediate / STA zero-page pairs enable IRQ 1, set PSG1 and
    # arm the timer. CLI, WAI and BRA leave the CPU waiting between IRQs.
    code = bytearray()
    for address, value in ((0x3e, 2), (0x12, pitch & 255), (0x13, pitch >> 8), (0x16, mode)):
        code.extend((0xa9, value, 0x85, address))
    code.extend(bytes.fromhex('58 cb 80 fd'))
    rom = bytearray(524288)
    rom[0x4000:0x4000 + len(code)] = code
    rom[0x4100:0x4103] = bytes.fromhex('e6 14 40')  # INC DAC, RTI
    rom[0x7ff6:0x7ff8] = bytes.fromhex('00 41')
    rom[0x7ffd] = 0x40
    return rom


def expected(i, hz, rate, ticks):
    # In the pinned CPU the fourth store executes on cycle 18. The IRQ
    # takes seven more cycles to reach INC. Count whole periods from the
    # start in one division, independent of the board's reload algorithm.
    cycles = (i + 1) * hz // 48000
    interrupts = (cycles - 18 - 7) * rate // (ticks * hz)
    return ((interrupts + 128) % 256 - 128) * 128


def frame(core):
    core.step(0, core.frame, core.pcm)
    return core.pcm.raw


def check(core, previous, cmd, hz, rate, ticks):
    assert core.open(cmd)
    first = frame(core)
    saved = core.save()
    assert len(saved) == 43232 and int.from_bytes(saved[4:8], 'little') == 1
    tail = b''.join(frame(core) for _ in range(3))
    final = core.save()
    core.close()
    assert core.open(cmd) and core.load(saved) and core.save() == saved
    assert b''.join(frame(core) for _ in range(3)) == tail and core.save() == final
    if previous:
        assert previous.open(cmd)
        old_first = frame(previous)
        old = previous.save()
        # The v1 CPU snapshot ends at file byte 43. Check the phase of
        # the next scheduled request against its absolute deadline.
        pending = (hz // 60 - 18) * rate // (ticks * hz) + 1
        assert saved[43] == -(pending * ticks * hz * 256 // rate) % 256
        assert core.load(old) and core.save() == old
        assert previous.load(saved) and previous.save() == saved
        if rate == hz:
            assert (old_first, old) == (first, saved)
        previous.close()
    core.close()
    samples = memoryview(first + tail).cast('h')
    assert samples[::2] == samples[1::2]
    return sum(value != expected(i, hz, rate, ticks) for i, value in enumerate(samples[::2]))


def check_commands(core, boot, cmd, cart):
    assert cart.name in ('aerial.gk', 'antiair.gk')
    assert sha256(cart.read_bytes()).hexdigest() == EXTERNAL[cart.name]
    boot.write_bytes(fixtures.jump_bank(count_effects=True))
    write_command(cmd, 'gameking', boot, cart)
    assert core.open(cmd)
    core.play(cart.stem, 0, 161)
    # The generated launcher counts $4b calls at $0ffb and returns. This
    # checks the boundary between a requested effect and actual DAC output.
    counter = 28 + 16 + 0xffb
    start = core.save()[counter]
    silence = bytes(len(core.pcm))
    for _ in range(108):
        core.step(128 | 256, core.frame, core.pcm)  # Right + A
        assert core.pcm.raw == silence
    calls = (core.save()[counter] - start) & 255
    core.close()
    assert calls == 4, (cart.name, calls)
    print(f'{cart.name} sent {calls} effect commands, 108 silent frames with the test launcher')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    options = parser.add_mutually_exclusive_group()
    options.add_argument('--previous', type=Path, help='also exchange v1 saves with this library')
    options.add_argument('--homebrew', type=Path, help='only check the launcher with aerial.gk or antiair.gk')
    args = parser.parse_args()
    core = Core(args.lib.resolve())
    previous = Core(args.previous.resolve()) if args.previous else None
    mismatches = 0
    with TemporaryDirectory() as tmp:
        root = Path(tmp).resolve()
        boot, cmd = root / 'counter.bin', root / 'counter.portable'
        if args.homebrew:
            check_commands(core, boot, cmd, args.homebrew.resolve())
            return
        for model, hz in (('gameking', 6000000), ('gamekin3', 8000000)):
            write_command(cmd, model, boot, None)
            # Control, pitch, source frequency and ticks per DAC request.
            cases = ((0x74, 0xfff, 32768, 1), (0x74, 0xff7, 32768, 9),
                     (0x71, 0xfff, 32768, 64), (0x44, 0xf40, hz, 192), (0x14, 0xfd0, hz, 192))
            for mode, pitch, rate, ticks in cases:
                boot.write_bytes(diagnostic(mode, pitch))
                count = check(core, previous, cmd, hz, rate, ticks)
                print(f'{model} mode ${mode:02x} period {ticks}/{rate} s, {count}/3200 pairs differ')
                mismatches += count
    if mismatches:
        raise SystemExit(f'{mismatches} incorrect stereo pairs')


if __name__ == '__main__':
    main()
