#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Synthetic VXP tests and optional external releases with cold process checks."""
import argparse
import ctypes as ct
from hashlib import sha256
import os
from pathlib import Path
import struct
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from zlib import crc32

from fixture import program

ROOT = Path(__file__).resolve().parents[2]
LIB = ROOT / 'build/mre-portable/libabyssmre_portable.so'
SAMPLES = 1470
RELEASES = {
    'flappybird.vxp': '0b08a19277c18084c8ad9450872a9c374384906ff84fce39d6c331c600fbe6b6',
    'Calculator.vxp': 'a768d24c21f06964d75879d3744e298a6855bebd98583c40b6979435c16d2f30',
    'GradTest.vxp': 'd38f9ca7a99988887316809a6bd6a94635c4f76564bddea607c90d31604c46a7',
    'LittleDues.vxp': 'a254a9975e97b552285deb80f5e367484ab7d1759750cc129694da1ba4e9c183',
}


def native():
    lib = ct.CDLL(os.environ.get('MRE_LIB', str(LIB)))
    for name, result, args in [
        ('mre_open', ct.c_bool, [ct.c_char_p, ct.c_char_p]),
        ('mre_close', None, []),
        ('mre_frame', ct.c_bool, [ct.c_void_p, ct.c_void_p]),
        ('mre_key', None, [ct.c_uint, ct.c_int]),
        ('mre_pen', None, [ct.c_uint, ct.c_int, ct.c_int]),
        ('mre_error', ct.c_char_p, []),
        ('retro_serialize_size', ct.c_size_t, []),
        ('retro_serialize', ct.c_bool, [ct.c_void_p, ct.c_size_t]),
        ('retro_unserialize', ct.c_bool, [ct.c_void_p, ct.c_size_t]),
    ]:
        func = getattr(lib, name)
        func.restype = result
        func.argtypes = args
    return lib


lib = native()
pixels = (ct.c_uint16 * (240 * 320))()
pcm = (ct.c_int16 * (SAMPLES * 2))()


def require(result, message):
    if not result:
        raise AssertionError(f'{message} {lib.mre_error().decode()}')


def frame(count=1):
    for _ in range(count):
        require(lib.mre_frame(pixels, pcm), 'Guest stopped')
    return crc32(pixels)


def key(code):
    lib.mre_key(2, code)
    lib.mre_key(1, code)


def tap(x, y):
    lib.mre_pen(1, x, y)
    lib.mre_pen(2, x, y)


def save():
    size = lib.retro_serialize_size()
    data = ct.create_string_buffer(size)
    require(size and lib.retro_serialize(data, size), 'State not saved')
    return data.raw


def load(data):
    return lib.retro_unserialize(data, len(data))


class TestVxp(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.addCleanup(lib.mre_close)
        self.root = Path(tmp.name)
        self.file = self.root / 'test.vxp'

    def start(self, data):
        self.file.write_bytes(data)
        return lib.mre_open(bytes(self.file), bytes(self.root))

    def test_arm_input_and_relaunch(self):
        for compressed in [False, True]:
            data = program(compressed)
            self.assertTrue(self.start(data))
            self.assertFalse(self.start(data))
            frame()
            self.assertEqual(0xf800, pixels[0])
            key(-5)
            frame()
            self.assertEqual(0x07e0, pixels[0])
            slot = save()
            tap(12, 10)
            frame()
            self.assertEqual(0x001f, pixels[0])
            lib.mre_close()
            self.assertTrue(self.start(data))
            self.assertTrue(load(slot))
            frame()
            self.assertEqual(0x07e0, pixels[0])
            lib.mre_close()

    def test_bad_image_bounds(self):
        source = program()
        for data in [b'', source[:20], source[:-16], program(True)[:80] + source[-44:]]:
            self.assertFalse(self.start(data))
        for offset, value in [(20, 0), (24, 1), (24, 0x100002), (28, 0xffffffff), (44, 0xffff),
                              (56, 0xffffffff), (60, 0xfffffff8), (68, 0x10000),
                              (72, 0x7fffffff), (-12, 0xffffffff), (-40, 0x7fffffff)]:
            data = bytearray(source)
            struct.pack_into('<I', data, offset, value)
            self.assertFalse(self.start(data), offset)

    def test_invalid_load_segments(self):
        # Retain a working program in the second segment so a bad header
        # cannot pass this test just because the guest faults at runtime.
        source = program()
        for file_size, memory_size in [(4, 0), (3, 4)]:
            data = bytearray(source[:84] + source[52:])
            struct.pack_into('<H', data, 44, 2)
            struct.pack_into('<I', data, 56, 116)
            struct.pack_into('<II', data, 68, file_size, memory_size)
            struct.pack_into('<I', data, 88, 116)
            if memory_size:
                # Only the truncated first segment is executable.
                struct.pack_into('<I', data, 108, 6)
            struct.pack_into('<I', data, len(data) - 12, len(data) - 44)
            self.assertFalse(self.start(data))
            self.assertEqual(lib.mre_error(), b'Unsupported ARM VXP image')

    def test_bad_checkpoint_keeps_last_frame(self):
        self.assertTrue(self.start(program()))
        slot = save()
        tap(12, 10)
        frame()
        current = save()
        for data in [slot[:-3], slot + b'x', slot[:1024] + bytes([slot[1024] ^ 1]) + slot[1025:]]:
            self.assertFalse(load(data))
        invalid = bytearray(slot)
        struct.pack_into('<I', invalid, 24 + 16 * 4, 0)  # damaged CPSR with a fresh payload CRC
        struct.pack_into('<I', invalid, 16, crc32(invalid[24:]))
        self.assertFalse(load(bytes(invalid)))
        self.assertEqual(save(), current)
        lib.mre_close()
        self.assertTrue(self.start(program(True)))
        self.assertFalse(load(slot))


def capture(directory, number):
    if directory:
        directory.mkdir(parents=True, exist_ok=True)
        (directory / f'{number}.rgb').write_bytes(bytes(pixels))


def play(path, directory, captures):
    require(sha256(path.read_bytes()).hexdigest() == RELEASES[path.name], 'Wrong external VXP')
    require(lib.mre_open(bytes(path), bytes(directory)), 'Cannot launch')
    slot = directory / 'slot'
    cold = slot.is_file()
    if cold:
        require(load(slot.read_bytes()), 'Cannot restore')
    checks = []
    if path.name == 'flappybird.vxp':
        if not cold:
            for i in range(70):
                video = frame()
                require(not any(pcm), 'Unexpected audio')
                if i in [0, 19, 39, 69]:
                    capture(captures, i)
                if i == 19:
                    require(video == 0x926619e8, 'Changed gameplay frame')
            require(video == 0xd504af7c, 'Game Over missing')
            slot.write_bytes(save())
        require(frame() == 0xd504af7c, 'Game Over not restored')
        key(-5)
        for i in range(32):
            checks.append(frame())
            if i in [9, 19, 31]:
                capture(captures, i + 70)
        require(len(set(checks)) > 10, 'Restart failed')
    elif path.name == 'Calculator.vxp':
        if not cold:
            for i, action in enumerate([None, 55, (212, 134), 48, (212, 271)]):
                if isinstance(action, tuple):
                    tap(*action)
                elif action:
                    key(action)
                frame(6)
                capture(captures, i)
            require(any(pcm), 'No MP3 playback')
            slot.write_bytes(save())
        audio = changes = 0
        last = 0
        for i in range(60):
            checks.append(frame())
            audio = crc32(pcm, audio)
            for sample in pcm:
                changes += sample != last
                last = sample
        require(changes > 1000, 'No audio after restoring')
        checks.extend([audio, changes])
    elif path.name == 'GradTest.vxp':
        if not cold:
            require(frame(6) == 0xc57e6d5f, 'List view')
            capture(captures, 1)
            key(-2)
            require(frame(6) == 0x899b9387, 'Down')
            capture(captures, 2)
            slot.write_bytes(save())
        for i, action in enumerate([-4, -5, (30, 312)], 3):
            tap(*action) if isinstance(action, tuple) else key(action)
            checks.append(frame(6))
            capture(captures, i)
        require(checks == [0x982d944b, 0x899b9387, 0x6218139f], 'Grid, list and popup')
    else:
        raise AssertionError(path.name)
    result = sha256(save()).hexdigest()
    if path.name == 'flappybird.vxp':
        key(-7)
        require(not lib.mre_frame(pixels, pcm) and not lib.mre_error(), 'Right softkey exit')
    lib.mre_close()
    print(f'{crc32(struct.pack("<%dI" % len(checks), *checks)):08x} {result}',
          f'PCM {checks[-2]:08x}, changes {checks[-1]}' if path.name == 'Calculator.vxp' else '')


def calculator(path, directory, captures):
    # RGB565 results checked visually with the upstream v1.2.0 binary.
    for operation, y, expected in [('add', 235, 0x04cfd378), ('divide', 134, 0xed03574a)]:
        require(lib.mre_open(bytes(path), bytes(directory)), 'Calculator')
        for i, action in enumerate([None, 55, (212, y), 53, (212, 271)]):
            if isinstance(action, tuple):
                tap(*action)
            elif action:
                key(action)
            video = frame(6)
            capture(captures / operation if captures else None, i)
        require(video == expected, f'Unexpected {operation} result')
        print(f'Calculator {operation} {video:08x}')
        lib.mre_close()


def pet(path, directory, captures):
    save_path = directory / 'fs/c/ld_pet.sav'
    require(sha256(path.read_bytes()).hexdigest() == RELEASES[path.name], 'Wrong LittleDues')
    # A known valid initial pet, age zero and no items. Values are created by
    # the running application, then checked for continuity across reboots.
    for i in range(3):
        require(lib.mre_open(bytes(path), bytes(directory)), 'LittleDues')
        first = frame(6)
        capture(captures, i * 2)
        tap(112, 266)
        require(frame(6) != first, 'Items did not open')
        capture(captures, i * 2 + 1)
        lib.mre_close()
        data = save_path.read_bytes()
        require(len(data) == 34, 'Game save length')
        stamp = struct.unpack_from('<I', data, 12)[0]
        if i:
            require(data[:8] == previous[:8] and stamp > when, 'Pet or clock changed unexpectedly')
        previous, when = data, stamp
    print('LittleDues saved and reloaded 34 bytes twice, Items responded')


def external(path, captures):
    if captures:
        captures = captures / path.stem
    with TemporaryDirectory() as tmp:
        if path.name == 'LittleDues.vxp':
            pet(path, Path(tmp), captures)
            return
        cmd = [sys.executable, '-B', __file__, '--run', path, tmp]
        if captures:
            cmd.extend(['--captures', captures])
        first, second = [subprocess.check_output(cmd, text=True).strip() for _ in range(2)]
        require(first == second, f'Cold resume mismatch for {path.name}\n{first}\n{second}')
        print(path.name, 'cold resume matched', first, flush=True)
        if path.name == 'Calculator.vxp':
            calculator(path, Path(tmp), captures)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--external', type=Path, nargs='+')
    parser.add_argument('--captures', type=Path)
    parser.add_argument('--run', type=Path, nargs=2)
    args = parser.parse_args()
    if args.run:
        play(*args.run, args.captures)
    else:
        result = unittest.main(argv=[sys.argv[0]], exit=False, verbosity=2).result
        if not result.wasSuccessful():
            sys.exit(1)
        for file in args.external or []:
            external(file, args.captures)
