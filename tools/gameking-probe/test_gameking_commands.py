#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Trace Inufuto's sound requests and check the corresponding cartridge reads."""
import argparse
from hashlib import sha256
from pathlib import Path
from struct import iter_unpack
from tempfile import TemporaryDirectory

import fixtures
from test import Core, EXTERNAL, mask, write_command


# Rate index and input order from each GameKing makefile. These are the
# two pinned homebrew editions, not general cartridge format detection.
SOUNDS = {
    'aerial.gk': (3, ('fire', 'highBang', 'lowBang', 'up', 'start', 'over', 'bgm')),
    'antiair.gk': (4, ('fire', 'highBang', 'lowBang', 'start', 'over', 'bgm')),
}
MEMORY = 28 + 16  # v1 header and CPU precede the register file and RAM


def pointer(data, at):
    low, high, bank = data[at:at + 3]
    assert high & 0x80 and bank & 0x80
    return ((bank & 127) << 15) | ((high & 127) << 8) | low


def check_reads(core, cmd, boot, data, start, length):
    # A separate generated program copies up to 4096 bytes into $0200.
    # Split at the DMA count limit, deliberately not at bank boundaries.
    end = start + length
    assert end <= len(data)
    crossings = 0
    for pos in range(start, end, 4096):
        count = min(4096, end - pos)
        source = 0x8000 | (pos & 0x7fff)
        crossings += source + count > 0x10000
        code = bytearray()
        for reg, value in ((0x36, 0x80 | (pos >> 15)), (0x28, source & 255),
                           (0x29, source >> 8), (0x2a, 0), (0x2b, 2), (0x2d, (count - 1) >> 8),
                           (0x2c, (count - 1) & 255)):
            code.extend((0xa9, value, 0x85, reg))
        code.append(0xdb)  # STP
        rom = bytearray(524288)
        rom[0x4000:0x4000 + len(code)] = code
        rom[0x7ffd] = 0x40
        boot.write_bytes(rom)
        assert core.open(cmd)
        core.step(0, core.frame, core.pcm)
        state = core.save()
        core.close()
        dest = MEMORY + 0x200
        assert state[dest:dest + count] == data[pos:pos + count], pos
    return crossings


def check_table(core, cmd, boot, data, names):
    # MakeSoundRom.csx writes a six-byte entry per input and a trailing
    # zero byte following each ADPCM payload. No codec is assumed here.
    check_reads(core, cmd, boot, data, 0x50, 3)
    table = pointer(data, 0x50)
    cursor = table + 6 * len(names)
    assert table >> 15 == (cursor - 1) >> 15
    check_reads(core, cmd, boot, data, table, cursor - table)
    crossings = total = 0
    for index, name in enumerate(names):
        entry = table + 6 * index
        assert pointer(data, entry) == cursor and data[entry + 5] == 0
        size = int.from_bytes(data[entry + 3:entry + 5], 'little')
        assert size > 0 and data[cursor + size] == 0
        crossings += check_reads(core, cmd, boot, data, cursor, size + 1)
        print(f'ID {index} {name} at {cursor:#x}, {size} bytes')
        cursor += size + 1
        total += size
    assert crossings == 2
    print(f'DMA matched {total} payload bytes plus padding, {crossings} bank crossings')


def commands(state):
    offset = MEMORY + 0xf3f
    length = state[offset]
    assert length < 64 and length % 4 == 0  # reject a saturated trace
    return list(iter_unpack('4B', state[offset + 1:offset + 1 + length]))


def trace(core, cmd, boot, cart, rate, names):
    boot.write_bytes(fixtures.jump_bank(trace_sound=True))
    assert core.open(cmd)
    silence = bytes(len(core.pcm))

    def run(start, end):
        for i in range(start, end):
            core.step(mask(cart.stem, i), core.frame, core.pcm)
            assert core.pcm.raw == silence, i
        return commands(core.save())

    before = run(0, 161)
    after = run(161, 269)
    core.close()
    assert before[:4] == [(0x44, rate, 0, 0), (0x4e, 0, 0, 0),
                          (0x4b, names.index('start'), 255, 1), (0x4a, names.index('bgm'), 255, 0)]
    assert after[:len(before)] == before
    assert all(op == 0x4b and index < len(names) and end == 255 and repeat == 1
               for op, index, end, repeat in after[4:])
    effects = [names[entry[1]] for entry in after[len(before):]]
    assert effects == ['fire'] * 3 + ['fire' if cart.name == 'aerial.gk' else 'highBang']
    print(f'{cart.name} requested rate index {rate}, stop, start and a bgm loop')
    print(f'{len(after)} calls in 269 silent frames, final 108 with Right+A requested', *effects)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--homebrew', type=Path, required=True)
    args = parser.parse_args()
    cart = args.homebrew.resolve()
    data = cart.read_bytes()
    if cart.name not in SOUNDS or sha256(data).hexdigest() != EXTERNAL[cart.name]:
        parser.error('Expected the pinned aerial.gk or antiair.gk')
    rate, names = SOUNDS[cart.name]
    core = Core(args.lib.resolve())
    with TemporaryDirectory() as tmp:
        boot, cmd = Path(tmp) / 'trace.bin', Path(tmp) / 'trace.portable'
        write_command(cmd, 'gameking', boot, cart)
        check_table(core, cmd, boot, data, names)
        trace(core, cmd, boot, cart, rate, names)


if __name__ == '__main__':
    main()
