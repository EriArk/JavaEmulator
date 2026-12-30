# SPDX-License-Identifier: GPL-3.0-only
"""Offline tests for the selected source export. No project binaries or Git remotes."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import tarfile
from tempfile import TemporaryDirectory
import unittest

import review


def stream(*entries):
    dest = BytesIO()
    with tarfile.open(fileobj=dest, mode='w') as archive:
        for name, data in entries:
            entry = tarfile.TarInfo(name)
            if data is None:
                entry.type = tarfile.SYMTYPE
                entry.linkname = 'ignored'
                archive.addfile(entry)
            else:
                entry.size = len(data)
                archive.addfile(entry, BytesIO(data))
    return dest.getvalue()


class Review(unittest.TestCase):
    def test_source_scope(self):
        for path in ('engines/wince-portable/sky.rs', 'engines/gp32/portable/board.c',
                     'engines/winphone/bridge/src/portable/java/Player.java',
                     'engines/zaurus/host/example/Activity.java', 'engines/gp2x/mobile/java/Core.java',
                     'tools/pmb887x-probe/kit.py', 'engines/boards/esp.sources'):
            self.assertTrue(review.recipe_source(path), path)
        for path in ('engines/unused/host/Player.java', 'engines/gp32/private/native.c',
                     'engines/winphone/bridge/src/wpr/java/EngineLoader.java',
                     'engines/gp32/portable/save.bin', 'engines/pmb887x/portable/brom.c',
                     'engines/bada/osp/engine.apk', 'tools/local-probe/test.py'):
            self.assertFalse(review.recipe_source(path), path)

    def test_reject_unexpected_members(self):
        entries = [('a', b'data')]
        for extra in [('A', b'other'), ('a', b'again'), ('b', b'unknown'), ('empty', b''),
                      ('link', None), ('../x', b'a'), ('/x', b'a'), ('a\\b', b'a'), ('a:stream', b'a')]:
            with self.subTest(path=extra[0]), self.assertRaisesRegex(ValueError, 'Unexpected archive'):
                review.read_sample(stream(*entries, extra), {'a', extra[0]} - {'b'})

    def test_license_content(self):
        name = next(iter(review.GRANTS))
        with self.assertRaisesRegex(ValueError, 'Wrong license'):
            review.read_sample(stream((name, b'stale')), {name})

    def test_joint_bridge_inputs(self):
        webos = 'engines/webos/bridge/src/main/assets/'
        credit = webos + 'licenses/webos-art.txt'
        selected = review.inputs(set())
        required = {webos + 'webos/mojo.js', credit, 'engines/gameking/tama/vendor/LICENSE',
                    'engines/tamagotchi/bridge/src/main/assets/licenses/Tamagotchi.txt',
                    'tools/remote-build/joint-public.sha256'}
        self.assertFalse(required - selected)
        self.assertNotIn('engines/pmb887x/portable/NOTICE.txt', selected)
        with self.assertRaisesRegex(ValueError, 'webos-art.txt'):
            review.read_sample(stream((credit, b'stale')), {credit})

    def test_notice_matches_exact_package_entry(self):
        joint = 'tools/remote-build/joint-public.sha256'
        pmb = 'engines/pmb887x/portable/'
        cases = (
            (joint, 'engines/gameking/tama/vendor/LICENSE', 'assets/licenses/TamaLIB-GPL.txt'),
            (joint, 'engines/tamagotchi/bridge/src/main/assets/licenses/Tamagotchi.txt',
             'assets/licenses/Tamagotchi.txt'),
            (pmb + 'assets.sha256', pmb + 'NOTICE.txt', 'licenses/pmb887x/NOTICE.txt'),
        )
        text = b'original'
        digest = sha256(text).hexdigest()
        for manifest, source, name in cases:
            with self.subTest(source=source):
                requested = {manifest, source}
                self.assertFalse(requested - review.inputs({61}))
                row = f'{digest}  {name}\n'.encode()
                other = f'{digest}  other/{name}\n'.encode()

                def sample(data, rows):
                    return review.read_sample(stream((source, data), (manifest, rows)), requested)

                self.assertEqual(sample(text, other + row)[source], text)
                for data, rows in ((b'modified', row), (text, other), (text, row + row), (text, b'no-path\n')):
                    with self.assertRaisesRegex(ValueError, 'notice'):
                        sample(data, rows)

    def test_fresh_sample_only(self):
        path = 'engines/gp32/portable/board.c'
        source = review.read_sample(stream((path, b'text')), {path})
        with TemporaryDirectory() as folder:
            target = Path(folder) / 'new'
            review.save_sample(target, source)
            self.assertEqual((target / path).read_bytes(), b'text')
            with self.assertRaisesRegex(ValueError, 'new checkout'):
                review.save_sample(target, {path: b'replaced'})
            self.assertEqual((target / path).read_bytes(), b'text')


if __name__ == '__main__':
    unittest.main()
