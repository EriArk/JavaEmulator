#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run with python3 -B, from the project root."""
import ctypes as c
from pathlib import Path
from struct import pack_into
from tempfile import TemporaryDirectory
import unittest

from fixture import deb, program, LAUNCH

OUT = Path('build/continuation-nokia')
BLUE, RED, GREEN, BLACK, WHITE = 0xff0000ff, 0xffff0000, 0xff00ff00, 0xff000000, 0xffffffff


def bind():
    lib = c.CDLL(str((OUT / 'libnokia_linux.so').resolve()))
    u, s, b, path = c.c_uint32, c.c_size_t, c.c_bool, c.c_char_p
    for name, result, arguments in [
            ('open', b, [u, path, path, path]), ('close', b, []),
            ('done', b, []), ('error', path, []), ('width', u, []),
            ('step', b, [c.POINTER(u), s, c.POINTER(c.c_int16), s]),
            ('screen', b, [c.POINTER(u), s]), ('presented', c.c_uint64, []),
            ('key', None, [u, b]), ('touch', None, [c.c_int, c.c_int, b]),
            ('pause', b, [b]), ('flush', b, []), ('checkpoint', b, [b])]:
        method = getattr(lib, 'nokia_' + name)
        method.argtypes, method.restype = arguments, result
        setattr(lib, name, method)
    return lib


class Phone:
    def __init__(self, model, card, saves, entry=LAUNCH):
        self.lib = bind()
        self.model, self.card, self.saves, self.entry = model, card, saves, entry
        self.width = 800 if model == 63 else 854
        self.screen = (c.c_uint32 * (self.width * 480))()
        self.pcm = (c.c_int16 * 1600)()

    def open(self):
        return self.lib.open(self.model, bytes(self.card), self.entry, bytes(self.saves))

    def step(self):
        has_frame = self.lib.step(self.screen, len(self.screen), self.pcm, len(self.pcm))
        if self.lib.done():
            raise AssertionError(self.lib.error())
        return has_frame

    def pixel(self, x, y):
        return self.screen[self.width*y+x]


class Handset(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory(dir=OUT)
        self.addCleanup(tmp.cleanup)
        self.base = Path(tmp.name)
        self.card = self.base / 'card.pkg'
        self.slot = self.base / 'slot.gphstate'
        self.overlay = self.base / 'gph.files'
        self.lib = bind()
        self.addCleanup(self.lib.close)

    def start(self, model=63, **kwargs):
        self.card.write_bytes(deb(model, **kwargs))
        self.p = Phone(model, self.card, self.base)
        self.assertTrue(self.p.open(), self.lib.error())
        self.assertEqual(self.lib.width(), self.p.width)

    def show(self, color):
        self.assertTrue(self.p.step())
        self.assertEqual(self.p.pixel(250, 220), color)
        self.assertGreater(max(self.p.pcm), 1000)
        self.assertTrue(all(a == -b for a, b in zip(self.p.pcm[::2], self.p.pcm[1::2])))

    def test_panels_pointer_key_state_and_cadence(self):
        for model, depth in [(63, 16), (64, 24), (64, 32)]:
            with self.subTest(shelf=model, depth=depth):
                self.start(model, executable=program(depth, pie=depth == 32), zipped=depth != 32)
                p = self.p
                border = (p.width - 800) // 2
                self.assertFalse(self.lib.step(p.screen, len(p.screen)-1, p.pcm, len(p.pcm)))
                self.assertFalse(self.lib.step(p.screen, len(p.screen), p.pcm, len(p.pcm)-1))
                self.assertFalse(self.lib.screen(p.screen, len(p.screen)))
                self.show(BLUE)
                if border:
                    self.assertEqual(p.pixel(border-1, 0), BLACK)
                    self.assertEqual(p.pixel(p.width-border, 479), BLACK)
                self.assertEqual(p.pixel(border, 0), WHITE)
                for _ in range(3):
                    self.assertFalse(p.step())  # SDL_WaitEvent yields, audio continues
                self.assertEqual(self.lib.presented(), 1)
                self.lib.touch(border+100, 140, True)
                self.show(GREEN)
                self.assertEqual(p.pixel(border+100, 140), WHITE)
                self.show(GREEN)  # button follows motion
                self.lib.touch(p.width+100, 520, True)
                self.show(GREEN)
                self.assertEqual(p.pixel(p.width-1-border, 479), WHITE)
                self.lib.touch(-1, -1, False)
                self.show(BLUE)
                self.lib.key(275, True)
                self.show(BLUE)
                self.lib.key(32, True)
                self.show(RED)
                self.assertEqual(self.lib.presented(), 7)
                self.assertTrue(self.lib.pause(True))
                self.assertTrue(self.lib.pause(True))  # menu and window focus may both pause
                self.assertTrue(self.overlay.is_file())
                self.lib.key(32, True)
                self.assertFalse(p.step())
                self.assertFalse(any(p.pcm))
                self.assertEqual(self.lib.presented(), 7)
                self.assertTrue(self.lib.pause(False))
                self.show(BLUE)
                self.show(BLUE)
                self.assertFalse(p.step())
                self.lib.key(32, True)
                self.lib.key(32, False)
                self.show(BLUE)
                self.show(BLUE)
                self.assertFalse(p.step())
                self.assertTrue(self.lib.close())
                self.assertTrue(p.open())
                self.show(GREEN)
                self.assertTrue(self.lib.close())
                self.overlay.unlink()

    def test_reserved_effect_gain_expiry_and_restore(self):
        self.start(64, executable=program(effects=True))
        self.assertTrue(self.p.step())
        self.assertEqual(tuple(self.p.pcm[:4]), (875, -875, -425, 425))
        self.assertTrue(self.lib.checkpoint(True))
        for _ in range(2):
            for _ in range(2):
                self.assertFalse(self.p.step())
                self.assertEqual(tuple(self.p.pcm[:4]), (875, -875, -425, 425))
            self.assertFalse(self.p.step())
            self.assertFalse(any(self.p.pcm))
            self.assertTrue(self.lib.checkpoint(False))

    def test_resume_reimport_foreign_and_broken_files(self):
        self.start()
        self.show(BLUE)
        self.lib.key(275, True)
        self.lib.key(32, True)
        self.show(RED)
        self.assertTrue(self.lib.checkpoint(True))
        slot = self.slot.read_bytes()
        self.lib.key(32, False)
        self.show(BLUE)
        expected = bytes(self.p.pcm)
        self.assertTrue(self.lib.close())
        overlay = self.overlay.read_bytes()
        self.assertIn(b'home/user/.target/hit', overlay)
        self.assertIn(b'yes', overlay)
        self.start()
        self.show(GREEN)
        self.assertTrue(self.lib.checkpoint(False))
        self.assertTrue(self.lib.screen(self.p.screen, len(self.p.screen)))
        self.assertEqual(self.p.pixel(200, 200), RED)
        self.assertEqual(self.lib.presented(), 1)
        self.show(BLUE)
        self.assertEqual(bytes(self.p.pcm), expected)
        self.assertEqual(self.lib.presented(), 2)
        for bad in [slot[:-1], slot+b'!', slot[:-1]+bytes([slot[-1] ^ 1])]:
            self.slot.write_bytes(bad)
            self.assertFalse(self.lib.checkpoint(False))
            self.assertEqual(bad, self.slot.read_bytes())
            self.assertEqual(self.overlay.read_bytes(), overlay)
        self.assertTrue(self.lib.close())
        self.slot.write_bytes(slot)
        other = Phone(64, self.card, self.base)
        self.assertFalse(other.open())
        self.assertEqual(overlay, self.overlay.read_bytes())
        changed = Phone(63, self.card, self.base, LAUNCH+b'\nother')
        self.assertFalse(changed.open())
        self.assertEqual(overlay, self.overlay.read_bytes())
        self.overlay.unlink()
        self.assertTrue(other.open())
        self.assertFalse(self.lib.checkpoint(False))
        self.assertTrue(self.lib.close())
        self.overlay.write_bytes(b'broken')
        self.assertFalse(self.p.open())
        self.assertEqual(b'broken', self.overlay.read_bytes())
        self.overlay.write_bytes(overlay)
        self.card.write_bytes(deb(extra=[('usr/share/extra', b'x')]))
        self.assertFalse(self.p.open())
        self.assertEqual(overlay, self.overlay.read_bytes())

    def test_reject(self):
        raw = deb()
        bad = bytearray(program())
        pack_into('<I', bad, 0xd00, 0x7ffffff0)
        hard_float = bytearray(program())
        pack_into('<I', hard_float, 36, 0x05000400)
        thumb = bytearray(program())
        thumb[24] |= 1
        for card in [raw[:10], raw[:-16], raw+b'x', deb(arch=b'amd64'),
                     deb(script=b'#!/bin/sh\ncd /opt/target\n./play | sh\n'),
                     deb(script=b'#!/bin/sh\n./play\n./second\n'),
                     deb(extra=[('../escape', b'!')]), deb(extra=[('usr/bin/x', None)]),
                     deb(extra=[('opt/target/play', b'again')]), deb(executable=b'bad'),
                     deb(executable=bad), deb(executable=hard_float), deb(executable=thumb)]:
            self.card.write_bytes(card)
            self.assertFalse(Phone(63, self.card, self.base).open())
            self.assertFalse(self.overlay.exists())
        self.card.write_bytes(raw)
        for model, args in [(62, LAUNCH), (65, LAUNCH), (63, b'../play'), (64, b'/usr/bin/missing')]:
            self.assertFalse(Phone(model, self.card, self.base, args).open())
        self.start(executable=program(first=0xef000000))  # no host syscalls
        with self.assertRaisesRegex(AssertionError, 'Unsupported A32'):
            self.p.step()

    def test_busy_loop_returns_control(self):
        self.start(executable=program(first=0xeafffffe))  # b .
        for _ in range(2):
            self.assertFalse(self.p.step())
            self.assertEqual(self.lib.presented(), 0)
            self.assertFalse(any(self.p.pcm))
        self.assertTrue(self.lib.pause(True))
        self.assertTrue(self.lib.close())


if __name__ == '__main__':
    unittest.main()
