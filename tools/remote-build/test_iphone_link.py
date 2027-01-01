#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise final-link capture and replay without a compiler or an SDK."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import iphone_link as link


class LinkEvidence(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.out = Path(work.name).resolve()
        (self.out / 'evidence').mkdir()
        self.sdl = self.out / 'touchHLE/android-sdl/libSDL2.so'
        self.core = self.out / 'touchHLE' / link.CORE.relative_to(link.ROOT)
        self.staged = self.out / 'candidate/build/iphone/jniLibs/arm64-v8a'
        self.staged.mkdir(parents=True)
        for product in (self.sdl, self.core):
            product.parent.mkdir(parents=True)
            product.write_bytes(product.name.encode())
            (self.staged / product.name).write_bytes(product.read_bytes())
        self.flags = ['-Xlinker', '--trace', '-shared', '-Wl,-z,max-page-size=16384', '-o']
        paths = patch.multiple(link, ROOT=self.out / 'touchHLE', SDL=self.sdl, CORE=self.core,
                               PRODUCTS=dict(sdl=self.sdl, core=self.core))
        paths.start()
        self.addCleanup(paths.stop)
        self.obj = link.SDL.parent / 'build.Abc12345/obj'
        self.rust = link.CORE.parent / 'deps' / link.CORE.name
        self.obj.mkdir(parents=True)
        self.rust.parent.mkdir()
        source = link.ROOT / 'src/android_cipher.c'
        source.parent.mkdir()
        source.write_bytes(b'bridge')
        self.bridge = link.ROOT / 'target' / f'abyss-cipher-{link.digest(source)}.o'
        self.bridge.write_bytes(b'compiled object')

    def record(self, kind, cwd, cmd, trace):
        binary = link.output(kind, cwd, cmd)
        product = self.sdl if kind == 'sdl' else self.core
        def fake(argv, check, stdout):
            self.assertEqual(argv, cmd)
            self.assertTrue(check)
            stdout.write(trace)
            binary.write_bytes(product.read_bytes())
        with patch.object(Path, 'cwd', return_value=cwd), patch.object(link.subprocess, 'run', fake):
            link.capture(kind, cmd[0], *cmd[3:])

    def pair(self):
        self.record('sdl', self.obj, [str(link.NDK_BIN / 'clang'), *self.flags, link.SDL.name,
                    '--target=aarch64-none-linux-android29'], b'SDL.c.o\n')
        self.record('core', link.ROOT, [str(link.DRIVER), *self.flags, str(self.rust), '-lSDL2', str(self.bridge)],
                    f'crtbegin.o\n{link.SDL}\n{self.bridge}\n'.encode())

    def test_replay_and_stage(self):
        self.pair()
        self.assertEqual(link.verify(self.out), dict(sdl=link.digest(self.sdl), core=link.digest(self.core)))
        (self.staged / self.core.name).write_bytes(b'old')
        with self.assertRaises(ValueError):
            link.verify(self.out)

    def test_bridge_object(self):
        self.pair()
        for bad in ('', 'old.o', f'{self.bridge}\n{self.bridge}', f'/other/{self.bridge.name}'):
            with self.subTest(trace=bad), self.assertRaises(ValueError):
                link.check_bridge(self.out, [str(self.bridge)], bad.encode())
            with self.subTest(arg=bad), self.assertRaises(ValueError):
                link.check_bridge(self.out, [bad], str(self.bridge).encode())
        self.bridge.write_bytes(b'changed')
        with self.assertRaises(ValueError):
            link.verify(self.out)

    def test_changed_trace(self):
        self.pair()
        with (self.out / 'evidence/core.trace').open('ab') as stream:
            stream.write(b'another.o\n')
        with self.assertRaises(ValueError):
            link.verify(self.out)

    def test_sdl_replaced_even_in_both_copies(self):
        self.pair()
        for path in (self.sdl, self.staged / self.sdl.name):
            path.write_bytes(b'stale SDL')
        with self.assertRaises(ValueError):
            link.verify(self.out)

    def test_different_sdl_receipt_for_identical_binary(self):
        self.pair()
        with (self.out / 'evidence/sdl.json').open('ab') as stream:
            stream.write(b'\n')
        with self.assertRaises(ValueError):
            link.verify(self.out)

    def test_symlink_with_identical_bytes(self):
        self.pair()
        self.sdl.unlink()
        self.sdl.symlink_to(self.staged / self.sdl.name)
        with self.assertRaises(ValueError):
            link.verify(self.out)

    def test_wrong_resolution(self):
        for line in ('', '-lSDL2', f'-L{link.SDL.parent}', 'NEEDED [libSDL2.so]',
                     '/old/libSDL2.so', f'{link.SDL}\n{link.SDL}', f'{link.SDL}\n/old/libSDL2.so.0',
                     f'{link.SDL}\nlibSDL2.a(stale.o)', f'{link.SDL.parent}/../android-sdl/libSDL2.so'):
            with self.subTest(line=line), self.assertRaises(ValueError):
                link.check_trace('core', f'x.o\n{line}\n'.encode())

    def test_unrelated_link(self):
        for bad in (['-Wl,-z,max-page-size=4096'], ['-o', 'other.so'], ['@response']):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                link.output('core', link.ROOT, [str(link.DRIVER), *self.flags, str(self.rust), *bad])


if __name__ == '__main__':
    unittest.main()
