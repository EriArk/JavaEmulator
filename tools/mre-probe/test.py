#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Synthetic VXP tests and optional digest-checked programs in fresh processes."""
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
import wave
from zlib import crc32

from fixture import program

ROOT = Path(__file__).resolve().parents[2]
LIB = ROOT / 'build/mre-portable/libabyssmre_portable.so'
SAMPLES = 1470
PROGRAMS = {
    'flappybird.vxp': '0b08a19277c18084c8ad9450872a9c374384906ff84fce39d6c331c600fbe6b6',
    'Calculator.vxp': 'a768d24c21f06964d75879d3744e298a6855bebd98583c40b6979435c16d2f30',
    'GradTest.vxp': 'd38f9ca7a99988887316809a6bd6a94635c4f76564bddea607c90d31604c46a7',
    'LittleDues.vxp': 'a254a9975e97b552285deb80f5e367484ab7d1759750cc129694da1ba4e9c183',
    'ABookPlayer-v1-3.vxp': '1155513bef42ad95a526031bcddbfe2540b196d2da1900f8a4a7853ce3c77c80',
    'peanut.vxp': 'd42a5611422d10bf2a454f0c43bb7da86b3ea48caa9c4ea3b22c6d97d9461e6f',
    # Local build from the game sources, see the 2026-12-30 MRE check.
    'mtmine64-local.vxp': '5e0c346a8d67cbd6856b6d9395b2d5bd8fe94eca28967333d40b069b0fa82de8',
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


def track_block(track, tick):
    # Distinct tracks, channels and offsets, exactly 1/30 second per block.
    level = (track + 1) * 5000 + tick * 73
    return struct.pack('<hhhh', level, -level, -level, level) * (SAMPLES // 2)


def audiobook(path, directory, captures):
    drive = directory / 'fs/c'
    slot = directory / 'slot'
    if not slot.exists():
        drive.mkdir(parents=True)
        for track, name in enumerate(['A.wav', 'B.WAV']):
            with wave.open(str(drive / name), 'wb') as out:
                out.setparams((2, 2, 44100, 0, 'NONE', ''))
                out.writeframes(b''.join(track_block(track, i) for i in range(30)))
    require(lib.mre_open(bytes(path), bytes(directory)), 'ABookPlayer launch')
    if slot.exists():
        require(load(slot.read_bytes()), 'ABookPlayer restore')
    else:
        frame()
        capture(captures, 0)
        key(-2)
        key(-5)
        for tick in range(24):
            frame()
            require(bytes(pcm) == track_block(1, tick), 'Second track not playing')
        capture(captures, 1)
        key(-5)
        for _ in range(2):
            frame()
            require(not any(pcm), 'Pause did not silence the player')
        capture(captures, 2)
        tap(60, 54)
        frame()
        require(bytes(pcm) == track_block(1, 24), 'Pen resume lost position')
        slot.write_bytes(save())
    audio = video = 0
    for i in range(11):
        frame()
        # End of file should advance from B back to A via the guest callback.
        expected = track_block(1, 25 + i) if i < 5 else track_block(0, i - 5)
        require(bytes(pcm) == expected, f'Wrong samples at replay tick {i}')
        audio = crc32(pcm, audio)
        # The header contains the live local clock.
        video = crc32(bytes(pixels)[22 * 240 * 2:], video)
    capture(captures, 3)
    lib.mre_close()
    require(not lib.mre_error(), 'ABookPlayer shutdown')
    print(f'11 blocks B to A, PCM {audio:08x}, video below clock {video:08x}')


def check_audio(expected, action):
    frame()
    actual = bytes(pcm)
    require(len(actual) == len(expected), f'{action} block size')
    if actual != expected:
        offset = next(i for i in range(0, len(actual), 4) if actual[i:i+4] != expected[i:i+4])
        require(False, f'{action} mismatch at stereo frame {offset // 4}, '
                       f'{len(actual[offset:]) // 4} remaining, silent={not any(actual[offset:])}')
    return actual


def audiobook_folder(path, directory, captures):
    """Resume the folder picker before opening a UCS-2 directory and track."""
    require(sha256(path.read_bytes()).hexdigest() == PROGRAMS['ABookPlayer-v1-3.vxp'],
            'Wrong ABookPlayer')
    slot = directory / 'slot.mrestate'
    cold = slot.exists()
    if not cold:
        for track, name in enumerate(['Books/Chapter.wav', 'Книги/Глава 一.wav']):
            target = directory / 'fs/c' / name
            target.parent.mkdir(parents=True)
            with wave.open(str(target), 'wb') as out:
                out.setparams((2, 2, 44100, 0, 'NONE', ''))
                out.writeframes(b''.join(track_block(track, i) for i in range(30)))
    require(lib.mre_open(bytes(path), bytes(directory)), 'ABookPlayer launch')
    try:
        if cold:
            data = slot.read_bytes()
            require(load(data) and save() == data, 'Folder picker restore')
        else:
            frame()
            # Menu > Modes > Play from Folder. Pass Up, This Folder and Books.
            for code in [-6, -2, -2, -2, -5, -2, -2, -5, -2, -2, -2]:
                key(code)
            data = save()
            require(struct.unpack_from('<I', data, 4)[0] == 1, 'Expected v1 slot')
            slot.write_bytes(data)
        video = []
        for i, actions in enumerate([(), (-5,), (-2, -5)]):
            for code in actions:
                key(code)
            frame()
            capture(captures, i)
            video.append(crc32(bytes(pixels)[22 * 240 * 2:]))  # Exclude the clock.
        tap(60, 32)
        frame()
        capture(captures, 3)
        require(bytes(pcm) != track_block(0, 0), 'Opened Books instead of Книги')
        require(bytes(pcm) == track_block(1, 0), 'Missing track from Книги')
        # The two folder views and the resulting track list, checked with the pinned font.
        require(video == [0x604fad02, 0x11d7a492, 0x72aac953], f'Incorrect folder labels {video}')
        audio = bytes(pcm) + check_audio(track_block(1, 1), 'Next block from Книги')
        print('Folder, contents, list', *(f'{v:08x}' for v in video),
              f'PCM {crc32(audio):08x}, slot {len(data)} bytes')
    finally:
        lib.mre_close()
    require(not lib.mre_error(), 'ABookPlayer shutdown')


def audiobook_long(path, directory):
    """Jump past a minute of 8 kHz speech-rate PCM, then resume near EOF."""
    require(sha256(path.read_bytes()).hexdigest() == PROGRAMS['ABookPlayer-v1-3.vxp'],
            'Wrong ABookPlayer')
    drive = directory / 'fs/c'
    slot = directory / 'slot.mrestate'
    rate = 8000
    block = 4 * SAMPLES

    def ramp(start, frames):
        return b''.join(struct.pack('<hh', start + i, -start - i) for i in range(frames))

    def expand(data):
        # Count output frames cumulatively at each source sample boundary.
        result = bytearray()
        for i in range(0, len(data), 4):
            end = (i // 4 + 1) * 44100 // rate
            result.extend(data[i:i+4] * (end - len(result) // 4))
        return bytes(result)

    first, tail = ramp(1000, rate), ramp(12000, 637)
    next_track = ramp(20000, 2 * SAMPLES)
    cold = slot.exists()
    if not cold:
        drive.mkdir(parents=True)
        for name, hz, data in [('A.wav', rate, first * 65 + tail), ('B.wav', 44100, next_track)]:
            with wave.open(str(drive / name), 'wb') as out:
                out.setparams((2, 2, hz, 0, 'NONE', ''))
                out.writeframes(data)
    require(lib.mre_open(bytes(path), bytes(directory)), 'ABookPlayer launch')
    stream = expand(tail) + next_track
    if cold:
        data = slot.read_bytes()
        require(struct.unpack_from('<I', data, 4)[0] == 3, 'Expected long WAV slot')
        before = save()
        header = struct.pack('<IIHH', rate, 65 * rate + len(tail) // 4, 2, 16)
        offset = data.index(header)
        for at, value in [(4, 1), (offset, 0), (offset + 4, 0xffffffff), (offset + 4, rate)]:
            invalid = bytearray(data)
            struct.pack_into('<I', invalid, at, value)
            struct.pack_into('<I', invalid, 16, crc32(memoryview(invalid)[24:]))
            require(not load(bytes(invalid)), 'Invalid long WAV slot loaded')
        require(save() == before, 'Rejected slot changed the machine')
        require(load(data) and save() == data, 'Long WAV restore')
    else:
        frame()
        key(-5)
        check_audio(expand(first[:4 * 300])[:block], 'Long WAV start')
        tap(60, 266)  # The player clamps 00:01:09 to its reported 65 whole seconds.
        for digit in b'000109':
            key(digit)
        key(-5)
        check_audio(stream[:block], 'Jump to 65 s')
        slot.write_bytes(save())
    tap(120, 285)
    check_audio(bytes(block), 'Pause after jump')
    tap(120, 285)
    replay = check_audio(stream[block:2 * block], 'Resume after jump')
    replay += check_audio(stream[2 * block:3 * block], 'Long WAV to short WAV')
    require(struct.unpack_from('<I', save(), 4)[0] == 1, 'Expected short WAV slot')
    lib.mre_close()
    require(not lib.mre_error(), 'ABookPlayer shutdown')
    print(f'{"Cold restore" if cold else "Jump to 65 s"}, resume and next PCM {crc32(replay):08x}')


def audiobook_loop(path, directory):
    """Exercise guest EOF decisions inside a 1,470-frame output block."""
    require(sha256(path.read_bytes()).hexdigest() == PROGRAMS['ABookPlayer-v1-3.vxp'],
            'Wrong ABookPlayer')
    drive = directory / 'fs/c'
    slot = directory / 'slot.mrestate'
    block = 4 * SAMPLES
    silence = bytes(block)

    def track(level, frames):
        return b''.join(struct.pack('<hh', level + i, -level - i) for i in range(frames))

    a, b = track(1000, SAMPLES + 311), track(5000, SAMPLES + 507)
    stream = a + b + b
    cold = slot.exists()
    if not cold:
        drive.mkdir(parents=True)
        for name, data in [('A.wav', a), ('B.wav', b)]:
            with wave.open(str(drive / name), 'wb') as out:
                out.setparams((2, 2, 44100, 0, 'NONE', ''))
                out.writeframes(data)
    require(lib.mre_open(bytes(path), bytes(directory)), 'ABookPlayer launch')
    if cold:
        require(load(slot.read_bytes()), 'Paused loop restore')
    else:
        frame()
        key(-5)
        check_audio(stream[:block], 'Start A')
        check_audio(stream[block:2 * block], 'List A to B')
        tap(210, 266)  # List -> One
        tap(120, 285)  # Pause the active track in the player dock.
        check_audio(silence, 'Pause B')
        slot.write_bytes(save())
    check_audio(silence, 'Stay paused')
    tap(120, 285)
    replay = check_audio(stream[2 * block:3 * block], 'Resume and repeat B')
    tap(210, 266)  # One -> None
    replay += check_audio(stream[3 * block:].ljust(block, b'\0'), 'Stop after B')
    check_audio(silence, 'Stay stopped')
    lib.mre_close()
    require(not lib.mre_error(), 'ABookPlayer shutdown')
    print(f'{"Cold restore" if cold else "List A to B"}, repeat and stop PCM {crc32(replay):08x}')


def peanut_input(battery=False):
    # Original A-button diagnostic. No boot image, logo, game or external data.
    data = bytearray(32768)
    data[0x100:0x104] = bytes.fromhex('00 c3 50 01')  # jump to $0150
    data[0x134:0x139] = b'INPUT'
    code = bytes.fromhex('f3')  # disable interrupts
    if battery:
        data[0x147:0x14a] = bytes([3, 0, 2])  # MBC1, 32 KiB program, 8 KiB RAM
        code += bytes.fromhex('3e 0a ea 00 00')  # enable cartridge RAM
    data[0x14d] = (-sum(data[0x134:0x14d]) - 25) & 255
    # Poll A and set the background palette. Also store it at $a000 if backed.
    code += bytes.fromhex('3e 10 e0 00 f0 00 e6 01 3c e0 47')
    code += bytes.fromhex('ea 00 a0 18 f0' if battery else '18 f3')
    data[0x150:0x150 + len(code)] = code
    return data


def peanut_checkpoint(path, directory, captures):
    require(sha256(path.read_bytes()).hexdigest() == PROGRAMS['peanut.vxp'], 'Wrong Peanut')
    drive = directory / 'fs/e/peanutvxp'
    slot = directory / 'slot.mrestate'
    log = drive / 'log.txt'
    battery = drive / 'input.sav'
    cold = slot.exists()
    if not cold:
        drive.mkdir(parents=True)
        (drive / 'input.gb').write_bytes(peanut_input(battery=True))
    require(lib.mre_open(bytes(path), bytes(directory)), 'Peanut launch')
    if cold:
        before = log.read_bytes()
        require(battery.read_bytes() == bytes([1]) + bytes(8191), 'Previous A down save')
        state = slot.read_bytes()
        require(struct.unpack_from('<I', state, 4)[0] == 2, 'Expected an output stream slot')
        require(state[-256:].rstrip(b'\0') == b'e:/peanutvxp/log.txt', 'Wrong output path')
        # Mismatched handle or drive with an otherwise valid payload checksum.
        for index in (-260, -256):
            wrong = bytearray(state)
            wrong[index] ^= 1
            struct.pack_into('<I', wrong, 16, crc32(memoryview(wrong)[24:]))
            require(not load(bytes(wrong)), 'Accepted different live output')
        require(load(state), 'Peanut machine restore')
        require(log.read_bytes() == before, 'Restore rewrote log')
        require(battery.read_bytes() == bytes([1]) + bytes(8191), 'Restore rewrote cartridge RAM')
    else:
        frame()
        key(-5)
        frame()
        key(-5)
        frame()
        lib.mre_key(2, -7)
    held = frame()
    require(held == 0xc08bb7c3, f'Expected held A, got {held:08x}')
    capture(captures, int(cold))
    if cold:
        lib.mre_key(1, -7)
        released = frame()
        require(released == 0x4292f055, f'Expected A up, got {released:08x}')
        capture(captures, 2)
    else:
        before = log.read_bytes()
        slot.write_bytes(save())
        require(log.read_bytes() == before and not battery.exists(), 'Checkpoint wrote to drive')
    lib.mre_close()
    require(not lib.mre_error(), 'Peanut shutdown')
    require(log.read_bytes() == before + b'Wrote save file\n', 'Log did not append at live EOF')
    marker = 2 if cold else 1
    require(battery.read_bytes() == bytes([marker]) + bytes(8191), 'Wrong cartridge RAM')
    require(not list(drive.glob('*.ss*')), 'Unexpected Peanut save slot')
    print(f'Peanut machine slot {slot.stat().st_size} bytes, A down {held:08x}, '
          f'RAM {marker}, log {len(before)} -> {log.stat().st_size}')


def peanut(path, directory, captures):
    drive = directory / 'fs/e/peanutvxp'
    slot = drive / 'input.ss0'
    cold = slot.is_file()
    if not cold:
        drive.mkdir(parents=True)
        (drive / 'input.gb').write_bytes(peanut_input())
        (drive / 'ignore.txt').write_bytes(b'not a program')
    require(lib.mre_open(bytes(path), bytes(directory)), 'Peanut launch')
    frame()
    key(-5)
    require(frame() == 0xa12d1b5a, 'Peanut file picker')
    capture(captures, 0)
    key(-5)
    idle = frame()
    require(idle == 0x4292f055, 'Missing centred 160x144 surface')
    capture(captures, 1)
    if not cold:
        lib.mre_key(2, -7)
        require(frame() == 0xc08bb7c3, 'Peanut A down')
    key(48)
    frame()
    for _ in range(3 if cold else 4):
        key(-2)
    key(-5)  # Load state or Save state
    frame()
    capture(captures, 3 if cold else 2)
    key(-5)  # first slot
    if cold:
        require(frame() == 0xc08bb7c3, 'Peanut did not reload the held button')
        capture(captures, 4)
        lib.mre_key(1, -7)
        require(frame() == idle, 'Peanut A release')
        tap(10, 10)  # enables the on-screen keypad and rebuilds the canvas
        frame()
        lib.mre_pen(1, 210, 180)
        frame()
        require(pixels[80 * 240 + 120] == 0xd50a, 'Touch A down')
        capture(captures, 5)
        lib.mre_pen(2, 210, 180)
        frame()
        require(pixels[80 * 240 + 120] == 0xa2e9, 'Touch A release')
    lib.mre_close()
    require(not lib.mre_error() and slot.stat().st_size == 0x4208, 'Peanut guest save')
    print('160x144 input, slot 1, 16904 bytes')


def mine(path, directory, captures):
    drive = directory / 'fs/e/mtmine64'
    player = drive / 'player.bin'
    world = drive / 'world.bin'
    cold = player.is_file()
    # A two-plane map in the game's own format. Start beside a tree.
    terrain = bytearray(256 * 256 * 4)
    terrain[2 * (126 * 256 + 128) + 1] = 3
    tree = 2 * (128 * 256 + 129) + 1
    if not cold:
        drive.mkdir(parents=True)
        terrain[tree] = 1
        world.write_bytes(terrain)
        player.write_bytes(struct.pack('<3I72x', 128, 128, 0))
    require(lib.mre_open(bytes(path), bytes(directory)), 'mtmine64 launch')
    video = frame()
    capture(captures, 7 if cold else 0)
    if not cold:
        for i, (code, expected) in enumerate([
            (-4, 0x38a84b8f), (54, 0x67bc9413), (-5, 0xc4da19ce),
            (-5, 0x67bc9413), (-4, 0xfd3bd67b), (54, 0xe4481e9b),
        ], 1):
            key(code)
            video = frame()
            require(video == expected, f'mtmine64 action {i}')
            capture(captures, i)
        terrain[tree] = 0
        terrain[tree + 2] = 6
    else:
        require(video == 0xe4481e9b, 'mtmine64 world after restart')
        key(-5)
        require(frame() == 0x271c918e, 'Three planks in inventory')
        capture(captures, 8)
        key(-5)
        key(54)  # reclaim the placed plank
        key(-4)
        frame()
        capture(captures, 9)
    lib.mre_close()
    require(not lib.mre_error(), 'mtmine64 shutdown')
    require(world.read_bytes() == terrain, 'Unexpected map edits')
    # This GNU Arm build stores Direction in one byte, followed by 32 inventory pairs.
    expected = struct.pack('<3I3B69x', 130 if cold else 129, 128, 0, 2, 6, 4 if cold else 3)
    require(player.read_bytes() == expected, 'Unexpected player or inventory')
    print(f'mtmine64 saved position, inventory and world, frame {video:08x}')


def play(path, directory, captures):
    require(sha256(path.read_bytes()).hexdigest() == PROGRAMS[path.name], 'Wrong external VXP')
    if path.name == 'ABookPlayer-v1-3.vxp':
        return audiobook(path, directory, captures)
    if path.name == 'peanut.vxp':
        return peanut(path, directory, captures)
    if path.name == 'mtmine64-local.vxp':
        return mine(path, directory, captures)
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
    require(sha256(path.read_bytes()).hexdigest() == PROGRAMS[path.name], 'Wrong LittleDues')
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
    parser.add_argument('--abook-loop', type=Path, nargs=2, metavar=('VXP', 'DIRECTORY'))
    parser.add_argument('--abook-folder', type=Path, nargs=2, metavar=('VXP', 'DIRECTORY'))
    parser.add_argument('--abook-long', type=Path, nargs=2, metavar=('VXP', 'DIRECTORY'))
    parser.add_argument('--peanut-checkpoint', type=Path, nargs=2, metavar=('VXP', 'DIRECTORY'))
    args = parser.parse_args()
    if args.abook_loop:
        audiobook_loop(*args.abook_loop)
    elif args.abook_folder:
        audiobook_folder(*args.abook_folder, args.captures)
    elif args.abook_long:
        audiobook_long(*args.abook_long)
    elif args.peanut_checkpoint:
        peanut_checkpoint(*args.peanut_checkpoint, args.captures)
    elif args.run:
        play(*args.run, args.captures)
    else:
        result = unittest.main(argv=[sys.argv[0]], exit=False, verbosity=2).result
        if not result.wasSuccessful():
            sys.exit(1)
        for file in args.external or []:
            external(file, args.captures)
