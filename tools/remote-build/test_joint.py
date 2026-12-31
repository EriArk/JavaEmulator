# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the staging boundary without an Android SDK, public binaries or game files."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import joint
from test_portable_matrix import build_config


def pins(files):
    return {k: sha256(v).hexdigest() for k, v in files.items()}


def archive(files):
    raw = BytesIO()
    with ZipFile(raw, 'w') as out:
        for name, data in files.items():
            out.writestr(name, data)
    return ZipFile(raw)


class JointInputs(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        self.old = dict.fromkeys(joint.REPLACED, b'previous')
        importer = patch.object(joint, 'RAR_INPUT_SHA256', sha256(b'importer').hexdigest())
        importer.start()
        self.addCleanup(importer.stop)
        self.guest = {'rp2040/' + k: k.encode() for k in ('thumby.rom', 'guest.rom', 'guest-source.zip')}
        self.base = {**self.old, 'build/bada/jni/arm64-v8a/libabyssbadarar.so': b'importer',
                     **{'build/rp2040-boot/assets/' + k: v for k, v in self.guest.items()}}
        self.extra = {'build/portable/gameking/stub.cpp': b'source',
                      **{'build/rp2040-boot/assets/' + k: v for k, v in self.guest.items()}}

    def stage(self):
        def write(root, items):
            joint.kit.runtime.write_files(root, items)
        with patch.object(joint, 'REPLACED', pins(self.old)), \
                patch.object(joint.platform, 'restore', side_effect=lambda *a: write(a[-1], self.base)), \
                patch.object(joint.portable_kit, 'restore', side_effect=lambda *a: write(a[-1], self.extra)), \
                patch.object(joint.cores, 'guest_files', side_effect=lambda files: files):
            joint.restore(None, 'first', 'second', None, 'third', self.root)

    def test_fresh_and_never_overlaid(self):
        self.stage()
        expected = {**self.base, **self.extra}
        for key in self.old:
            del expected[key]
        self.assertEqual(joint.cores.read_tree(self.root), expected)
        with self.assertRaisesRegex(ValueError, 'overlay'):
            self.stage()
        self.assertEqual(joint.cores.read_tree(self.root), expected)

    def test_rar_input_is_required_before_merging_and_when_checking_the_package(self):
        for data in (None, b'wrong importer'):
            with self.subTest(data=data):
                if data is None:
                    del self.base[joint.RAR_PATH]
                else:
                    self.base[joint.RAR_PATH] = data
                with self.assertRaisesRegex(ValueError, 'RAR'):
                    self.stage()
                self.assertEqual(list(self.root.iterdir()), [])
                with patch.object(joint, 'REPLACED', pins(self.old)), archive(self.base) as source:
                    with self.assertRaisesRegex(ValueError, 'RAR'):
                        joint.Retained(source)

    def test_public_inputs_without_picosystem_retain_the_portable_image(self):
        pico = 'build/rp2040-boot/assets/rp2040/guest.rom'
        del self.base[pico]
        self.stage()
        expected = {k: v for k, v in self.base.items() if k not in self.old}
        self.assertEqual(joint.cores.read_tree(self.root), {**expected, **self.extra})
        self.assertNotIn(pico, self.base)

    def test_missing_thumby_cannot_be_supplied_by_portable(self):
        del self.base['build/rp2040-boot/assets/rp2040/thumby.rom']
        with self.assertRaisesRegex(ValueError, 'RP2040'):
            self.stage()
        self.assertEqual(list(self.root.iterdir()), [])

    def test_mismatch_does_not_publish_either_half(self):
        for tree, key in ((self.base, 'build/exen/assets/unexpected.txt'),
                          (self.base, next(iter(self.old))),
                          (self.base, 'build/rp2040-boot/assets/rp2040/guest.rom'),
                          (self.extra, 'build/rp2040-boot/assets/rp2040/thumby.rom'),
                          (self.extra, 'build/unexpected/file'),
                          (self.base, 'build/portable/gameking/stub.cpp')):
            with self.subTest(key=key), patch.dict(tree, {key: b'conflict'}):
                with self.assertRaises(ValueError):
                    self.stage()
                self.assertEqual(list(self.root.iterdir()), [])

    def test_view_keeps_all_other_inputs(self):
        with patch.object(joint, 'REPLACED', pins(self.old)):
            with archive(self.base) as source:
                view = joint.Retained(source)
                self.assertEqual({i.filename: view.read(i) for i in view.infolist()},
                                 {k: v for k, v in self.base.items() if k not in self.old})
            for name in [*self.old, 'build/exen/new-file']:
                with archive({**self.base, name: b'other'}) as source, self.assertRaises(ValueError):
                    joint.Retained(source)

    def test_only_reviewed_public_companions(self):
        approved = {k: k.encode() for k in joint.COMPANIONS}
        with patch.object(joint, 'COMPANIONS', pins(approved)):
            with archive(approved) as package:
                self.assertEqual(joint.public_companions(package), approved)
            for key in approved:
                with self.subTest(key=key):
                    with archive({**approved, key: b'other'}) as package, self.assertRaises(ValueError):
                        joint.public_companions(package)
                    with archive({k: v for k, v in approved.items() if k != key}) as package, self.assertRaises(ValueError):
                        joint.public_companions(package)

    def test_sources_for_symbian_patches(self):
        engine = self.root / 'engine'
        upstream = engine / 'src/patch/example/group'
        upstream.mkdir(parents=True)
        scdv = engine / 'src/patch/scdv/group'
        scdv.mkdir(parents=True)
        engine_pin = engine / 'ABYSS_REVISION'
        engine_pin.write_text('expected')
        symbian = self.root / 'engines/symbian'
        overlays = symbian / 'scdv/patch'
        overlays.mkdir(parents=True)
        (symbian / 'source-lock.json').write_text('{"eka2l1":"expected"}')
        (upstream / 'example_general.dll').write_bytes(b'patch')
        (scdv / 'scdv_general.dll').write_bytes(b'prior')
        (overlays / 'scdv_general.dll').write_bytes(b'screen')
        files = {'assets/patch/example_general.dll': b'patch', 'assets/patch/scdv_general.dll': b'screen'}
        joint.check_patch_sources(engine, files, self.root)
        for name in files:
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'differs'):
                joint.check_patch_sources(engine, {**files, name: b'prior'}, self.root)
        (upstream / 'foreign.dll').touch()
        with self.assertRaisesRegex(ValueError, 'inventory'):
            joint.check_patch_sources(engine, files, self.root)
        engine_pin.write_text('other')
        with self.assertRaisesRegex(ValueError, 'revision'):
            joint.check_patch_sources(engine, files, self.root)

    def test_only_exact_palm_and_patch_paths(self):
        for platform, verifier, approved, extra in [
            ('zodiac', joint.cores.check_zodiac_resources, 'assets/palm/host.js', 'assets/palm/foreign.js'),
            ('wp7', joint.cores.check_wp7_resources, 'assets/patch/scdv_general.dll', 'assets/patch/extra.dll')
        ]:
            art = 'design-concepts/platform-stickers/' + platform + '.webp'
            resources = {'res/drawable-nodpi/sticker_' + platform + '.webp': (joint.catalogue.ROOT / art).read_bytes()}
            staged = {approved: b'original'}
            with self.subTest(platform=platform), archive({**resources, **staged}) as package:
                with self.assertRaises(ValueError):
                    verifier(package)
                verifier(package, staged)
            with archive({**resources, **staged, extra: b'original'}) as package, self.assertRaises(ValueError):
                verifier(package, staged)

    def test_config_requires_public_hosts_and_portable_routes(self):
        root = joint.catalogue.ROOT
        release = joint.portable_matrix.release_gates((root / 'settings.gradle').read_text(),
                                                      (root / 'app/build.gradle').read_text())
        def preview(*args, **kwargs):
            return (build_config(*args, **kwargs) + '\npublic static final boolean JOINT_PREVIEW = true;'
                    '\npublic static final boolean BADA_OSP = true;\npublic static final boolean BADA_MARMALADE = false;'
                    '\npublic static final boolean PSION_SIBO = false;')

        full = preview(extra=release)
        self.assertEqual(joint.check_config(full), 89)
        public = full.replace('JOINT_PREVIEW = true', 'JOINT_PREVIEW = false')
        tester = preview(extra=release | {'PMB887X_PROBE', 'PMB887X_PORTABLE'}).replace(
            'JOINT_PREVIEW = true', 'JOINT_PREVIEW = false')
        ids = joint.configured_ids(public, 'public')
        self.assertEqual(ids, joint.configured_ids(full))
        self.assertEqual(joint.configured_ids(tester, 'tester'), ids | {61})
        self.assertIn('pmb887x/PmbLibrary', joint.provider_classes(ids | {61}))
        for value, candidate in [(public, 'tester'), (tester, 'public'), (full, 'public'), (public, None),
                                 (tester.replace('PMB887X_PORTABLE = true', 'PMB887X_PORTABLE = false'), 'tester')]:
            with self.subTest(candidate=candidate), self.assertRaises(ValueError):
                joint.configured_ids(value, candidate)
        providers = joint.provider_classes(joint.configured_ids(full))
        self.assertEqual(len(providers), 80)
        self.assertTrue({'espboy/EspboyLibrary', 'thumby/ThumbyColorLibrary', 'gp2x/LinuxPhoneLibrary$Harmattan',
                         'exen/ExenLibrary', 'gameking/HartungLibrary', 'pocketpc/GizmondoLibrary'} <= providers)
        self.assertNotIn('pmb887x/PmbLibrary', providers)
        for field, value in [('JOINT_PREVIEW', 'true'), ('BADA_OSP', 'true'),
                             ('BADA_MARMALADE', 'false'), ('PSION_SIBO', 'false')]:
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, field):
                joint.check_config(full.replace(field + ' = ' + value,
                                                field + ' = ' + ('true' if value == 'false' else 'false')))
        for flag in ('BLACKBERRY_PROBE', 'TAMAGOTCHI_PROBE', 'WP7_PORTABLE', 'EXEN_PROBE', 'THUMBY_COLOR_PROBE'):
            with self.subTest(flag=flag), self.assertRaises(ValueError):
                joint.check_config(preview(extra=release, exclude=[flag]))
        with self.assertRaises(ValueError):
            joint.check_config(preview(extra=release | {'PMB887X_PROBE', 'PMB887X_PORTABLE'}))

    def test_provider_routes_allow_shared_implementations_and_reject_missing_cases(self):
        self.assertEqual(joint.provider_classes({1, 6, 7, 34}), {'dingoo/DingooLibrary'})
        source = self.root / 'ExternalLibrary.java'
        case = 'case Handset.SHELF: provider = "io.github.eriark.abyssme.test.Player"; break;\n'
        source.write_text('// ' + case, encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'No package provider'):
            joint.provider_classes({5}, self.root)
        source.write_text(case, encoding='utf-8')
        field = self.root / 'Handset.java'
        field.write_text('final int SHELF = UNKNOWN;', encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'Unresolved'):
            joint.provider_classes({5}, self.root)
        field.write_text('final int SHELF = 5;', encoding='utf-8')
        source.write_text(case + case.replace('Handset.SHELF', '5'), encoding='utf-8')
        with self.assertRaisesRegex(ValueError, 'Duplicate'):
            joint.provider_classes({5}, self.root)


if __name__ == '__main__':
    unittest.main()
