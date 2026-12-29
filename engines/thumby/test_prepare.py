#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the original Thumby packaging rules without a guest image or compiler."""
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
import warnings
from zipfile import ZipFile

import prepare


class OriginalThumby(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.assets = self.root / 'assets'
        self.apk = self.root / 'app.zip'
        self.inputs = self.root / 'inputs.zip'
        self.sources = self.root / 'sources.zip'
        self.generated = {name: name.encode() for name in (
            *prepare.LICENSES.values(), 'thumby/lib.json', 'thumby/rp2040/rp2040.js', 'thumby/lib/font.bin')}
        self.editor = {'LICENSE': b'license', 'rp2040js/src/rp2040.ts': b'cpu'}
        self.files = {**self.generated, **prepare.read(prepare.HOST),
                      **{name: b'dependency' for name in prepare.DEPENDENCIES},
                      'rp2040/thumby.rom': bytes(16384)}
        hashes = patch.multiple(prepare, RUNTIME_HASH=prepare.digest(self.generated),
                                 SOURCE_HASH=prepare.digest(self.editor))
        hashes.start()
        self.addCleanup(hashes.stop)
        prepare.write(self.assets, self.generated)
        self.pack(self.apk, 'assets/', self.files)
        self.pack(self.inputs, 'build/thumby/assets/', self.generated)
        self.pack(self.sources, 'thumby-editor/', self.editor)

    @staticmethod
    def pack(path, prefix, files):
        with ZipFile(path, 'w') as zipfile:
            for name, data in files.items():
                zipfile.writestr(prefix + name, data)

    def verify(self):
        with redirect_stdout(StringIO()):
            prepare.verify(self.apk, self.inputs, self.sources)

    def test_staged_without_guest(self):
        with redirect_stdout(StringIO()):
            prepare.verify(self.assets)
        for extra in ('bootrom.bin', 'emulator-firmware.uf2', 'lib/TClogo.bin', 'rp2040/gdb/index.js'):
            path = self.assets / 'thumby' / extra
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(b'old')
            with self.assertRaises(ValueError):
                prepare.verify(self.assets)
            path.unlink()

    def test_final_host_and_guest(self):
        self.verify()
        for name in self.files:
            with self.subTest(name=name):
                files = dict(self.files)
                del files[name]
                self.pack(self.apk, 'assets/', files)
                with self.assertRaises(ValueError):
                    self.verify()
        for name in ('thumby/runtime.js', 'thumby/rp2040/rp2040.js', 'rp2040/thumby.rom', 'thumby/other'):
            self.pack(self.apk, 'assets/', {**self.files, name: b'unexpected'})
            with self.assertRaises(ValueError):
                self.verify()

    def test_source_and_input_archives(self):
        self.verify()
        self.pack(self.sources, 'thumby-editor/', {**self.editor, 'logo.bin': b'unreviewed'})
        with self.assertRaisesRegex(ValueError, 'source subset'):
            self.verify()
        self.pack(self.sources, 'thumby-editor/', self.editor)
        with warnings.catch_warnings(), ZipFile(self.inputs, 'a') as archive:
            warnings.simplefilter('ignore', UserWarning)
            archive.writestr('build/thumby/assets/thumby/lib.json', b'duplicate')
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            self.verify()


if __name__ == '__main__':
    unittest.main()
