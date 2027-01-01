# SPDX-License-Identifier: GPL-3.0-only
"""Tiny generated source archives only. No local kits, Git checkout export or network."""
from contextlib import redirect_stdout
from hashlib import sha256
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo

import joint_sources as joint

REVISION = '0123456789abcdef' * 2 + '01234567'
README = joint.BETA2 + 'README.txt'
NOTICE = joint.BETA2 + 'coolbar-notices.txt'
BOARD = 'boards/esp/board.c'
HEADER = 'portable/gp32/arm.h'
OLD = b'superseded VM fixture'
PUBLIC = {
    joint.OLD_VM: OLD,
    README: b'Historical Handyplay directions\r\n',
    NOTICE: b'Original notices\r\n',
    BOARD: b'int board(void) { return 1; }',
    'supplements/prior-sources.zip': b'opaque source archive\x00',
}
PORTABLE = {HEADER: b'int cpu(void);', 'portable/gp32/LICENSE': b'fixture license'}
# Future iphone_candidate.select path only. Neither current input requires this crate.
WASI = 'supplements/iphone-16k/cargo/wasi-0.11.1+wasi-snapshot-preview1.crate'
CRATE = b'generated WASI fixture'


def pin(path, count):
    return path.name, sha256(path.read_bytes()).hexdigest(), count


class JointSources(unittest.TestCase):
    def setUp(self):
        folder = TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.platform = self.root / 'platform-sources.zip'
        self.portable = self.root / 'portable-sources.zip'
        self.output = self.root / 'joint-sources.zip'
        joint.kit.write_zip(self.platform, PUBLIC)
        joint.kit.write_zip(self.portable, PORTABLE)
        # Replace only the reviewed data for the tiny fixtures. Exercise real ZIP
        # writing, check_pin, check_paths and the portable source verifier.
        self.replace(joint, 'PLATFORM', pin(self.platform, len(PUBLIC)))
        self.replace(joint, 'PORTABLE', pin(self.portable, len(PORTABLE)))
        self.replace(joint, 'OLD_SHA256', sha256(OLD).hexdigest())
        self.boards = self.replace(joint.kit, 'check_sources', return_value={BOARD: PUBLIC[BOARD]})
        self.replace(joint.cores, 'selections', return_value=['gp32'])
        self.replace(joint.cores.sky, 'FILES',
                     {Path(k).name: sha256(v).hexdigest() for k, v in PORTABLE.items()})

    def replace(self, target, key, *args, **kwargs):
        replacement = patch.object(target, key, *args, **kwargs)
        self.addCleanup(replacement.stop)
        return replacement.start()

    def stage(self, *, verify=False, revision=REVISION):
        with redirect_stdout(StringIO()) as log:
            joint.run(self.platform, self.portable, self.output, revision, verify=verify)
        return log.getvalue()

    def test_exact_round_trip_and_reproducible_order(self):
        receipt = self.stage()
        self.boards.assert_called_once_with(self.platform)
        original = self.output.read_bytes()
        self.assertIn(sha256(original).hexdigest(), receipt)
        self.assertIn('4 platform + 2 portable + 1 correction = 7', receipt)
        self.assertEqual(receipt, self.stage(verify=True))
        expected = {**PUBLIC, **PORTABLE}
        del expected[joint.OLD_VM]
        with ZipFile(self.output) as result:
            self.assertEqual(result.namelist(), sorted([*expected, joint.CORRECTION]))
            for key, data in expected.items():
                self.assertEqual(result.read(key), data)
            note = result.read(joint.CORRECTION).decode()
            for text in (README, 'Handyplay', 'GPL-3.0-only', 'engines/exen/portable/', REVISION,
                         joint.OLD_VM, joint.OLD_SHA256, joint.PLATFORM[1], joint.PORTABLE[1]):
                self.assertIn(text, note)
        self.output = self.root / 'fresh' / 'joint-sources.zip'
        self.stage()
        self.assertEqual(self.output.read_bytes(), original)

    def test_exact_input_names_regular_files_and_pins(self):
        for path, alias in ((self.platform, 'platform-inputs.zip'), (self.portable, 'portable-kit.zip')):
            with self.subTest(alias=alias), self.assertRaisesRegex(ValueError, 'Expected platform-sources'):
                joint.run(path.with_name(alias) if path == self.platform else self.platform,
                          path.with_name(alias) if path == self.portable else self.portable, self.output, REVISION)
            original = path.rename(self.root / alias)
            path.symlink_to(original)
            with self.assertRaisesRegex(ValueError, 'regular file'):
                self.stage()
            path.unlink()
            path.write_bytes(original.read_bytes() + b'changed')
            with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
                self.stage()
            original.replace(path)
        self.assertFalse(self.output.exists())

    def test_future_wasi_round_trip_needs_a_separate_platform_pin(self):
        future = {**PUBLIC, WASI: CRATE}
        self.platform.unlink()
        joint.kit.write_zip(self.platform, future)
        self.replace(joint, 'IPHONE_WASI_SHA256', sha256(CRATE).hexdigest())
        with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
            self.stage()
        self.replace(joint, 'PLATFORM', pin(self.platform, len(future)))
        receipt = self.stage()
        self.assertEqual(receipt, self.stage(verify=True))
        expected = (set(future) | set(PORTABLE) | {joint.CORRECTION}) - {joint.OLD_VM}
        with ZipFile(self.output) as result:
            self.assertEqual(result.namelist(), sorted(expected))
            files = {key: result.read(key) for key in result.namelist()}
        self.assertEqual(files[WASI], CRATE)
        self.output.unlink()
        joint.kit.write_zip(self.output, {**files, WASI: CRATE.upper()})
        with self.assertRaisesRegex(ValueError, 'Cargo.lock SHA-256'):
            self.stage(verify=True)

    def test_wasi_lock_is_independent_of_archive_and_inventory_digests(self):
        self.assertEqual(joint.IPHONE_WASI_SHA256,
                         'ccf3ec651a847eb01de73ccad15eb7d99f80485de043efb2f370cd654f4ea44b')
        # Even a matching outer ZIP pin or expected output hash cannot vouch for this payload.
        self.reject_input(self.platform, {**PUBLIC, WASI: CRATE}, 'Cargo.lock SHA-256')
        joint.kit.write_zip(self.output, {WASI: CRATE})
        with self.assertRaisesRegex(ValueError, 'Cargo.lock SHA-256'):
            joint.verify_output(self.output, {WASI: (len(CRATE), sha256(CRATE).hexdigest())})

    def test_only_the_exact_future_wasi_path_can_contain_plus(self):
        self.replace(joint, 'IPHONE_WASI_SHA256', sha256(CRATE).hexdigest())
        for name in (WASI.upper(), WASI.replace('0.11.1', '0.11.2'), WASI.replace('+', '++'),
                     WASI.replace('cargo/', ''), WASI.replace('iphone-16k', 'other'),
                     WASI + '.bak', WASI + '/child', 'supplements/a+b', 'supplements/a+b/c',
                     'supplements/iphone-16k/cargo/other-1+metadata.crate'):
            with self.subTest(name=name):
                self.reject_input(self.platform, {**PUBLIC, name: CRATE}, 'Unsafe or non-regular')
        self.reject_input(self.portable, {**PORTABLE, WASI: CRATE}, 'Unexpected source path')
        self.reject_input(self.platform, {**PUBLIC, WASI: CRATE, WASI.upper(): CRATE}, 'Duplicate')

    def test_exact_wasi_name_does_not_bypass_zip_metadata_checks(self):
        joint.kit.write_zip(self.output, {WASI: CRATE})
        with ZipFile(self.output) as archive:
            entry = archive.getinfo(WASI)
            for attr, value in (('external_attr', 0o120777 << 16), ('external_attr', entry.external_attr | 0x10),
                                ('flag_bits', 1), ('orig_filename', WASI + '\0hidden')):
                with self.subTest(attr=attr, value=value), patch.object(entry, attr, value):
                    with self.assertRaisesRegex(ValueError, 'Unsafe or non-regular'):
                        joint.check_entries(self.output, archive)

    def test_superseded_vm_and_historical_readme_are_mandatory(self):
        for remove, add, reason in (
                (joint.OLD_VM, {}, 'Missing historical'), (README, {}, 'Missing historical'),
                (None, {joint.OLD_VM: b'other VM'}, 'superseded ExEn'),
                (None, {'supplements/hidden.gz': OLD}, 'duplicate ExEn')):
            files = {k: v for k, v in PUBLIC.items() if k != remove}
            files.update(add)
            with self.subTest(reason=reason, removed=remove):
                self.reject_input(self.platform, files, reason)

    def reject_input(self, path, files, reason, *, count=None):
        field = 'platform' if path == self.platform else 'portable'
        with TemporaryDirectory(dir=self.root) as tmp:
            changed = Path(tmp) / path.name
            joint.kit.write_zip(changed, files)
            fixture = pin(changed, count if count is not None else len(files))
            with patch.object(self, field, changed), patch.object(joint, field.upper(), fixture):
                with self.assertRaisesRegex(ValueError, reason):
                    self.stage()
        self.assertFalse(self.output.exists())

    def test_source_roots_and_existing_validators(self):
        self.reject_input(self.platform, PUBLIC, 'Expected 6 entries', count=6)
        self.reject_input(self.portable, PORTABLE, 'Expected 3 entries', count=3)
        for extra in ('build/exen/lib.so', 'supplements/portable-kit.zip', 'supplements/engine.apk',
                      HEADER, joint.CORRECTION):
            with self.subTest(extra=extra):
                self.reject_input(self.platform, {**PUBLIC, extra: b'other'}, 'Unexpected source path')
        self.reject_input(self.platform, {**PUBLIC, 'boards/esp/extra.h': b'other'}, 'inventory')
        self.reject_input(self.portable, {**PORTABLE, 'rp2040/guest.rom': b'other'}, 'Unexpected source path')
        self.reject_input(self.portable, {**PORTABLE, HEADER: b'other'}, 'unexpected source')
        self.reject_input(self.portable, {**PORTABLE, 'portable/gp32/extra.h': b'new'}, 'extra source paths')

    def test_unsafe_names_links_and_collisions(self):
        for name in ('../escape', '/root', 'supplements/a\\b', 'supplements/a:stream', 'supplements/./b',
                     'supplements//b', 'supplements/DIR.', 'supplements/aux.txt', NOTICE.upper(),
                     README + '/child', 'supplements/empty/'):
            with self.subTest(name=name):
                self.reject_input(self.platform, {**PUBLIC, name: b'other'}, '[Aa]rchive|ZIP member')
        with ZipFile(self.platform, 'a') as archive, self.assertWarns(UserWarning):
            archive.writestr(joint.OLD_VM, OLD)
        with patch.object(joint, 'PLATFORM', pin(self.platform, len(PUBLIC) + 1)):
            with self.assertRaisesRegex(ValueError, 'Duplicate'):
                self.stage()
        for mode in (0o120777, 0o010644, 0o040755):
            self.platform.unlink()
            joint.kit.write_zip(self.platform, PUBLIC)
            with ZipFile(self.platform, 'a') as archive:
                info = ZipInfo('supplements/special')
                info.external_attr = mode << 16
                archive.writestr(info, b'target')
            with self.subTest(mode=mode), patch.object(joint, 'PLATFORM', pin(self.platform, len(PUBLIC) + 1)):
                with self.assertRaisesRegex(ValueError, 'linked|non-regular'):
                    self.stage()
        self.assertFalse(self.output.exists())

    def test_verify_missing_extra_renamed_changed_or_reintroduced_member(self):
        self.stage()
        with self.assertRaisesRegex(ValueError, joint.CORRECTION):
            self.stage(verify=True, revision='a' * 40)
        with ZipFile(self.output) as result:
            prior = {key: result.read(key) for key in result.namelist()}
        for remove, add in ((NOTICE, {}), (None, {joint.OLD_VM: OLD}), (None, {'new': b'extra'}),
                            (None, {WASI: CRATE}),
                            (HEADER, {'portable/gp32/other.h': PORTABLE[HEADER]}),
                            (None, {README: PUBLIC[README].upper()}), (None, {joint.CORRECTION: b'changed'})):
            files = {k: v for k, v in prior.items() if k != remove}
            self.output.unlink()
            joint.kit.write_zip(self.output, {**files, **add})
            with self.subTest(removed=remove, added=list(add)), self.assertRaisesRegex(ValueError, 'Joint source'):
                self.stage(verify=True)

    def test_fresh_destination_and_failed_verification(self):
        for rev in ('HEAD', '0' * 40, REVISION + '\nextra'):
            with self.assertRaisesRegex(ValueError, 'Git revision'):
                self.stage(revision=rev)
        with patch.object(joint, 'verify_output', side_effect=ValueError('failed readback')):
            with self.assertRaisesRegex(ValueError, 'failed readback'):
                self.stage()
        self.assertEqual(set(self.root.iterdir()), {self.platform, self.portable})
        self.output.symlink_to(self.root / 'missing')
        with self.assertRaisesRegex(ValueError, 'new output'):
            self.stage()
        self.output.unlink()
        self.output.write_bytes(b'prior result')
        with self.assertRaisesRegex(ValueError, 'new output'):
            self.stage()
        self.assertEqual(self.output.read_bytes(), b'prior result')


if __name__ == '__main__':
    unittest.main()
