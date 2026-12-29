#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Host regression checks using the unmodified Beta 2 exen-vm.tar.gz."""
import gzip
import hashlib
from io import BytesIO
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

MODULE = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(MODULE))
import prepare_sources as sources

ARCHIVE = APP_SOURCE = None
# Independent reference prepared with RC11 app-source patches and SpriteList.zig.
PREPARED = 'b9b3bb472255e504b6f82dc854ebc4be087951120ddd072cad6ee43e95d4052b'
# Only these three files changed for opt-in selection. Pin their original
# archive bytes separately. The native adapter comparison remains exact.
RC11_SELECTORS = {
    'engines/exen/bridge/build.gradle': '601b6332f818421d103b8bc249593da2626c296202bdd48edf889be5be522508',
    'engines/exen/host/ExenActivity.java': '769e8da3b5dae9700bfb170cb5a078ecd2e5c98a2ecdb3e43ca715816b27473a',
    'engines/exen/host/ExenCore.java': 'babc857d518a553de2830a537d071cbe7b28643ba3c8c538d046f4283e792e58',
}


class SourceTest(unittest.TestCase):
    def setUp(self):
        if ARCHIVE is None:
            self.skipTest('Run test_sources.py with the Beta 2 exen-vm.tar.gz')
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.root = Path(scratch.name)

    def check(self, source, error=None, module=MODULE):
        env = dict(os.environ, TMPDIR=str(self.root), ZIG='no-zig')
        env.pop('ANDROID_NDK_HOME', None)
        run = subprocess.run(['bash', module / 'build-native.sh', '--check-sources', source],
                             env=env, capture_output=True, text=True)
        if error:
            self.assertNotEqual(run.returncode, 0)
            self.assertIn(error, run.stderr)
        else:
            self.assertEqual(run.returncode, 0, run.stderr)
            self.assertIn(f'108 files, SHA-256 {PREPARED}', run.stdout)

    def test_archive(self):
        self.check(ARCHIVE)
        self.assertEqual(list(self.root.iterdir()), [])

    def test_archive_changed(self):
        changed = self.root / 'exen-vm.tar.gz'
        changed.write_bytes(ARCHIVE.read_bytes() + b'\0')
        self.check(changed, 'Wrong SHA-256')

    def test_rc11_adapter(self):
        if APP_SOURCE is None:
            self.skipTest('Supply the RC11 app-source ZIP to compare adapter files')
        prefixes = ('engines/exen/native/', 'engines/exen/host/', 'engines/exen/bridge/')
        with ZipFile(APP_SOURCE) as release:
            names = [name for name in release.namelist()
                     if name.startswith(prefixes) and not name.endswith('/')]
            self.assertEqual(len(names), 13)
            self.assertTrue(RC11_SELECTORS.keys() <= set(names))
            for name in [*names, 'engines/handheld/native/frontend.h']:
                original = release.read(name)
                if name in RC11_SELECTORS:
                    self.assertEqual(hashlib.sha256(original).hexdigest(), RC11_SELECTORS[name], name)
                else:
                    self.assertEqual((MODULE.parents[1] / name).read_bytes(), original, name)

    def test_checkout(self):
        # Stand in for the external Git repository. A git archive is uncompressed.
        root = bytes(self.root.resolve())
        head = sources.REVISION.encode()
        data = gzip.decompress(ARCHIVE.read_bytes())
        with patch.object(subprocess, 'check_output', side_effect=[root, head, b'', data]) as git:
            self.assertEqual(sources.source_bytes(self.root), data)
            self.assertEqual(git.call_args.args[0][-4:], [sources.REVISION, '--', 'LICENSE', 'exen-core'])
        self.assertEqual(len(sources.subset(data)), 107)
        for replies, message in [([root, b'wrong'], 'revision'), ([root, head, b' M LICENSE'], 'clean'),
                                 ([root, head, b'?? extra'], 'clean')]:
            with patch.object(subprocess, 'check_output', side_effect=replies):
                with self.assertRaisesRegex(ValueError, message):
                    sources.source_bytes(self.root)

    def test_invalid_subset(self):
        for revision, name, kind, error in [
            ('wrong', 'LICENSE', tarfile.REGTYPE, 'revision'),
            (sources.REVISION, 'LICENSE', tarfile.REGTYPE, 'differs'),
            (sources.REVISION, 'exen-core/../../outside', tarfile.REGTYPE, 'Unexpected'),
            (sources.REVISION, 'exen-core/link', tarfile.SYMTYPE, 'Unexpected'),
            (sources.REVISION, 'exen-core/link', tarfile.LNKTYPE, 'Unexpected'),
        ]:
            data = BytesIO()
            with tarfile.open(fileobj=data, mode='w', pax_headers={'comment': revision}) as tar:
                entry = tarfile.TarInfo('Handyplay/' + name)
                entry.type = kind
                tar.addfile(entry)
            with self.assertRaisesRegex(ValueError, error):
                sources.subset(data.getvalue())

    def test_incomplete_adapter(self):
        module = self.root / 'engines/exen'
        shutil.copytree(MODULE / 'native', module / 'native')
        for name in ('build-native.sh', 'prepare_sources.py'):
            shutil.copyfile(MODULE / name, module / name)
        self.check(ARCHIVE, 'handheld/native/frontend.h', module)
        shared = module.parent / 'handheld/native'
        shared.mkdir(parents=True)
        shutil.copyfile(MODULE.parent / 'handheld/native/frontend.h', shared / 'frontend.h')
        (module / 'native/melody.h').write_bytes(b'')
        self.check(ARCHIVE, 'melody.h', module)


if __name__ == '__main__':
    if len(sys.argv) not in (2, 3):
        sys.exit(f'Usage: {sys.argv[0]} /path/to/exen-vm.tar.gz [RC11-app-source.zip]')
    if len(sys.argv) == 3:
        APP_SOURCE = Path(sys.argv.pop()).resolve()
    ARCHIVE = Path(sys.argv.pop()).resolve()
    unittest.main(verbosity=2)
