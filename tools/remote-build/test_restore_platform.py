# SPDX-License-Identifier: GPL-3.0-only
"""Host-only platform restoration tests. The board verifier has its own fixtures."""
from hashlib import sha256
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo

import restore_platform as platform


class PlatformRestoreTest(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.build = self.root / 'build'
        self.inputs = self.root / 'platform-inputs.zip'
        self.sources = self.root / 'platform-sources.zip'
        with ZipFile(self.sources, 'w') as archive:
            archive.writestr('boards/esp/example.cc', 'source')
        verifier = patch.object(subprocess, 'run')
        self.verify = verifier.start()
        self.addCleanup(verifier.stop)
        self.pins = {'build/picopad/assets/fixture': sha256(b'input').hexdigest()}
        pico = patch.object(platform, 'PICOPAD', self.pins)
        pico.start()
        self.addCleanup(pico.stop)

    def pair(self, *extra, omit=None):
        with ZipFile(self.inputs, 'w') as archive:
            archive.writestr('build/', '')
            for stage in sorted(platform.REQUIRED - {omit}):
                archive.writestr(f'build/{stage}/fixture', 'input')
            for item in extra:
                archive.writestr(item, 'extra')
        return [sha256(path.read_bytes()).hexdigest() for path in (self.inputs, self.sources)]

    def test_verify_restore_and_refuse_overlay(self):
        pins = self.pair()
        platform.restore(self.root, *pins, root=self.root)
        self.verify.assert_called_once_with([sys.executable, '-B', platform.KIT, 'verify',
                                             '--inputs', self.inputs, '--sources', self.sources], check=True)
        self.assertEqual((self.build / 'iphone/sdl-java/fixture').read_text(), 'input')
        self.assertFalse((self.root / 'boards').exists())
        with self.assertRaisesRegex(ValueError, 'overlay'):
            platform.restore(self.root, *pins, root=self.root)

    def test_both_pins_required_before_verification(self):
        pins = self.pair()
        for path in (self.inputs, self.sources):
            path.write_bytes(path.read_bytes() + b'x')
            with self.assertRaisesRegex(ValueError, path.name):
                platform.restore(self.root, *pins, root=self.root)
            path.write_bytes(path.read_bytes()[:-1])
        self.verify.assert_not_called()
        self.assertFalse(self.build.exists())

    def test_picopad_requires_exact_files(self):
        pins = self.pair()
        self.pins['build/picopad/assets/tone.mp3'] = sha256(b'missing').hexdigest()
        with self.assertRaisesRegex(ValueError, 'Missing PicoPad'):
            platform.restore(self.root, *pins, root=self.root)
        self.pins['build/picopad/assets/fixture'] = sha256(b'other').hexdigest()
        with self.assertRaisesRegex(ValueError, 'Unexpected PicoPad'):
            platform.restore(self.root, *pins, root=self.root)
        self.assertFalse(self.build.exists())

    def test_verifier_failure_stops_restore(self):
        self.verify.side_effect = subprocess.CalledProcessError(2, 'kit.py')
        with self.assertRaises(subprocess.CalledProcessError):
            platform.restore(self.root, *self.pair(), root=self.root)
        self.assertFalse(self.build.exists())

    def test_partial_kit_and_unsafe_entries(self):
        link = ZipInfo('build/zune/assets/link')
        link.external_attr = 0o120777 << 16
        for item in (None, link, 'keystore.properties', 'build/../settings.gradle', 'build/peer-sources/git',
                     'build/gp32/jniLibs/private', 'build/zune/assets/FIXTURE',
                     'build/zune/assets/fixture/sub', 'build/zune/assets/aux\\bad'):
            with self.subTest(item=item), self.assertRaises(ValueError):
                pins = self.pair(item) if item else self.pair(omit='iphone/sdl-java')
                platform.restore(self.root, *pins, root=self.root)
            self.assertFalse(self.build.exists())
            self.assertFalse((self.root / 'settings.gradle').exists())


if __name__ == '__main__':
    unittest.main()
