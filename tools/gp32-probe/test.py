#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the standalone GP32 core without an SDK, retail firmware or cartridges."""
import argparse
import ctypes as ct
from hashlib import sha256
import os
from pathlib import Path
import struct
import subprocess
import sys
from tempfile import TemporaryDirectory
from time import process_time_ns
import unittest
from zlib import crc32

ROOT = Path(__file__).resolve().parents[2]
LIB = ROOT / 'build/gp32-portable/libabyssgp32_portable.so'
GP_RAM = 0x0c000000
PAGE = 528
WIDTH, HEIGHT = 320, 240
GPIO_KEYS = (6, 5, 7, 4, 10, 0, 8, 11)
BUTTON_MASK = sum(1 << key for key in GPIO_KEYS) | 8 | 4  # GPIO, Start and Select


class Arm:
    """Small ARM-mode bus program. All code and literals are generated here."""
    def __init__(self):
        self.words = [0xea000006, GP_RAM, 0, 0, 0, 0, 0, 0]
        self.pending = []
        self.load(8, 0x15600000)  # GPIO
        self.load(9, GP_RAM + 0x4000)
        self.load(10, 0x14a00000)  # LCD
        for offset, value in [(0, 0x379), (16, 1), (20, (GP_RAM + 0x4000) >> 1), (28, 240)]:
            self.store(offset, value, 10)

    def load(self, register, value):
        if 0 <= value < 256:
            self.words.append(0xe3a00000 | register << 12 | value)
        else:
            self.pending.append((len(self.words), value))
            self.words.append(0xe59f0000 | register << 12)

    def store(self, offset, value, base=8):
        self.load(0, value)
        self.words.append(0xe5800000 | base << 16 | offset)

    def wait_start(self, pressed):
        self.words.extend([
            0xe5980030,  # ldr r0, [r8, #48]
            0xe3100040,  # tst r0, #64 (Start is active low)
            0x1afffffc if pressed else 0x0afffffc,  # bne or beq back to the load
        ])

    def sample(self, offset, pixel, high=False):
        self.words.append(0xe5980000 | offset)
        if high:
            self.words.append(0xe1a00420)  # mov r0,r0,lsr #8
        self.words.extend([0xe20000ff, 0xe1a00080, 0xe5890000 | pixel * 4])

    def send(self, mode, byte):
        self.store(8, 1)
        self.store(12, byte)
        for bit in [8, 0, 8]:
            self.store(48, mode | bit)

    def command(self, byte, *args):
        self.send(32, byte)
        for value in args:
            self.send(16, value)

    def received(self, pixel):
        self.store(8, 0)
        self.store(48, 8)
        self.store(36, 0x40)
        self.sample(12, pixel)
        self.store(36, 0x140)

    def finish(self):
        loop = len(self.words)
        self.sample(12, 12, True)
        self.sample(48, 13)
        self.words.append(0xea000000 | ((loop - len(self.words) - 2) & 0xffffff))
        for index, value in self.pending:
            offset = (len(self.words) - index - 2) * 4
            assert 0 <= offset < 4096
            self.words[index] |= offset
            self.words.append(value)
        self.words[2:5] = [GP_RAM + len(self.words) * 4] * 3
        return struct.pack('<%dI' % len(self.words), *self.words)


def sound_test(first, second):
    """Play one DMA loop, stop while Start is held, then play a different loop."""
    arm = Arm()
    args, source = GP_RAM + 0x2000, GP_RAM + 0x2100
    arm.load(11, args)
    arm.load(12, source)
    arm.store(8, source, 11)
    arm.store(12, source + 8, 11)
    arm.store(16, 8, 11)
    arm.store(20, 8000, 11)
    arm.store(8, 0xe25ef004, 12)  # IRQ return stub. IRQs stay masked.

    def sound(command):
        arm.store(0, command, 11)
        arm.words.extend([0xe1a0000b, 0xef000014])  # mov r0, r11 then SWI 0x14

    def play(pairs):
        for i, (left, right) in enumerate(pairs):
            arm.store(4 * i, (left & 65535) | (right & 65535) << 16, 12)
        sound(0x8010)  # Set rate and callback.
        sound(0x180)   # Two repeating stereo pairs.
        sound(0x4010)  # Start DMA and IIS.

    play(first)
    arm.wait_start(True)
    sound(0x1000)
    arm.wait_start(False)
    play(second)
    return arm.finish()


def nand_test():
    arm = Arm()
    arm.store(36, 0x140)
    arm.command(0x90, 0)
    arm.received(0)
    arm.received(1)
    arm.command(0, 3, 35, 0)
    arm.received(2)
    arm.command(0x80, 3, 35, 0)
    arm.send(0, 0x5a)
    arm.command(0x10)
    arm.command(0x70)
    arm.received(3)
    arm.command(0, 3, 35, 0)
    arm.received(4)
    arm.command(0x50, 0, 35, 0)
    arm.received(5)
    arm.command(0x60, 16, 0)
    arm.command(0xd0)
    arm.command(0, 0, 17, 0)
    arm.received(6)
    arm.command(0x80, 1, 255, 255)
    arm.send(0, 1)
    arm.command(0x10)
    arm.command(0x70)
    arm.received(7)
    return arm.finish()


def homebrew_card_test():
    """Read the ID through the direct-boot table and program one byte for GPIO."""
    arm = Arm()
    arm.words.extend([0xef000011, 0xe3500000])  # Card present?
    skip = len(arm.words)
    arm.words.append(0)  # Skip the table when there is no card.
    arm.load(11, GP_RAM + 0x2000)
    arm.load(0, 3)
    arm.words.extend([0xe1a0100b, 0xef00000b])  # mov r1, r11 then SWI 0xb

    def call(index, value=0):
        arm.load(0, value)
        # ldr ip,[r11,#offset] then mov lr,pc and bx ip
        arm.words.extend([0xe59bc000 | 4 * index, 0xe1a0e00f, 0xe12fff1c])

    def send(command, *address):
        call(7)
        call(4)
        call(0, command)
        call(8)
        if address:
            call(5)
            for byte in address:
                call(0, byte)
            call(6)

    call(12)
    call(11)
    call(9)
    send(0x90, 0)
    call(3)
    for pixel in range(2):
        call(1)
        arm.words.extend([0xe1a00080, 0xe5890000 | 4 * pixel])
    send(0x80, 3, 35, 0)
    call(0, 0x5a)
    send(0x10)
    call(2)
    call(10)
    arm.store(36, 0x140)
    arm.command(0, 3, 35, 0)
    arm.received(2)
    arm.words[skip] = 0x0a000000 | (len(arm.words) - skip - 2)  # beq
    return arm.finish()


def bind():
    lib = ct.CDLL(os.environ.get('GP32_LIB', str(LIB)))
    for name, result, args in [
        ('gp_open', ct.c_bool, [ct.c_char_p, ct.c_char_p]),
        ('gp_close', None, []),
        ('card_flush', ct.c_bool, []),
        ('gp_frame', None, [ct.c_uint, ct.c_void_p, ct.c_void_p]),
        ('retro_serialize_size', ct.c_size_t, []),
        ('retro_serialize', ct.c_bool, [ct.c_void_p, ct.c_size_t]),
        ('retro_unserialize', ct.c_bool, [ct.c_void_p, ct.c_size_t]),
    ]:
        func = getattr(lib, name)
        func.restype = result
        func.argtypes = args
    return lib


lib = bind()
pixels = (ct.c_uint32 * (WIDTH * HEIGHT))()
stereo = (ct.c_int16 * 1470)()


def sample(i):
    value = pixels[(HEIGHT - 1 - i * 2) * WIDTH]
    return ((value >> 6) & 224) | ((value >> 3) & 31)


def checkpoint():
    size = lib.retro_serialize_size()
    state = ct.create_string_buffer(size)
    if not size or not lib.retro_serialize(state, size):
        raise AssertionError('save failed')
    return state.raw


def restore(data):
    return lib.retro_unserialize(data, len(data))


class TestMachine(unittest.TestCase):
    def setUp(self):
        self.directory = TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.addCleanup(lib.gp_close)
        root = Path(self.directory.name)
        self.saves = root / 'data/game'
        self.saves.mkdir(parents=True)
        (root / 'system').mkdir()
        self.fw = root / 'system/gp32166m.bin'
        self.gxb = root / 'input.gxb'
        self.gxb.write_bytes(Arm().finish())
        self.image = root / 'original.smc'
        self.older = self.saves / 'card.smc'
        self.newer = self.saves / 'card.portable.smc'

    def start(self, path):
        return lib.gp_open(bytes(path), bytes(self.saves))

    def test_direct_inputs(self):
        for ext in ['.gxb', '.fxe']:
            game = self.gxb.with_suffix(ext)
            game.write_bytes(Arm().finish())
            self.assertTrue(self.start(game))
            for index, key in enumerate(GPIO_KEYS):
                lib.gp_frame(1 << key, pixels, stereo)
                self.assertEqual(255 ^ (1 << index), sample(12))
            for key, mask in [(0, 192), (8, 128), (4, 64), (12, 0)]:
                lib.gp_frame(key, pixels, stereo)
                self.assertEqual(mask | 12, sample(13))
            lib.gp_close()

    def test_sound_stop_restart(self):
        first = [(123, -456), (-789, 1024)]
        second = [(2345, -3456), (-4567, 5678)]
        self.gxb.write_bytes(sound_test(first, second))
        self.assertTrue(self.start(self.gxb))

        def check_block(start, pairs):
            # At the default 10 MHz PCLK the 8 kHz request selects divisor 5.
            # The sample clock pauses during stop. Each new stream starts silent.
            period = 44100 * 256 * 5
            prior = start * 10000000 // period
            lib.gp_frame(0, pixels, stereo)
            for i in range(735):
                count = (start + i + 1) * 10000000 // period - prior
                expected = pairs[(count - 1) % 2] if count else (0, 0)
                self.assertEqual(expected, tuple(stereo[2 * i:2 * i + 2]), i)

        check_block(0, first)
        lib.gp_frame(8, pixels, stereo)
        with self.subTest(phase='stop'):
            self.assertEqual(0, sum(value != 0 for value in stereo))
        saved = checkpoint()
        lib.gp_close()
        self.assertTrue(self.start(self.gxb))
        self.assertTrue(restore(saved))
        lib.gp_frame(8, pixels, stereo)
        with self.subTest(phase='restore'):
            self.assertEqual(0, sum(value != 0 for value in stereo))
        with self.subTest(phase='restart'):
            check_block(735, second)

    def test_iis_disabled_with_fifo_data(self):
        arm = Arm()
        arm.load(11, 0x15508000)
        arm.store(16, 0x0123fedc, 11)  # Preload the FIFO before enabling IIS.
        arm.wait_start(True)
        arm.store(0, 1, 11)
        arm.wait_start(False)
        arm.store(0, 0, 11)
        self.gxb.write_bytes(arm.finish())
        self.assertTrue(self.start(self.gxb))
        for phase, key, pair in [('preload', 0, (0, 0)), ('enabled', 8, (291, -292)),
                                 ('disabled', 0, (0, 0))]:
            with self.subTest(phase=phase):
                lib.gp_frame(key, pixels, stereo)
                self.assertEqual({pair}, set(zip(stereo[::2], stereo[1::2])))

    def test_default_palette(self):
        arm = Arm()
        arm.load(0, 8)
        arm.load(1, 0)
        arm.load(2, 0)
        arm.words.append(0xef000008)  # GpGraphicModeSet(8, NULL)
        arm.load(11, 0x14a00400)
        arm.words.extend([
            0xe59b0380,  # ldr r0, [r11, #0xe0 * 4]
            0xe58b03f8,  # str r0, [r11, #0xfe * 4]
        ])
        arm.store(0xe0 * 4, 0, 11)  # A guest can still make a colour black.
        arm.load(0, GP_RAM + 0x3000)
        arm.load(2, 1)
        arm.words.append(0xef000008)  # GpLcdSurfaceGet must preserve those edits.
        arm.store(0, 0xff031cfe, 9)
        arm.store(4, 0x00002ae0, 9)
        self.gxb.write_bytes(arm.finish())
        self.assertTrue(self.start(self.gxb))
        for _ in range(2):
            lib.gp_frame(0, pixels, stereo)
            self.assertEqual([0xf80000, 0x00f800, 0x0000f8, 0xf8f8f8, 0, 0x3050a8, 0],
                             [pixels[(HEIGHT - 1 - y) * WIDTH] for y in range(7)])

    def test_lcd_mode_change_replaces_old_window(self):
        # One 16-bit column occupies two 8-bit columns at the same address.
        base = GP_RAM + 0x7b4000  # First direct-boot surface at either depth.
        limit = ((base + 2 * HEIGHT) >> 1) & 0x1fffff
        for old_window in (True, False):
            with self.subTest(old_window=old_window):
                arm = Arm()
                arm.store(20, base >> 1, 10)
                if old_window:
                    arm.store(24, limit, 10)
                arm.load(0, 8)
                arm.load(1, 0)
                arm.load(2, 0)
                arm.words.append(0xef000008)  # Switch from 16-bit to indexed mode.
                if not old_window:
                    arm.store(24, limit, 10)
                surface = GP_RAM + 0x3000
                arm.load(0, surface)
                arm.load(2, 1)
                arm.words.append(0xef000008)  # Query and flip surface zero.
                arm.load(0, surface)
                arm.words.append(0xe590b000)  # ldr r11, [r0]
                arm.words.append(0xef000f00)
                arm.store(0, 0xe0, 11)
                arm.store(2 * HEIGHT, 0x1c, 11)
                self.gxb.write_bytes(arm.finish())
                self.assertTrue(self.start(self.gxb))
                lib.gp_frame(0, pixels, stereo)
                lib.gp_close()
                self.assertEqual(0xf80000, pixels[-WIDTH])
                self.assertEqual(0x00f800 if old_window else 0xf80000, pixels[2 - WIDTH])

    def test_lcd_repeat_padded_lines(self):
        # One LCD line is a bottom-to-top column on the handheld. Set a
        # two-line DMA window in the upper 4 MiB bank with 16 bytes of padding.
        arm = Arm()
        base = GP_RAM + 0x410000
        stride = HEIGHT * 2 + 16
        arm.load(11, base)
        arm.store(20, base >> 1, 10)
        arm.store(24, ((base + 2 * stride) >> 1) & 0x1fffff, 10)
        arm.store(28, (8 << 11) | HEIGHT, 10)
        for x, colour in enumerate([0xf800, 0x07c0]):
            arm.store(x * stride, colour, 11)
            arm.store(x * stride + HEIGHT * 2 - 4, colour << 16, 11)
            arm.store(x * stride + HEIGHT * 2, 0x003e, 11)
        arm.store(2 * stride, 0x003e, 11)  # Would appear if DMA passed the end.
        self.gxb.write_bytes(arm.finish())
        self.assertTrue(self.start(self.gxb))
        lib.gp_frame(0, pixels, stereo)
        state = checkpoint()
        lib.gp_close()
        self.assertTrue(self.start(self.gxb))
        self.assertTrue(restore(state))
        lib.gp_frame(0, pixels, stereo)
        for x in range(WIDTH):
            colour = 0x00f800 if x & 1 else 0xf80000
            self.assertEqual(colour, pixels[x - WIDTH], x)
            self.assertEqual(colour, pixels[x], x)

    def test_lcd_repeat_within_line(self):
        arm = Arm()
        arm.load(0, 8)
        arm.load(1, 0)
        arm.load(2, 0)
        arm.words.append(0xef000008)
        base = GP_RAM + 0x10000
        arm.load(11, base)
        arm.store(20, base >> 1, 10)
        arm.store(24, ((base + 16) >> 1) & 0x1fffff, 10)
        arm.store(0, 0x00001ce0, 11)
        arm.store(12, 0x03000000, 11)
        arm.store(16, 0xffffffff, 11)
        self.gxb.write_bytes(arm.finish())
        self.assertTrue(self.start(self.gxb))
        lib.gp_frame(0, pixels, stereo)
        # One 16-byte DMA burst repeats 15 times in each indexed line.
        burst = [0xf80000, 0x00f800] + [0] * 13 + [0x0000f8]
        for x in (0, 1, WIDTH - 1):
            for y in range(HEIGHT):
                self.assertEqual(burst[y % len(burst)], pixels[(HEIGHT - 1 - y) * WIDTH + x], (x, y))

    def test_ram_transfer_widths(self):
        arm = Arm()
        arm.load(11, GP_RAM + 0x800000 - 4)
        arm.store(0, 0x12345678, 11)
        arm.load(1, 0xdeadbeef)
        arm.words.extend([
            0xe1cb10b2,  # strh r1, [r11, #2]
            0xe5cb1001,  # strb r1, [r11, #1]
        ])
        # The last byte and halfword must zero-extend. Adjacent bytes survive.
        for i, (load, expected) in enumerate([
                (0xe59b0000, 0xbeefef78),  # ldr r0, [r11]
                (0xe5db0003, 0xbe),        # ldrb r0, [r11, #3]
                (0xe1db00b2, 0xbeef),      # ldrh r0, [r11, #2]
        ]):
            arm.words.append(load)
            arm.load(2, expected)
            arm.words.extend([
                0xe1500002,                  # cmp r0, r2
                0x03a00002,                  # moveq r0, #2
                0x13a00000,                  # movne r0, #0
                0xe5890000 | (i * 4),        # str r0, [r9, #offset]
            ])
        self.gxb.write_bytes(arm.finish())
        self.assertTrue(self.start(self.gxb))
        lib.gp_frame(0, pixels, stereo)
        self.assertEqual([1, 1, 1], [sample(i) for i in range(3)])

    def test_state_checks_before_commit(self):
        self.assertTrue(self.start(self.gxb))
        lib.gp_frame(0, pixels, stereo)
        before = checkpoint()
        self.assertTrue(restore(before))
        lib.gp_frame(8, pixels, stereo)
        now = checkpoint()
        self.assertNotEqual(before, now)
        for offset in [0, 4, 8, 12, 16, 20, 24, 28, len(before) - 1]:
            broken = bytearray(before)
            broken[offset] ^= 1
            self.assertFalse(restore(bytes(broken)))
        self.assertFalse(restore(before[:-1]))
        self.assertFalse(restore(before + b'!'))
        invalid = bytearray(before)
        struct.pack_into('<I', invalid, 32 + 16 * 4, 0)
        struct.pack_into('<I', invalid, 28, crc32(invalid[32:]))
        self.assertFalse(restore(bytes(invalid)))
        self.assertEqual(checkpoint(), now)
        lib.gp_close()
        self.gxb.write_bytes(self.gxb.read_bytes() + b'X')
        self.assertTrue(self.start(self.gxb))
        self.assertFalse(restore(now))

    def test_homebrew_card(self):
        self.gxb.write_bytes(homebrew_card_test())
        original = b'\xff' * (8192 * PAGE)
        self.older.write_bytes(original)
        self.newer.write_bytes(b'firmware')
        card = self.saves / 'homebrew.portable.smc'
        self.assertTrue(self.start(self.gxb))
        lib.gp_frame(0, pixels, stereo)
        self.assertEqual(4, sample(13) & 4)
        no_card = checkpoint()
        lib.gp_close()
        self.assertFalse(card.exists())

        card.write_bytes(original)
        self.assertTrue(self.start(self.gxb))
        self.assertFalse(restore(no_card))
        before = checkpoint()
        lib.gp_frame(0, pixels, stereo)
        self.assertEqual(0, sample(13) & 4)
        self.assertEqual([0xec, 0xe3, 0x5a], [sample(i) for i in range(3)])
        self.assertTrue(lib.card_flush())
        saved = checkpoint()
        lib.gp_close()
        expected = bytearray(original)
        expected[35 * PAGE + 3] = 0x5a
        self.assertEqual(expected, card.read_bytes())
        self.assertTrue(self.start(self.gxb))
        self.assertFalse(restore(before))
        self.assertTrue(restore(saved))
        self.assertEqual(saved, checkpoint())
        lib.gp_close()

        card.write_bytes(b'truncated')
        self.assertFalse(self.start(self.gxb))
        self.assertEqual(b'truncated', card.read_bytes())
        card.unlink()
        card.symlink_to(self.older)
        self.assertFalse(self.start(self.gxb))
        self.assertTrue(card.is_symlink())
        card.unlink()
        self.assertTrue(self.start(self.gxb))
        self.assertFalse(restore(saved))
        self.assertTrue(restore(no_card))
        self.assertEqual(no_card, checkpoint())
        self.assertEqual(original, self.older.read_bytes())
        self.assertEqual(b'firmware', self.newer.read_bytes())

    def test_card_legacy_checkpoint(self):
        self.fw.write_bytes(Arm().finish())
        original = b'\xff' * (8192 * PAGE)
        self.image.write_bytes(original)
        legacy = b'\xec\xe3\x01'.ljust(1024, b'\0') + original
        self.older.write_bytes(legacy)
        self.assertTrue(self.start(self.image))
        self.assertTrue(lib.card_flush())  # Ordinary periodic flush before any guest write.
        self.assertFalse(self.newer.exists())
        state = checkpoint()
        lib.gp_close()
        self.assertEqual(legacy, self.older.read_bytes())

        # GP32emu continues to use its own card after the portable save.
        changed = legacy[:-1] + b'\x7f'
        self.older.write_bytes(changed)
        self.assertTrue(self.start(self.image))
        self.assertTrue(restore(state))
        self.assertEqual(legacy, self.newer.read_bytes())
        self.assertEqual(changed, self.older.read_bytes())
        self.assertEqual(original, self.image.read_bytes())
        lib.gp_close()

        # A pre-fix slot may have only the matching legacy image beside it.
        self.newer.unlink()
        self.older.write_bytes(legacy)
        tmp = self.saves / 'card.portable.smc.tmp'
        tmp.mkdir()
        self.assertTrue(self.start(self.image))
        self.assertTrue(restore(state))
        size = lib.retro_serialize_size()
        self.assertFalse(lib.retro_serialize(ct.create_string_buffer(size), size))
        self.assertFalse(self.newer.exists())
        self.assertEqual(legacy, self.older.read_bytes())
        tmp.rmdir()
        self.older.write_bytes(changed)
        tmp.symlink_to(self.older)  # A stale link must never redirect a write to GP32emu.
        self.assertEqual(state, checkpoint())
        self.assertEqual(changed, self.older.read_bytes())
        self.assertEqual(legacy, self.newer.read_bytes())
        tmp.mkdir()  # An unchanged private copy needs no further writes.
        self.assertEqual(state, checkpoint())

    def test_card_gpio_persistence(self):
        self.fw.write_bytes(nand_test())
        self.image.write_bytes(b'\xff' * (8192 * PAGE))
        old = bytearray(self.image.read_bytes())
        old[35 * PAGE + 3] = 0x3f
        old[35 * PAGE + 512] = 0x43
        old[17 * PAGE] = old[32 * PAGE] = 0
        self.older.write_bytes(old)
        self.assertTrue(self.start(self.image))
        lib.gp_frame(0, pixels, stereo)
        self.assertEqual([0xec, 0xe3, 0x3f, 0xc0, 0x1a, 0x43, 0xff, 0xc1],
                         [sample(i) for i in range(8)])
        self.assertEqual(0, sample(13) & 4)
        tmp = self.saves / 'card.portable.smc.tmp'
        tmp.mkdir()
        self.assertFalse(lib.card_flush())
        self.assertFalse(self.newer.exists())
        tmp.rmdir()
        state = checkpoint()  # retries and flushes the card
        lib.gp_close()
        self.assertEqual(old, self.older.read_bytes())
        self.assertEqual(b'\xff' * (8192 * PAGE), self.image.read_bytes())
        old[35 * PAGE + 3] = 0x1a
        old[17 * PAGE] = 255
        self.assertEqual(old, self.newer.read_bytes())
        self.assertTrue(self.start(self.image))
        lib.gp_frame(0, pixels, stereo)
        self.assertEqual(0x1a, sample(2))
        self.assertTrue(restore(state))
        lib.gp_close()
        old[40 * PAGE] ^= 1
        self.newer.write_bytes(old)
        self.assertTrue(self.start(self.image))
        self.assertFalse(restore(state))
        lib.gp_close()
        self.newer.write_bytes(b'truncated')
        self.assertFalse(self.start(self.image))
        self.assertEqual(b'truncated', self.newer.read_bytes())

    def test_card_column_selection(self):
        arm = Arm()
        arm.store(36, 0x140)
        # The upper half selector is consumed by one column address.
        arm.command(1, 3, 35, 0)
        arm.received(0)
        arm.command(0x80, 3, 35, 0)
        arm.send(0, 0x42)
        arm.command(0x10)
        arm.command(1)
        arm.command(0x80, 4, 35, 0)
        arm.send(0, 0x24)
        arm.command(0x10)
        # Spare selection persists across program and status commands.
        arm.command(0x50)
        for row in (36, 37):
            arm.command(0x80, 2, row, 0)
            arm.send(0, row)
            if row == 37:
                # Poll Start before confirming the pending spare byte.
                arm.words.extend([0xe5980030, 0xe3100040, 0x1afffffc])
            arm.command(0x10)
            arm.command(0x70)
            arm.received(row - 35)
        arm.command(0)
        arm.command(0x80, 2, 38, 0)
        arm.send(0, 38)
        arm.command(0x10)
        firmware = arm.finish()
        self.fw.write_bytes(firmware)
        expected = bytearray(1024) + b'\xff' * (8192 * PAGE)
        expected[:3] = b'\xec\xe3\x01'
        expected[1024 + 35 * PAGE + 259] = 0xa7
        self.image.write_bytes(expected)
        self.assertTrue(self.start(self.image))
        lib.gp_frame(0, pixels, stereo)
        pending = checkpoint()
        lib.gp_close()
        self.assertEqual(0xff, self.newer.read_bytes()[1024 + 37 * PAGE + 514])
        self.fw.write_bytes(firmware + b'X')
        self.assertTrue(self.start(self.image))
        self.assertFalse(restore(pending))
        lib.gp_close()
        self.fw.write_bytes(firmware)
        self.assertTrue(self.start(self.image))
        self.assertTrue(restore(pending))
        lib.gp_frame(8, pixels, stereo)
        self.assertEqual([0xa7, 0xc0, 0xc0], [sample(i) for i in range(3)])
        self.assertFalse(restore(pending))  # Also guard newer, unflushed writes.
        self.assertTrue(lib.card_flush())
        lib.gp_close()
        expected[1024 + 35 * PAGE + 3] = 0x42
        expected[1024 + 35 * PAGE + 260] = 0x24
        for row in (36, 37):
            expected[1024 + row * PAGE + 514] = row
        expected[1024 + 38 * PAGE + 2] = 38
        actual = self.newer.read_bytes()
        for row in range(35, 39):
            start = 1024 + row * PAGE
            self.assertEqual(expected[start:start + PAGE], actual[start:start + PAGE], row)
        self.assertEqual(expected, actual)

    def test_geometries(self):
        self.fw.write_bytes(Arm().finish())
        for i, model in enumerate([0xe3, 0xe6, 0x73, 0x75, 0x76, 0x79]):
            with self.image.open('wb') as f:
                f.write(bytes([0xec, model, 1]))
                f.truncate(1024 + PAGE * (8192 << i))
            self.assertTrue(self.start(self.image))
            lib.gp_close()
            with self.image.open('r+b') as f:
                f.write(bytes([0xec, 0]))
            self.assertFalse(self.start(self.image))

    def test_invalid_images(self):
        self.assertFalse(self.start(self.fw))
        self.image.write_bytes(b'\0' * (8192 * PAGE))
        self.assertFalse(self.start(self.image))
        for suffix in ['.bin', '.smc', '.fxe', '.fpk', '.gxb']:
            path = self.gxb.with_suffix(suffix)
            path.write_bytes(b'\0' * 1024)
            self.assertFalse(self.start(path))
        for i, value in [(1, GP_RAM - 4), (1, GP_RAM + 0x800000), (2, GP_RAM + 40000),
                         (3, GP_RAM - 1), (4, GP_RAM + 0x800001)]:
            data = bytearray(Arm().finish())
            struct.pack_into('<I', data, i * 4, value)
            self.gxb.write_bytes(data)
            self.assertFalse(self.start(self.gxb))


def play(path, save, captures, frames=None, buttons=None):
    if not lib.gp_open(bytes(path), bytes(save)):
        raise AssertionError('cannot open GP32 fixture')
    if frames:
        first, stop = frames
        slot = save / f'frame-{first}.slot'
        capture_at = {stop - 1}
    else:
        slot = save / 'test.slot'
        first, stop = (720 if slot.exists() else 0), 1160
        capture_at = set() if first else {39, 359, 519, 719, 959, 1159}
    if first and not restore(slot.read_bytes()):
        raise AssertionError('cannot restore GP32 fixture')
    video, sound, changes, last = 0, 0, 0, 0
    cpu_ns = 0
    for i in range(first, stop):
        if i == 720 and not first and not frames:
            slot.write_bytes(checkpoint())
        key = buttons
        if key is None:
            key = 8 if 465 < i < 490 else 16 if 715 < i < 731 else 64 if 790 <= i < 870 else 0
        if frames:
            start = process_time_ns()
        lib.gp_frame(key, pixels, stereo)
        if frames:
            cpu_ns += process_time_ns() - start
        if captures and i in capture_at:
            (captures / f'{i}.xrgb').write_bytes(bytes(pixels))
        if frames or i >= 720:
            video = crc32(pixels, video)
            sound = crc32(stereo, sound)
            for v in stereo:
                changes += v != last
                last = v
    if not frames and (changes < 1000 or sum(bool(v) for v in pixels) < 2000):
        raise AssertionError('inactive GP32 display or audio')
    state = checkpoint()
    if frames:
        # Replaying a window with another build must leave the reference intact.
        target = save / f'frame-{stop}.slot'
        if target.exists():
            if target.read_bytes() != state:
                raise AssertionError(f'different state before frame {stop}')
        else:
            with target.open('xb') as out:
                out.write(state)
        print(f'frames {first}..{stop - 1} CPU {cpu_ns / (stop - first) / 1e6:.4f} ms/frame')
        if buttons is not None:
            print(f'buttons {buttons:#x} last XRGB {crc32(pixels):08x} lit pixels {sum(bool(v) for v in pixels)}')
    print(f'{video:08x} {sound:08x} {changes} {sha256(state).hexdigest()}')
    lib.gp_close()


def run_external(path, captures):
    if captures:
        captures = captures / path.stem
        captures.mkdir(exist_ok=True, parents=True)
    with TemporaryDirectory() as save:
        cmd = [sys.executable, __file__, '--play', path, save]
        if captures:
            cmd.extend(['--captures', captures])
        first, second = [subprocess.check_output(cmd, text=True).strip() for _ in range(2)]
        if first != second:
            raise AssertionError(f'cold resume differs for {path.name}\n{first}\n{second}')
        print(path.name, 'cold resume matched', first, flush=True)


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--external', type=Path, nargs='+')
    ap.add_argument('--captures', type=Path)
    ap.add_argument('--play', type=Path, nargs=2)
    ap.add_argument('--frames', type=int, nargs=2, metavar=('FIRST', 'STOP'),
                    help='With --play, time [FIRST, STOP) and keep boundary states in the probe directory')
    ap.add_argument('--buttons', type=lambda value: int(value, 0), metavar='MASK',
                    help='Hold a core input mask for the entire --frames window (0 releases all keys)')
    args = ap.parse_args()
    if args.frames and (not args.play or not 0 <= args.frames[0] < args.frames[1] <= 1160):
        ap.error('--frames requires --play and 0 <= FIRST < STOP <= 1160')
    if args.buttons is not None and (not args.frames or args.buttons & ~BUTTON_MASK):
        ap.error('--buttons requires --frames and a valid GP32 button mask')
    if args.play:
        play(*args.play, args.captures, args.frames, args.buttons)
    else:
        unittest.main(argv=[sys.argv[0]], verbosity=2, exit=False).result.wasSuccessful() or sys.exit(1)
        for file in args.external or []:
            run_external(file, args.captures)
