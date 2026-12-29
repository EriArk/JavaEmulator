# SPDX-License-Identifier: GPL-3.0-only
"""Offline tests for consolidating historical release layers into a platform pair."""
from contextlib import ExitStack, redirect_stdout
from hashlib import sha256
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo

import prepare_platform as prepare
from prepare_platform import kit, platform


BASE = 'z-inputs.zip'
UPDATE = 'a-inputs.zip'
COLOR = 'AbyssME-0.9.0-beta.2-platform-sources.zip'
REFERENCE = 'AbyssME-1.0.0-rc.11.apk'  # A synthetic ZIP with the dispatch name only.
EXEN = 'lib/arm64-v8a/libabyssexen.so'
STAGED_EXEN = 'build/exen/jniLibs/arm64-v8a/libabyssexen.so'
PICO = 'build/picopad/assets/picopad/pico-vm.js'
OVERLAY = 'build/zune/assets/runtime'


def write_zip(path, files):
    with ZipFile(path, 'w') as archive:
        for name, data in files.items():
            archive.writestr(name, data)


def checksum(path):
    return f'{sha256(path.read_bytes()).hexdigest()}  {path.name}\n'


class PlatformPrepareTest(unittest.TestCase):
    def setUp(self):
        stack = ExitStack()
        self.addCleanup(stack.close)
        self.root = Path(stack.enter_context(TemporaryDirectory()))
        self.out = self.root / 'pair'
        self.names = [line.split()[1] for line in prepare.LOCK.read_text().splitlines()]
        self.lock = self.root / 'archives.sha256'
        stack.enter_context(patch.object(prepare, 'LOCK', self.lock))
        stack.enter_context(redirect_stdout(StringIO()))

    def test_every_locked_archive_required_once_with_matching_digest(self):
        other = self.root / 'other'
        other.mkdir()
        self.assertTrue(self.names)
        self.assertEqual(len(self.names), len(set(self.names)))
        paths = []
        for i, name in enumerate(self.names):
            self.assertEqual(Path(name).name, name)
            path = (other if i % 2 else self.root) / name
            write_zip(path, {'marker': name})
            paths.append(path)
        self.lock.write_text(''.join(map(checksum, paths)))
        directories = [other, self.root]
        self.assertEqual(prepare.archives(directories), paths)
        for path in paths:
            with self.subTest(archive=path.name):
                data = path.read_bytes()
                path.unlink()
                with self.assertRaisesRegex(ValueError, 'exactly one'):
                    prepare.prepare(directories, self.root, self.out)
                path.write_bytes(data + b'changed')
                with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch'):
                    prepare.prepare(directories, self.root, self.out)
                path.write_bytes(data)
                duplicate = (other if path.parent == self.root else self.root) / path.name
                duplicate.write_bytes(data)
                with self.assertRaisesRegex(ValueError, 'exactly one'):
                    prepare.prepare(directories, self.root, self.out)
                duplicate.unlink()
                self.assertFalse(self.out.exists())

    def test_duplicate_pin_or_remapped_destination_is_ambiguous(self):
        layer = self.root / BASE
        write_zip(layer, {PICO: b'one', 'engines/picopad/assets/picopad/pico-vm.js': b'two'})
        self.lock.write_text(checksum(layer) * 2)
        with self.assertRaisesRegex(ValueError, 'Duplicate or unsafe archive pin'):
            prepare.archives([self.root])
        self.lock.write_text(checksum(layer))
        with self.assertRaisesRegex(ValueError, 'Duplicate destination'):
            prepare.prepare([self.root], self.root, self.out)
        self.assertFalse(self.out.exists())

    def prepare_pair(self, layers):
        for name, files in layers.items():
            write_zip(self.root / name, files)
        self.lock.write_text(''.join(checksum(self.root / name) for name in layers))
        prepare.prepare([self.root], self.root, self.out)

    def test_merge_and_refuse_overwrite(self):
        boards = {f'build/{name}/assets/core': b'new' for name in
                  ('espboy', 'thumby', 'thumby-color', 'rp2040-boot')}
        notice = kit.runtime.TIMEOUT_NOTICE
        sources = {'boards/esp/core.c': b'new', 'board-support/color/file.c': b'new',
                   'board-support/' + notice: kit.runtime.common_scripts()[notice]}
        write_zip(self.root / 'board-inputs.zip', {**boards, OVERLAY: b'unselected'})
        stages = {'/'.join(key.split('/')[1:3]) for key in boards}
        remaining = platform.REQUIRED - stages - {'picopad/assets', 'gnex/assets', 'exen/jniLibs'}
        base = {f'build/{stage}/fixture': b'keep' for stage in remaining}
        layers = {
            BASE: {**base, OVERLAY: b'old', STAGED_EXEN: b'old',
                   'engines/picopad/assets/picopad/pico-vm.js': b'pico',
                   **{name + '.obsolete': b'old' for name in boards}},
            UPDATE: {OVERLAY: b'updated', 'build/thumby-color/assets/core': b'old'},
            'mixed-gnex.zip': {'build/gnex/assets/player': b'player', 'src/worker.js': b'worker'},
            COLOR: {'other/source.c': b'keep', **{name + '-1.zip': b'old' for name in
                    ('FastNoiseLite', 'bm8563', 'cglm', 'micropython', 'tiny-game-engine')}},
            'other-sources.zip': {'nested/source.c': b'original'},
            REFERENCE: {EXEN: b'fixed', 'lib/arm64-v8a/other.so': b'ignore', 'assets/file': b'ignore'},
        }
        # Substitute only the large content fixtures. Keep ZIP selection, path and stage checks.
        with ExitStack() as stack:
            for module, check in ((kit, 'check_module'), (kit.runtime, 'validate_sources'),
                                  (kit.support, 'validate'), (kit.original, 'verify_sources')):
                stack.enter_context(patch.object(module, check))
            stack.enter_context(patch.object(prepare, 'EXEN_SHA256', sha256(b'fixed').hexdigest()))
            pins = {PICO: sha256(b'pico').hexdigest()}
            stack.enter_context(patch.object(platform, 'PICOPAD', pins))
            archive = self.root / 'board-sources.zip'
            write_zip(archive, {**sources, 'board-support/' + notice: b'stale'})
            with self.assertRaisesRegex(ValueError, 'Missing or changed board-support/'):
                self.prepare_pair(layers)
            self.assertFalse(self.out.exists())
            write_zip(archive, {**sources, 'extra': b'unselected'})
            self.prepare_pair(layers)
            with self.assertRaisesRegex(ValueError, 'new destination'):
                prepare.prepare([self.root], self.root, self.out)
            pins[PICO] = sha256(b'other').hexdigest()
            failed = self.root / 'failed'
            with self.assertRaisesRegex(ValueError, 'Unexpected PicoPad'):
                prepare.prepare([self.root], self.root, failed)
            self.assertFalse(failed.exists())

        inputs = self.out / 'platform-inputs.zip'
        code = self.out / 'platform-sources.zip'
        self.assertEqual(kit.runtime.read_zip(inputs, ''), {
            **base, **boards, OVERLAY: b'updated', STAGED_EXEN: b'fixed', PICO: b'pico',
            'build/gnex/assets/player': b'player'})
        self.assertEqual(kit.runtime.read_zip(code, ''), {
            **sources, 'supplements/mixed-gnex/src/worker.js': b'worker',
            f'supplements/{Path(COLOR).stem}/other/source.c': b'keep',
            'supplements/other-sources.zip': (self.root / 'other-sources.zip').read_bytes()})
        self.assertEqual((self.out / 'SHA256SUMS').read_text(), checksum(inputs) + checksum(code))

    def test_exen_requires_both_libraries_and_inner_digest(self):
        for base, reference, error in (
            ({}, {EXEN: b'fixed'}, 'Missing ExEn'),
            ({STAGED_EXEN: b'old'}, {'lib/x86/libabyssexen.so': b'fixed'}, 'Missing ExEn'),
            ({STAGED_EXEN: b'old'}, {EXEN: b'changed'}, 'Unexpected ExEn'),
        ):
            with self.subTest(error=error, base=base):
                with self.assertRaisesRegex(ValueError, error):
                    self.prepare_pair({BASE: base, REFERENCE: reference})
                self.assertFalse(self.out.exists())

    def test_reject_unsafe_members_before_merging(self):
        link = ZipInfo('build/zune/assets/link')
        link.external_attr = 0o120777 << 16
        for name, files in ((BASE, {link: b'bad'}), (BASE, {'build/espboy/../escape': b'bad'}),
                            (COLOR, {'/absolute': b'bad'}), ('mixed-gnex.zip', {'src/../escape': b'bad'}),
                            (REFERENCE, {EXEN: b'one', EXEN.upper(): b'two'})):
            with self.subTest(archive=name, files=files):
                with self.assertRaisesRegex(ValueError, 'Unsafe archive path|Duplicate or linked'):
                    self.prepare_pair({name: files})
                self.assertFalse(self.out.exists())


if __name__ == '__main__':
    unittest.main()
