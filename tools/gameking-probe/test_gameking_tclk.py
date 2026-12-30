#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check how a counter write during a TCLK interval affects DAC service."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

from test import Core, write_command
from test_gameking_audio import frame


def program(timer, reload, write):
    # Start with 81 ticks remaining at CPU/2048.
    mode = 3 | (0x10 if reload else 0) | (0x20 if timer == 0 else 0)
    counter = 0x25 + 2 * timer
    stores = [(0x3e, 4 << timer), (counter - 1, mode), (counter, 175), (0x23, 0x40)]
    if write == 'once':
        # Set a four-tick load before the first prescaler tick.
        stores.append((counter, 252))
    code = bytearray()
    for register, value in stores:
        code.extend((0xa9, value, 0x85, register))
    if write == 'repeat':
        # CLI, LDA #175, STA T1C, BRA back to STA. A live counter restart
        # here would suppress every interrupt and leave the DAC silent.
        code.extend((0x58, 0xa9, 175, 0x85, counter, 0x80, 0xfc))
    else:
        code.extend(bytes.fromhex('58 cb 80 fd'))  # CLI, WAI, BRA back to WAI
    boot = bytearray(524288)
    boot[0x4000:0x4000 + len(code)] = code
    boot[0x4100:0x4103] = bytes.fromhex('e6 14 40')  # INC DAC, RTI
    boot[0x7ff5 - 2 * timer] = 0x41  # $FFF4 or $FFF2
    boot[0x7ffd] = 0x40
    return boot


def resume(core, cmd, state):
    assert core.open(cmd) and core.load(state) and core.save() == state
    tail = frame(core) + frame(core), core.save()
    core.close()
    return tail


def check(core, previous, cmd, hz, first, period):
    assert core.open(cmd)
    head = frame(core)
    saved = core.save()
    assert len(saved) == 43232 and int.from_bytes(saved[4:8], 'little') == 1
    tail = frame(core) + frame(core), core.save()
    core.close()
    assert resume(core, cmd, saved) == tail
    if previous:
        assert previous.open(cmd)
        frame(previous)
        old = previous.save()
        old_tail = frame(previous) + frame(previous), previous.save()
        previous.close()
        # All counter writes precede the checkpoint. Exchange the distinct
        # live counts and reload values without retiming older snapshots.
        assert resume(core, cmd, old) == old_tail
        assert resume(previous, cmd, saved) == tail
    samples = memoryview(head + tail[0]).cast('h')
    assert samples[::2] == samples[1::2]
    errors = 0
    for i, value in enumerate(samples[::2]):
        # Prescaler enabled on cycle 18, INC seven cycles after IRQ entry.
        ticks = ((i + 1) * hz // 48000 - 18 - 7) // 2048
        interrupts = 0 if ticks < first else 1 + (ticks - first) // period
        errors += value != 128 * interrupts
    return next((i for i, v in enumerate(samples[::2]) if v), None), errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--previous', type=Path, help='exchange v1 slots in both directions')
    args = parser.parse_args()
    core = Core(args.lib.resolve())
    previous = Core(args.previous.resolve()) if args.previous else None
    errors = 0
    with TemporaryDirectory() as tmp:
        boot, cmd = Path(tmp) / 'timer.bin', Path(tmp) / 'timer.portable'
        for model, hz in (('gameking', 6000000), ('gamekin3', 8000000)):
            write_command(cmd, model, boot, None)
            # Timer, auto-reload, live write, first deadline, subsequent period.
            for case in ((1, True, 'none', 81, 81), (0, True, 'once', 4, 4),
                         (1, False, 'once', 81, 256), (1, True, 'once', 81, 4),
                         (1, True, 'repeat', 81, 81)):
                timer, reload, write, first, period = case
                boot.write_bytes(program(timer, reload, write))
                # The loop keeps exercising the changed behavior after load.
                other = previous if write != 'repeat' else None
                start, wrong = check(core, other, cmd, hz, first, period)
                print(f'{model} T{timer} {reload=} write={write} first pair {start}, {wrong}/2400 differ')
                errors += wrong
    if errors:
        raise SystemExit(f'{errors} incorrect stereo pairs')


if __name__ == '__main__':
    main()
