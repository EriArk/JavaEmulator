#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run the independent GamePark board and persistence probes on the host."""
import ctypes as c
from pathlib import Path
from struct import pack
from tempfile import TemporaryDirectory
import sys
import unittest
from zlib import crc32

from diagnostic import audio_writer, elf, files, game

BLUE, GREEN, RED, YELLOW, WHITE = (0xff0000ff, 0xff00ff00, 0xffff0000, 0xffffff00, 0xffffffff)


def runtime(path):
    lib = c.CDLL(str(path.resolve()))
    for name in ('open', 'done', 'frame', 'screen', 'flush', 'checkpoint'):
        getattr(lib, 'gph_' + name).restype = c.c_bool
    lib.gph_error.restype = c.c_char_p
    lib.gph_presented.restype = c.c_uint
    lib.gph_checkpoint.argtypes = [c.c_bool]
    lib.gph_open.argtypes = [c.c_char_p, c.c_char_p]
    return lib


class Board(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.addCleanup(lib.gph_close)
        self.work = Path(work.name)
        self.pack = self.work / 'demo.gph'
        self.state = self.work / 'slot.gphstate'
        self.overlay = self.work / 'gph.files'
        self.screen = (c.c_uint32 * (320 * 240))()
        self.pcm = (c.c_int16 * 1600)()

    def enter(self, model=58, **kwargs):
        self.pack.write_bytes(game(model, files(model, **kwargs)))
        self.assertTrue(lib.gph_open(bytes(self.pack), bytes(self.work)), lib.gph_error())

    def show(self, color, keys=0):
        self.assertTrue(lib.gph_frame(keys, self.screen, self.pcm), lib.gph_error())
        self.assertEqual((self.screen[0], self.screen[-1]), (color, color))
        self.assertTrue(any(self.pcm))
        self.assertTrue(all(a == -b for a, b in zip(self.pcm[::2], self.pcm[1::2])))

    def test_audio_writer_yields(self):
        self.pack.write_bytes(game(56, [('writer.gpe', audio_writer())]))
        self.assertTrue(lib.gph_open(bytes(self.pack), bytes(self.work)), lib.gph_error())
        lib.gph_frame(0, self.screen, self.pcm)
        self.assertTrue(lib.gph_done())
        self.assertFalse(lib.gph_error())

    def test_models(self):
        for model in (56, 57, 58):
            with self.subTest(model=model):
                self.enter(model)
                self.show(BLUE)
                lib.gph_touch(80, 115)
                self.show(WHITE)
                lib.gph_touch(-1, -1)
                self.show(BLUE)
                self.show(RED, 1 << 13)
                self.show(BLUE)
                lib.gph_axes(18001, 0)
                self.show(YELLOW if model == 58 else BLUE)
                self.assertEqual(lib.gph_presented(), 6)
                lib.gph_close()
                self.overlay.unlink()

    def test_reopen_and_resume(self):
        self.enter()
        self.show(BLUE)
        self.show(RED, 1 << 13)
        self.assertTrue(lib.gph_checkpoint(True))
        self.show(BLUE)
        frame = bytes(self.pcm)
        lib.gph_close()
        self.enter()
        self.show(GREEN)
        self.assertTrue(lib.gph_checkpoint(False))
        self.assertTrue(lib.gph_screen(self.screen))
        self.assertEqual(self.screen[0], RED)
        self.show(BLUE)
        self.assertEqual(frame, bytes(self.pcm))

    def test_wiz_thread_and_copy_relocation(self):
        self.enter(57, worker=True, copy_symbol='stderr')
        for _ in range(8):
            if lib.gph_frame(0, self.screen, self.pcm):
                break
        else:
            self.fail(lib.gph_error() or 'Worker did not return its event and status')
        self.assertEqual(self.screen[0], BLUE)

    def test_unknown_copy_relocation(self):
        self.pack.write_bytes(game(57, files(57, copy_symbol='unrelated')))
        self.assertFalse(lib.gph_open(bytes(self.pack), bytes(self.work)))

    def test_formatted_file(self):
        self.enter(formatted=True)
        self.show(BLUE)
        self.assertTrue(lib.gph_flush())
        # The unsupported record must leave both the bytes and cursor intact.
        data = b'ok=37%\n-007:  4ok'
        expected = (pack('<4s4I', b'GSF1', 58, crc32(self.pack.read_bytes()), 1, 6)
                    + b'marker' + pack('<I', len(data)) + data)
        self.assertEqual(self.overlay.read_bytes(), expected + pack('<I', crc32(expected)))

    def test_corrupt_state(self):
        self.enter()
        self.show(BLUE)
        self.assertTrue(lib.gph_checkpoint(True))
        valid = self.state.read_bytes()
        for bad in [valid[:-1], valid + b'X', valid[:-1] + bytes([valid[-1] ^ 1])]:
            self.state.write_bytes(bad)
            self.assertFalse(lib.gph_checkpoint(False))
            self.show(RED, 1 << 13)
            self.assertEqual(self.state.read_bytes(), bad)
        self.state.write_bytes(valid)
        self.assertTrue(lib.gph_checkpoint(False))
        self.show(BLUE)

    def test_foreign_state(self):
        self.enter()
        self.show(BLUE)
        self.assertTrue(lib.gph_checkpoint(True))
        lib.gph_close()
        before = self.overlay.read_bytes()
        for model, payload in [(57, files(57)), (58, files(58) + [('more', b'file')])]:
            self.pack.write_bytes(game(model, payload))
            self.assertFalse(lib.gph_open(bytes(self.pack), bytes(self.work)))
            self.assertEqual(before, self.overlay.read_bytes())
            self.overlay.unlink()
            self.assertTrue(lib.gph_open(bytes(self.pack), bytes(self.work)))
            self.assertFalse(lib.gph_checkpoint(False))
            self.show(BLUE)
            lib.gph_close()
            self.overlay.write_bytes(before)

    def test_unreadable_overlay(self):
        self.overlay.write_bytes(b'broken')
        self.pack.write_bytes(game(58, files(58)))
        self.assertFalse(lib.gph_open(bytes(self.pack), bytes(self.work)))
        self.assertEqual(self.overlay.read_bytes(), b'broken')

    def test_reject_input(self):
        base = files(57)
        for data in (game(56, base)[:-1], game(57, base + base),
                     game(58, [('../test', elf(58))]), game(58, [('a', b'?')]),
                     game(56, files(56, bad_name=True)), game(99, base),
                     game(57, base) + b'x'):
            self.pack.write_bytes(data)
            self.assertFalse(lib.gph_open(bytes(self.pack), bytes(self.work)))
            self.assertFalse(self.overlay.exists())


if __name__ == '__main__':
    lib = runtime(Path(sys.argv.pop(1)))
    unittest.main()
