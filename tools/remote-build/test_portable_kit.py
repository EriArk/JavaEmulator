# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the isolated debug kit without Android tools or game files."""
from contextlib import ExitStack, redirect_stdout
from hashlib import sha256
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from portable_kit import cores, export, kit, restore


class PortableKitTest(unittest.TestCase):
    def setUp(self):
        context = ExitStack()
        self.addCleanup(context.close)
        context.enter_context(redirect_stdout(StringIO()))
        self.root = Path(context.enter_context(TemporaryDirectory()))
        self.source = self.root / 'portable-sources.zip'
        self.out = self.root / 'portable-kit.zip'
        self.inputs = self.root / 'builder'
        guest = {'rp2040/guest-source.zip': b'source', 'rp2040/thumby.rom': b'shared'}
        value = sha256(b'pico').hexdigest()
        context.enter_context(patch.multiple(kit, COMPANIONS={'rp2040-boot': kit.runtime.digest(guest)},
                                             PICOSYSTEM=value))
        context.enter_context(patch.multiple(cores, BUILD=self.inputs, PICOSYSTEM=value))
        context.enter_context(patch.object(cores, 'selections', return_value=['gp32']))
        context.enter_context(patch.object(cores.sky, 'FILES', {'LICENSE': sha256(b'license').hexdigest()}))
        kit.runtime.write_files(self.inputs / 'rp2040-boot/assets', {**guest, 'rp2040/guest.rom': b'pico'})
        kit.write_zip(self.source, {'portable/gp32/LICENSE': b'license'})
        export(self.source, self.out)

    def pin(self):
        return sha256(self.out.read_bytes()).hexdigest()

    def test_verified_round_trip_and_no_overlay(self):
        copy = self.root / 'copy.zip'
        export(self.source, copy)
        self.assertEqual(self.out.read_bytes(), copy.read_bytes())
        with self.assertRaises(FileExistsError):
            export(self.source, self.out)
        restore(self.out, self.pin(), self.root)
        self.assertEqual(kit.runtime.read_tree(self.root / 'build'), {
            'portable/gp32/LICENSE': b'license', **kit.runtime.read_tree(self.inputs)})
        with self.assertRaisesRegex(ValueError, 'overlay'):
            restore(self.out, self.pin(), self.root)

    def test_reject_modified_inputs_before_staging(self):
        with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
            restore(self.out, '0' * 64, self.root)
        with ZipFile(self.out) as archive:
            entries = {k: archive.read(k) for k in archive.namelist()}
        for name in (*entries, 'portable/gp32/game.gxb', 'rp2040/other.rom', '../outside'):
            self.out.unlink()
            kit.write_zip(self.out, {**entries, name: b'wrong'})
            with self.subTest(name=name), self.assertRaises(ValueError):
                restore(self.out, self.pin(), self.root)
            self.assertFalse((self.root / 'build').exists())


if __name__ == '__main__':
    unittest.main()
