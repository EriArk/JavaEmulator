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

    def test_joint_source_and_provider_inputs(self):
        app = 'app/src/main/java/ru/playsoftware/j2meloader/catalog/'
        required = {app + name + '.java' for name in (
            'ExternalLibrary', 'LinuxPhoneDeb', 'MotoEzxPackage', 'MotoMagxPackage', 'SailfishRpm', 'SiemensFlash')}
        required.update(('tools/portable-distribution/indirect.py', 'tools/portable-distribution/joint_sources.py',
                         'tools/portable-distribution/test_joint_sources.py',
                         'tools/restore-symbian-sources.py', 'tools/test_restore_symbian_sources.py',
                         'app/src/fdroidDebug/AndroidManifest.xml', 'engines/blackberry/bridge/build.gradle',
                         'engines/tamagotchi/bridge/build.gradle'))
        self.assertFalse(required - review.inputs(set()))

    def test_candidate_recipe_from_archive(self):
        selector = 'tools/remote-build/iphone_candidate.py'
        recipe = {path: path.encode() for path in review.IPHONE_RECIPE}
        self.assertEqual(len(recipe), 19)
        self.assertIn('engines/iphone/display.patch', recipe)
        self.assertIn('engines/iphone/playback.patch', recipe)
        self.assertIn('engines/iphone/opensl-pause.patch', recipe)
        self.assertIn('engines/iphone/armv7.patch', recipe)
        self.assertIn('engines/iphone/arm64-halt.patch', recipe)
        requested = {selector, *recipe}
        packaging = {'tools/iphone-probe/notice-inputs.sha256',
                     'tools/iphone-probe/credits.py', 'tools/iphone-probe/bindings_notices.py',
                     'tools/remote-build/iphone_link.py', 'tools/remote-build/iphone-pair.sh',
                     'engines/iphone/bridge/build.gradle',
                     'engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneActivity.java'}
        self.assertFalse((requested | packaging) - review.inputs(set()))
        digest = sha256(b''.join(name.encode() + b'\0' + sha256(data).digest()
                                 for name, data in sorted(recipe.items()))).hexdigest()
        pin = f'RECIPE_SHA256 = "{digest}"\n'.encode()

        def sample(code):
            return review.read_sample(stream((selector, code), *recipe.items()), requested)

        self.assertEqual(sample(b'raise AssertionError()\n' + pin).keys(), requested)
        for invalid in (b'pass', pin * 2, b'RECIPE_SHA256 = compute()'):
            with self.subTest(code=invalid), self.assertRaisesRegex(ValueError, 'recipe digest'):
                sample(invalid)
        recipe['engines/iphone/openal-archive.patch'] = b'changed'
        with self.assertRaisesRegex(ValueError, 'recipe digest'):
            sample(pin)

    def test_gp32_tracked_probe_inputs(self):
        app = 'app/src/main/java/ru/playsoftware/j2meloader/'
        host = 'engines/gp32/host/io/github/eriark/abyssme/gp32/'
        probe = 'tools/gp32-probe/'
        selected = review.inputs({9})
        for name in ('Gp32Library', 'Gp32SaveCard', 'Gp32SaveLock'):
            self.assertTrue(review.recipe_source(host + name + '.java'))
        for name in ('blank.py', 'song.py', 'yanl.py', 'test.py', 'setup_host.py', 'Reserve.java',
                     'Gp32RestorePair.java', 'Gp32SaveCardTest.java', 'Gp32SetupTest.java'):
            self.assertIn(probe + name, selected)
        self.assertIn('tools/resource-probe/check.py', selected)
        for name in ('applist/AppItem', 'applist/SaveCardAction', 'catalog/ExternalLibrary',
                     'catalog/HandheldBackup', 'catalog/SourceIdentity', 'handheld/ManagedGameLibrary'):
            self.assertIn(app + name + '.java', selected)
        folder = probe + 'Gp32FolderTest.java'
        self.assertNotIn(folder, selected)
        self.assertTrue(review.recipe_source(folder))
        self.assertFalse(review.recipe_source(probe + 'private/Other.java'))
        for name in ('game.gxb', 'game.FXE', 'game.fpk', 'card.portable.smc'):
            self.assertRegex(probe + name, review.PAYLOAD)
            self.assertFalse(review.recipe_source(probe + name))

    def test_separate_probe_inputs(self):
        for shelf, names in (
                (61, {'tools/pmb887x-probe/PhoneTest.java', 'tools/pmb887x-probe/PauseTest.java',
                      'tools/remote-build/test_pmb_build.py'}),
                (62, {'tools/nokiageos-probe/GeosProbe.java', 'tools/nokiageos-probe/GeosSetupProbe.java',
                      'tools/nokiageos-probe/boot-probe.S', 'tools/nokiageos-probe/diagnostic.S',
                      'tools/nokiageos-probe/interaction.S', 'app/src/main/res/values/nokiageos.xml'})):
            with self.subTest(shelf=shelf):
                self.assertFalse(names - review.inputs({shelf}))
                self.assertFalse(names & review.inputs(set()))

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
