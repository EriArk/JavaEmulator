# SPDX-License-Identifier: GPL-3.0-only
"""Run with OSP_SYMBIAN_SOURCES pointing to the original component ZIPs."""
from hashlib import sha256
from io import BytesIO
import os
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZIP_STORED, ZipFile

if __package__:
    from . import sources
else:
    import sources


class StandaloneSourcesTest(unittest.TestCase):
    def test_reject_unknown_input(self):
        with self.assertRaisesRegex(ValueError, 'original locked Dynarmic'):
            sources.standalone_zip(b'not the locked archive')

    @unittest.skipUnless(os.environ.get('OSP_SYMBIAN_SOURCES'), 'Supply the locked Symbian archives')
    def test_locked_archives(self):
        original = Path(os.environ['OSP_SYMBIAN_SOURCES'])
        dynarmic = '11-src_external_dynarmic.zip'
        boost = '12-src_external_ext-boost.zip'
        data = (original / dynarmic).read_bytes()
        trimmed = sources.standalone_zip(data)
        self.assertEqual(sha256(trimmed).hexdigest(), sources.STANDALONE_DYNARMIC_SHA256)
        self.assertEqual(trimmed, sources.standalone_zip(data))
        with self.assertRaises(ValueError):
            sources.standalone_zip(trimmed)

        with ZipFile(BytesIO(data)) as upstream, ZipFile(BytesIO(trimmed)) as subset:
            names = subset.namelist()
            self.assertEqual(names, sorted(set(names)))
            self.assertEqual(len(names), 528)
            self.assertEqual(sum(n.endswith(('.cpp', '.cc', '.c')) for n in names), 180)
            for name in names:
                self.assertNotRegex(name, r'(^|/)(docs?|tests?|catch|examples?|assets|fonts)/')
                self.assertNotRegex(name, r'\.(ttf|woff|eot|svg|png|md)$')
                self.assertEqual(subset.getinfo(name).compress_type, ZIP_STORED)
                self.assertEqual(subset.read(name), upstream.read(name), name)
            for name in ('LICENSE.txt', 'externals/fmt/LICENSE.rst', 'externals/mcl/LICENSE',
                         'externals/oaknut/LICENSE', 'externals/robin-map/LICENSE',
                         'externals/xbyak/COPYRIGHT', 'externals/zycore/LICENSE', 'externals/zydis/LICENSE'):
                self.assertIn(name, names)

        with TemporaryDirectory() as folder:
            root = Path(folder)
            (root / dynarmic).write_bytes(trimmed)
            (root / boost).write_bytes((original / boost).read_bytes())
            sources.prepare(original, root / 'full')
            sources.prepare(root, root / 'standalone')
            self.assertEqual((root / 'full/bada-osp.txt').read_bytes(),
                             (root / 'standalone/bada-osp.txt').read_bytes())
            fmt = 'dynarmic/externals/fmt/CMakeLists.txt'
            self.assertIn(b' README.rst ChangeLog.rst', (root / 'full' / fmt).read_bytes())
            self.assertNotIn(b' README.rst ChangeLog.rst', (root / 'standalone' / fmt).read_bytes())
            for name in (dynarmic, boost):
                # Trailing bytes leave the ZIP readable but invalidate its identity.
                path = root / name
                good = path.read_bytes()
                path.write_bytes(good + b'extra')
                with self.assertRaisesRegex(ValueError, name):
                    sources.prepare(root, root / ('reject-' + name))
                path.write_bytes(good)


if __name__ == '__main__':
    unittest.main()
