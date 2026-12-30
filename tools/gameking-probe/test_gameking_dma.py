#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Measure ST2204 DMA on the DAC and across a frame boundary on both boards."""
import argparse
import subprocess
import sys
from ctypes import CDLL, c_bool, c_size_t, c_void_p
from pathlib import Path
from tempfile import TemporaryDirectory
from zlib import crc32

from test import Core, write_command

IO = 28 + 16  # v1 header and CPU
MODELS = (('gameking', 6000000), ('gamekin3', 8000000))


class DmaCore(Core):
    def __init__(self, lib):
        self.path = lib.resolve()
        super().__init__(self.path)
        self.replace_ = CDLL(str(self.path)).pocket_can_replace_state
        self.replace_.argtypes, self.replace_.restype = (c_void_p, c_size_t), c_bool

    def can_replace(self, slot):
        return self.replace_(slot, len(slot))


def stores(*pairs):
    # LDA immediate, STA zero page. Five CPU cycles per pair.
    return b''.join(bytes((0xa9, value, 0x85, reg)) for reg, value in pairs)


def program(ticks, body):
    # T0 at CPU/2048, no auto-reload. PRS starts on cycle 18.
    code = stores((0x24, 0x23), (0x25, 256 - ticks), (0x3e, 4), (0x23, 0x40)) + body
    rom = bytearray(524288)
    rom[0x4000:0x4000 + len(code)] = code
    rom[0x7ffd] = 0x40
    return rom


def step(core, buttons=0):
    core.step(buttons, core.frame, core.pcm)
    return core.frame.raw, core.pcm.raw, core.save()


def mismatches(pcm, expected):
    samples = memoryview(pcm).cast('h')
    assert len(samples) == 1600 and samples[::2] == samples[1::2]
    return sum(sample != expected(i) * 128 for i, sample in enumerate(samples[::2]))


def dac(core, cmd, boot, model, hz):
    # CLI, transfer 4096 bytes from $5000 to the fixed DAC port, then WAI.
    # The T0 handler marks the moment the CPU can take its queued interrupt.
    rom = program(1, b'\x58' + stores((0x29, 0x50), (0x2a, 0x14), (0x2d, 0x1f),
                                     (0x2c, 0xff)) + b'\xcb\xdb')
    rom[0x4100:0x4105] = stores((0x14, 127)) + b'\x40'  # RTI
    rom[0x7ff5] = 0x41
    rom[0x5000:0x6000] = bytes((i // 64 - 32) & 255 for i in range(4096))
    boot.write_bytes(rom)
    write_command(cmd, model, boot, None)
    assert core.open(cmd)
    _, pcm, state = step(core)
    core.close()

    def expected(i):
        # The last STA finishes on cycle 42. Each byte takes two clocks.
        elapsed = (i + 1) * hz // 48000 - 42
        if elapsed >= 8192 + 10:  # seven clocks for IRQ entry, two for LDA, then STA
            return 127
        return (min(elapsed // 2, 4096) - 1) // 64 - 32

    assert state[IO + 0x28:IO + 0x2c] == bytes.fromhex('00 60 14 00')
    wrong = mismatches(pcm, expected)
    marker = memoryview(pcm).cast('h')[::2].tolist().index(127 * 128)
    print(f'{model} DAC marker at pair {marker}, {wrong}/800 wrong')
    return wrong


def resume_input(core, cmd):
    slot = cmd.with_suffix('.slot').read_bytes()
    assert core.open(cmd) and core.load(slot) and core.save() == slot
    sys.stdout.buffer.write(b''.join(step(core)))
    core.close()


def input_latch(core, cmd, boot, model, hz):
    # A single-byte DMA reads port B on the last clock of the frame.
    # Release the buttons before the first clock of the next frame.
    ticks = 48 if model == 'gameking' else 64
    delay = hz // 60 - 1 - (18 + ticks * 2048 + 2)
    # Use a three-clock LDA for odd delays, then two-clock NOPs.
    padding = b'\xa5\x01' if delay % 2 else b''
    padding += b'\xea' * ((delay - (3 if padding else 0)) // 2)
    setup = stores((0x28, 1), (0x2a, 0x14)) + b'\xcb'  # WAI
    boot.write_bytes(program(ticks, setup + padding + b'\x64\x2c\xdb'))  # STZ DCNTL, STP
    write_command(cmd, model, boot, None)
    assert core.open(cmd)
    _, pcm, slot = step(core, 0x180)
    assert not any(pcm) and slot[32:34] == b'\x01\0' and slot[IO + 0x2c] == 0x7b
    tail = step(core)
    core.close()
    assert not mismatches(tail[1], lambda i: 0x7b)
    cmd.with_suffix('.slot').write_bytes(slot)
    replay = subprocess.check_output([sys.executable, '-B', __file__, '--lib', core.path, '--resume-input', cmd])
    assert replay == b''.join(tail)
    print(f'{model} one-byte input latch survived release and cold restore')


def display(core, previous, cmd, boot, cart, model, hz):
    # Wake on T0 with I set, copy $FC00 across a source bank to $0200,
    # then report the current controller port on the DAC and stop.
    ticks = 48 if model == 'gameking' else 64
    setup = stores((0x36, 0x80), (0x29, 0xfc), (0x2b, 2), (0x2d, 7), (0x41, 5))
    boot.write_bytes(program(ticks, setup + bytes.fromhex('a9 ff cb 85 2c a5 01 85 14 db')))
    data = bytes(i % 251 + 1 for i in range(2048))
    cart.write_bytes(bytes(0x7c00) + data)
    write_command(cmd, model, boot, cart)
    assert core.open(cmd)
    if previous:
        assert previous.open(cmd)
        old = previous.save()
        assert core.load(old) and core.save() == old
    first, _, slot = step(core)
    second, pcm, end = step(core, 0x180)  # Right + A only after the boundary
    assert len(slot) == 43232 and int.from_bytes(slot[4:8], 'little') == 1
    assert end[IO + 0x200:IO + 0xa00] == data
    # WAI resumes on the request cycle itself. STA takes three clocks.
    start = 18 + ticks * 2048 + 2
    elapsed = hz // 60 - start
    written = elapsed // 2
    partial = slot[IO + 0x200:IO + 0xa00]
    # LDA $01 starts after the final write. STA $14 follows three cycles later.
    wrong = mismatches(pcm, lambda i: 0x7b if (801 + i) * hz // 48000 >= start + 4096 + 4 else 0)
    print(f'{model} LCD buffer {sum(map(bool, partial))}/{written} expected bytes, '
          f'picture changed={first != second}, input {wrong}/800 wrong')
    if partial != data[:written].ljust(2048, b'\0') or first == second or wrong:
        core.close()
        if previous:
            previous.close()
        return False
    assert int.from_bytes(slot[32:34], 'little') == 4096 - elapsed
    assert slot[IO + 0x2c] == (data[written] if elapsed % 2 else 0)
    assert core.can_replace(slot) and core.save() == end
    if previous:
        assert not previous.load(slot) and not previous.can_replace(slot)
        assert previous.load(end) and previous.save() == end
        previous.close()
    core.close()
    assert core.open(cmd) and core.load(slot) and core.save() == slot
    # Oversized counter, missing flag, WAI, then inconsistent read/write phase.
    phase_error = (40, 0x81) if elapsed % 2 else (IO + 0x2c, 1)
    for offset, value in ((33, 0x21), (40, 0), (41, 1), phase_error):
        bad = bytearray(slot)
        bad[offset] = value
        bad[24:28] = crc32(bad[28:]).to_bytes(4, 'little')
        assert not core.can_replace(bytes(bad)) and not core.load(bytes(bad)) and core.save() == slot
    assert step(core, 0x180) == (second, pcm, end)
    core.close()
    return True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--previous', type=Path, help='also check old players with idle and active slots')
    parser.add_argument('--resume-input', type=Path, help=argparse.SUPPRESS)
    args = parser.parse_args()
    core = DmaCore(args.lib)
    if args.resume_input:
        return resume_input(core, args.resume_input)
    previous = DmaCore(args.previous) if args.previous else None
    with TemporaryDirectory() as tmp:
        cmd, boot, cart = (Path(tmp) / name for name in ('dma.portable', 'boot', 'cart'))
        failed = False
        for model, hz in MODELS:
            failed |= bool(dac(core, cmd, boot, model, hz))
            failed |= not display(core, previous, cmd, boot, cart, model, hz)
        if failed:
            raise SystemExit('DMA timing mismatch')
        for model, hz in MODELS:
            input_latch(core, cmd, boot, model, hz)
    print('Both DMA destinations and mid-transfer resumes passed')


if __name__ == '__main__':
    main()
