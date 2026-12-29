#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the actual SM8521, both buses and the independent Game.com save path."""
import argparse
import ctypes as ct
import os
from pathlib import Path
import struct
from tempfile import TemporaryDirectory
import zlib

PALETTE = (0xdfff8f, 0x8fcf8f, 0x6f8f4f, 0x0f4f2f)


def rom(size, start, code):
    result = bytearray(size)
    result[start:start + len(code)] = code
    return result


def mov(reg, value):
    return bytes([0x58, value, reg])


def load(address):
    return bytes([0x38, 0x80]) + struct.pack('>H', address)


def store(address):
    return bytes([0x39, 0x80]) + struct.pack('>H', address)


def jump(address):
    return bytes([0x98]) + struct.pack('>H', address)


def cell(column):
    return 0xa000 + 40 * column


def cartridge(size, value):
    # Return a shade pattern in R0. Mapping bank 32 mirrors small cartridges.
    base = 0 if size <= 0x40000 or size == 0x1c0000 else 0x40000
    image = rom(size, base + 0x20, bytes([0xc0, value, 0xf8]))
    image[base + 5:base + 14] = b'TigerDMGC'
    return image


def diagnostic():
    # Internal reset entry -> external bank 1, no manufacturer code.
    internal = rom(4096, 0x20, mov(0x25, 1) + jump(0x2000))
    program = mov(0x1d, 0xf0) + mov(0x30, 0xb0) + mov(0x40, 0x88)
    # Count cold starts in battery RAM and show the previous count in column 4.
    program += load(0xe000) + store(cell(4)) + bytes([0x08, 0]) + store(0xe000)
    program += mov(0x26, 0x20)
    for slot in (1, 2):
        # A blank slot reads 0xff. BBS R0,0 skips the CALL in that case.
        program += mov(0x17, slot * 64) + load(0x4020) + bytes([0x88, 0, 3, 0x49, 0x40, 0x20])
        program += store(cell(slot-1))
    loop = 0x2000 + len(program)
    # Sample button lines, the first and last touch columns and a DAC ramp.
    program += mov(0x16, 0x7f) + mov(0x15, 255)
    program += load(0x14) + store(cell(2)) + load(0x15) + store(cell(3))
    program += mov(0x16, 255) + mov(0x15, 255) + load(0x14) + store(cell(5))
    program += mov(0x15, 0xfb) + load(0x14) + store(cell(6))
    program += mov(0x16, 0xbf) + mov(0x15, 255) + load(0x15) + store(cell(7))
    program += bytes([0x51, 9, 2, 0x48, 2, 0x4e])  # ADD R2,9 / MOV SGDA,R2
    # Select the visible cartridge from A, with one slot left active.
    program += mov(0x16, 0x7f) + mov(0x15, 255) + mov(0x17, 0x40)
    program += bytes([0x8f, 0x14, 3]) + mov(0x17, 0x80) + jump(loop)
    return internal, rom(262144, 0x2000, program)


def files(folder):
    firmware = folder / 'console'
    firmware.mkdir()
    internal, external = diagnostic()
    (firmware / 'internal.bin').write_bytes(internal)
    (firmware / 'external.bin').write_bytes(external)
    first, second = folder / 'slot 1.tgc', folder / 'slot 2.bin'
    first.write_bytes(cartridge(32768, 0x1b))
    second.write_bytes(cartridge(1835008, 0xe4))
    return firmware, first, second


def command(folder, firmware, first, second):
    path = folder / 'gamecom.portable'
    path.write_text(f'gamecom\n{firmware}\n{first or ""}\n{second or ""}\n')
    return path


class Host:
    def __init__(self, lib):
        core = ct.CDLL(str(lib.resolve()))
        def bind(name, result, *args):
            f = getattr(core, name)
            f.restype, f.argtypes = result, args
            return f
        ptr = ct.c_void_p
        self._open = bind('pocket_open_with_saves', ct.c_bool, ct.c_char_p, ct.c_char_p, ptr, ptr)
        self._step = bind('pocket_frame', None, ct.c_uint, ptr, ptr)
        self._save = bind('retro_serialize', ct.c_bool, ptr, ct.c_size_t)
        self._load = bind('retro_unserialize', ct.c_bool, ptr, ct.c_size_t)
        self._size = bind('retro_serialize_size', ct.c_size_t)
        self._close = bind('pocket_close', None)
        self.flush = bind('pocket_flush', ct.c_bool)
        self.uses_pen = bind('pocket_uses_pen', ct.c_bool)
        self.slot = bind('pocket_slot', ct.c_uint)
        self.pen = bind('pocket_pen', None, ct.c_int)
        self.frame = (ct.c_uint32 * 32000)()
        self.pcm = (ct.c_int16 * 1600)()

    def start(self, path, saves):
        width, height = ct.c_uint(), ct.c_uint()
        ok = self._open(os.fsencode(path), os.fsencode(saves), ct.byref(width), ct.byref(height))
        if ok:
            assert (width.value, height.value) == (200, 160)
            assert self.uses_pen()
        return ok

    def run(self, keys=0):
        for _ in range(3):
            self._step(keys, self.frame, self.pcm)
        return [sum(PALETTE.index(self.frame[y*200+x]) << (6-2*y) for y in range(4))
                for x in range(8)]

    def save(self):
        out = ct.create_string_buffer(self._size())
        assert 64000 < len(out) < 70000
        assert self._save(out, len(out))
        return out.raw

    def load(self, state):
        return self._load(bytes(state), len(state))

    def close(self):
        assert self.flush()
        self._close()
        assert not self.slot() and not self.uses_pen()


def verify(core, folder):
    firmware, first, second = files(folder)
    saves = folder / 'saves'
    saves.mkdir()
    path = command(folder, firmware, first, second)
    assert core.start(path, saves)
    plain = core.run()
    print('dual slot, keypad, previous start and stylus', plain, 'PCM', min(core.pcm), max(core.pcm))
    assert plain == [0x1b, 0xe4, 255, 255, 0, 255, 255, 255]
    assert core.slot() == 1 and min(core.pcm) < 0 < max(core.pcm)
    assert list(core.pcm[::2]) == list(core.pcm[1::2])
    core.pen(0)
    assert core.run(1 << 8)[2::4] == [127, 254] and core.slot() == 2
    core.pen(0x9c)
    assert core.run()[6:] == [255, 253]
    core.pen(-1)
    assert core.run()[6:] == [255, 255]
    for i, key in enumerate([4, 5, 6, 7, 2, 3, 10, 8]):
        assert core.run(1 << key)[2] == (255 ^ (1 << i)), key
    for key, column, bit in [(0,3,0), (9,3,1), (1,5,1), (12,5,0)]:
        assert not (core.run(1 << key)[column] & (1 << bit)), key
    state = core.save()
    core.run(1 << 8)
    assert core.load(state) and core.save() == state
    for bad in (state[:-1], state[:-1] + bytes([state[-1] ^ 1])):
        assert not core.load(bad) and core.save() == state
    # Even with a recalculated checksum, malformed scanline and timer fields
    # must fail before the previous session can change.
    for offset, value in [(12, 216), (25, 3), (40, 0xffffffff), (56, 4915200),
                          (68, 1600), (75, 0), (79, 65536), (86, 0), (90, 65536)]:
        invalid = bytearray(state)
        struct.pack_into('<I', invalid, 28 + offset, value)
        struct.pack_into('<I', invalid, 24, zlib.crc32(invalid[28:]))
        assert not core.load(invalid) and core.save() == state
    core.close()
    battery = saves / 'gamecom.sram'
    assert len(battery.read_bytes()) == 8192 and battery.read_bytes()[0] == 1
    assert core.start(path, saves) and core.run()[4] == 1
    assert core.load(state) and core.save() == state
    core.close()
    for a,b,expected in [(None,None,[255,255]), (first,None,[27,255]),
                         (None,second,[255,228]), (second,first,[228,27])]:
        assert core.start(command(folder,firmware,a,b), saves)
        assert not core.load(state)
        assert core.run()[:2] == expected
        assert core.slot() == (1 if a else 0)
        core.run(1 << 8)
        assert core.slot() == (2 if b else 0)
        core.close()
    path = command(folder, firmware, first, second)
    for file in [first, second, firmware/'internal.bin', firmware/'external.bin']:
        data = file.read_bytes()
        file.write_bytes(data[:-1])
        assert not core.start(path,saves)
        file.write_bytes(data[:-1] + bytes([data[-1]^1]))
        assert core.start(path,saves) and not core.load(state)
        core.close()
        file.write_bytes(data)
    for size in (262144,524288,1048576,2097152):
        first.write_bytes(cartridge(size,0x55))
        assert core.start(path,saves) and core.run()[:2] == [85,228]
        core.close()
    battery.write_bytes(b'truncated')
    assert not core.start(path,saves) and battery.read_bytes() == b'truncated'
    print('PASS Game.com firmware, all six sizes, two slots, 12 keys, pen, audio, SRAM and checkpoints')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    args = parser.parse_args()
    if not __debug__:
        raise RuntimeError('Enable assertions')
    with TemporaryDirectory() as temp:
        verify(Host(args.lib), Path(temp))
