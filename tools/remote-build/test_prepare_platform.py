# SPDX-License-Identifier: GPL-3.0-only
"""Offline tests for consolidating historical release layers into a platform pair."""
from contextlib import ExitStack, redirect_stderr, redirect_stdout
from hashlib import sha256
from io import StringIO
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo

import prepare_platform as prepare
from prepare_platform import kit, platform
if sys.version_info >= (3, 11):
    import iphone_candidate as iphone
    from iphone_candidate import cargo_cache, check, offline
    from test_verify_platform import elf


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


def digest(data):
    return sha256(data).hexdigest()


@unittest.skipUnless(sys.version_info >= (3, 11), 'The optional Cargo archive reader needs Python 3.11')
class IphoneCandidateTest(unittest.TestCase):
    """Tiny generated layers for the opt-in iPhone source and input pair."""

    def setUp(self):
        stack = ExitStack()
        self.addCleanup(stack.close)
        stack.enter_context(redirect_stdout(StringIO()))
        self.root = Path(stack.enter_context(TemporaryDirectory()))
        self.out = self.root / 'pair'
        self.stage, self.src, self.boost, self.cargo = self.args = [
            self.root / name for name in ('candidate', 'checkout', 'boost.zip', 'cache')]
        runtime = kit.runtime

        def replace(module, name, *args, **kwargs):
            return stack.enter_context(patch.object(module, name, *args, **kwargs))

        old = {check.SDL: b'old SDL', check.CORE: elf(), check.OPTIONS: b'old options\n',
               'assets/licenses/iphone/SDL.txt': b'SDL', 'assets/licenses/iphone/MPL-2.0.txt': b'MPL',
               'assets/licenses/iphone/COPYING.txt': b'distribution',
               'sdl-java/org/Example.java': b'Java', 'assets/fonts/NOTICE': b'notice'}
        self.old = {check.PREFIX + k: v for k, v in old.items()}
        self.new = {**old, check.SDL: b'new SDL', check.CORE: elf(flags=6),
                    check.OPTIONS: old[check.OPTIONS] + b'\n# Games that poll contact state once per displayed frame.\n'
                                   b'com.gameloft.UNOFree: --frame-sampled-touch\n'}
        runtime.write_files(self.stage, self.new)
        replace(offline, 'RESOURCES', runtime.digest({k: v for k, v in old.items()
                                                     if k not in (check.SDL, check.CORE)}))
        replace(offline.prepare, 'check_java')
        self.real_sdl = offline.prepare.check_sdl
        self.sdl = replace(offline.prepare, 'check_sdl')
        self.core = replace(check, 'check_core')

        # The last historical layer has the old core, the other files come from the first.
        supplement = self.root / offline.SUPPLEMENT
        write_zip(supplement, {'touchHLE/gnu-guest-source/marker': b'guest sources'})
        write_zip(self.root / BASE, {**self.old, check.PREFIX + check.CORE: elf(flags=7), OVERLAY: b'keep'})
        write_zip(self.root / UPDATE, {check.PREFIX + check.CORE: old[check.CORE]})
        lock = self.root / 'platform-archives.sha256'
        lock.write_text(''.join(map(checksum, [self.root / BASE, supplement, self.root / UPDATE])))
        replace(prepare, 'LOCK', lock)
        replace(offline, 'BUILDER', self.root)
        replace(kit, 'check_inputs', return_value={})
        replace(kit, 'check_sources', return_value={'boards/test.c': b'keep'})
        replace(platform, 'REQUIRED', {'iphone/assets', 'iphone/jniLibs', 'iphone/sdl-java', 'zune/assets'})
        replace(platform, 'PICOPAD', {})

        templates = {k: k.encode() for k in offline.TEMPLATES}
        replace(offline, 'TEMPLATES', {k: digest(v) for k, v in templates.items()})
        self.crate = 'sample-1.0.0.crate'
        runtime.write_files(self.cargo, {self.crate: b'crate', cargo_cache.SDL: b'fork', 'private': b'omit'})
        replace(cargo_cache, 'SDL_SHA256', digest(b'fork'))
        cargo_lock = (f'[[package]]\nname="sample"\nversion="1.0.0"\nsource="{cargo_cache.REGISTRY}"\n'
                      f'checksum="{digest(b"crate")}"\n').encode()
        source = {**templates, 'LICENSE': b'MPL', 'vendor/SDL/LICENSE.txt': b'SDL', 'Cargo.lock': cargo_lock,
                  offline.JAVA + '/Example.java': b'Java', check.OUTPUTS[check.OPTIONS]: self.new[check.OPTIONS]}
        self.source_files = source
        runtime.write_files(self.src, source)
        runtime.write_files(self.src, {check.OUTPUTS[k]: self.new[k] for k in (check.SDL, check.CORE)})
        replace(iphone, 'CHECKOUT_SHA256', runtime.digest(source))
        pins = self.root / 'cargo-inputs.sha256'
        pins.write_text(checksum(self.src / 'Cargo.lock'))
        replace(cargo_cache, 'PINS', pins)
        self.boost.write_bytes(b'headers')
        component = {'path': 'src/external/ext-boost', 'archive': 'boost.zip', 'sha256': digest(b'headers')}
        runtime.write_files(self.root, {'engines/symbian/source-lock.json':
                                        json.dumps({'components': [component]}).encode()})
        recipe = {name: name.encode() for name in iphone.RECIPE}
        runtime.write_files(self.root, recipe)
        replace(iphone, 'ROOT', self.root)
        replace(iphone, 'RECIPE_SHA256', runtime.digest(recipe))

    def build(self, bundle=None):
        prepare.prepare([self.root], self.root, self.out, iphone_candidate=self.args, iphone_credits=bundle)

    def credit_fixture(self, checkout=None, bundle=None, bindings=None):
        """Use inert bytes in unit tests. A local check can supply independent reference bytes."""
        import bindings_notices
        import credits
        self.credit_recipe = {k: (platform.ROOT / k).read_bytes() for k in iphone.CREDIT_RECIPE}
        pin_file = 'tools/iphone-probe/notice-inputs.sha256'
        if checkout is None:
            originals = {'vendor/SDL/src/video/yuv2rgb/LICENSE': b'one\r\n\r\n',
                         'vendor/openal-soft/BSD-3Clause': b'two \xc2\xa9\nend'}
            self.credit_recipe[pin_file] = ''.join(
                f'{digest(data)}  source/{name}\n' for name, data in originals.items()).encode()
            self.enterContext(patch.dict(iphone.CREDIT_RECIPE, {pin_file: digest(self.credit_recipe[pin_file])}))
            bindings = {'Khronos-GL-registry.txt': b'registry\r\n', 'gl-rs-2015.txt': b'first\n',
                        'gl-rs-2015-2016.txt': b'second \n'}
            self.extract = self.enterContext(patch.object(bindings_notices, 'originals', return_value=bindings))
        else:
            originals = {name: (checkout / name).read_bytes() for name in credits.CREDITS}
        self.additions = {credits.PREFIX + credits.CREDITS[k]: v for k, v in originals.items()}
        self.additions.update({credits.PREFIX + k: v for k, v in bindings.items()})
        if checkout is None:
            self.enterContext(patch.dict(iphone.CREDIT_INPUTS, {k: digest(v) for k, v in self.additions.items()}))
        kit.runtime.write_files(self.root, self.credit_recipe)
        self.enterContext(patch.object(credits, 'PINS', self.root / pin_file))
        kit.runtime.write_files(self.src, originals)
        tree = kit.runtime.digest({**self.source_files, **originals})
        self.enterContext(patch.object(iphone, 'CHECKOUT_SHA256', tree))
        supplement = self.root / offline.SUPPLEMENT
        with ZipFile(supplement, 'a') as archive:
            for name, data in originals.items():
                archive.writestr('touchHLE/' + name, data)
        prepare.LOCK.write_text(''.join(map(checksum, [self.root / BASE, supplement, self.root / UPDATE])))
        self.bundle = bundle if bundle is not None else self.root / 'build' / 'credits'
        if bundle is None:
            # Use the fixture's ignored build directory even when TMPDIR is outside the repo.
            with patch.object(credits, 'ROOT', self.root):
                credits.create(self.src, self.bundle)

    def test_credits_require_candidate_before_archive_access(self):
        with patch.object(prepare, 'archives') as archives, redirect_stderr(StringIO()) as error:
            with self.assertRaises(SystemExit) as raised:
                prepare.main(['--archives', 'unused', '--boards', 'unused',
                              '--iphone-credits', 'unused', str(self.out)])
        self.assertEqual(raised.exception.code, 2)
        self.assertIn('--iphone-credits requires --iphone-candidate', error.getvalue())
        archives.assert_not_called()
        self.assertFalse(self.out.exists())

    def test_credit_pair(self):
        self.credit_fixture()
        self.check_credit_pair()
        self.extract.assert_called_once_with(self.src, self.cargo)

    def premerged_fixture(self):
        self.pair = self.root / 'reviewed'
        self.pair.mkdir()
        self.data = self.pair / 'platform-inputs.zip'
        self.code = self.pair / 'platform-sources.zip'
        write_zip(self.data, {**self.old, OVERLAY: b'keep\x00\xff'})
        write_zip(self.code, {iphone.BASE: (self.root / offline.SUPPLEMENT).read_bytes(),
                              'boards/test.c': b'board', 'supplements/other.zip': b'\xff\x00other'})

    def pair_pins(self):
        return self.pair, digest(self.data.read_bytes()), digest(self.code.read_bytes())

    def select_premerged(self, pins=None):
        prepare.prepare(None, None, self.out, premerged=pins or self.pair_pins(), iphone_candidate=self.args)

    def test_premerged_matches_layer_selection_without_credits(self):
        original = self.root / 'original'
        prepare.prepare([self.root], self.root, original)
        self.build()
        replay = self.root / 'replay'
        names = ('platform-inputs.zip', 'platform-sources.zip')
        pins = (original, *(digest((original / name).read_bytes()) for name in names))
        prepare.prepare(None, None, replay, premerged=pins, iphone_candidate=self.args)
        for name in names:
            self.assertEqual(kit.runtime.read_zip(replay / name, ''), kit.runtime.read_zip(self.out / name, ''))

    def test_premerged_candidate_preserves_other_members_and_checks_written_pair(self):
        self.credit_fixture()
        self.premerged_fixture()
        before = kit.runtime.read_tree(self.pair)
        with patch.object(prepare, 'archives', side_effect=AssertionError), \
                patch.object(prepare, 'layers', side_effect=AssertionError):
            prepare.main(['--premerged', *map(str, self.pair_pins()), '--iphone-candidate', *map(str, self.args),
                          '--iphone-credits', str(self.bundle), str(self.out)])
        self.assertEqual(kit.runtime.read_tree(self.pair), before)
        self.sdl.assert_called_once()
        self.core.assert_called_once()
        self.extract.assert_called_once_with(self.src, self.cargo)
        kit.check_inputs.assert_called_once()
        kit.check_sources.assert_called_once()
        data, code = self.out / self.data.name, self.out / self.code.name
        inputs = kit.runtime.read_zip(data, '')
        selected = {check.PREFIX + k: v for k, v in self.new.items()}
        self.assertEqual(inputs, {**selected, **self.additions, OVERLAY: b'keep\x00\xff'})
        sources = kit.runtime.read_zip(code, '')
        self.assertEqual({k: v for k, v in sources.items() if not k.startswith(iphone.PREFIX)},
                         kit.runtime.read_zip(self.code, ''))
        review = json.loads(sources[iphone.REPORT])
        self.assertEqual(review['platform_inputs_sha256'], digest(data.read_bytes()))
        self.assertEqual(review['inputs'], {k: digest(v) for k, v in {**selected, **self.additions}.items()})
        self.assertEqual((self.out / 'SHA256SUMS').read_text(), checksum(data) + checksum(code))
        with self.assertRaisesRegex(ValueError, 'new destination'):
            self.select_premerged()

    def test_premerged_requires_both_pins_and_exclusive_candidate_mode(self):
        base = ['--premerged', 'dir', 'a' * 64, 'b' * 64]
        candidate = ['--iphone-candidate', *map(str, self.args)]
        for args in (base, base[:-1] + candidate, base + candidate + ['--boards', 'dir'],
                     base + candidate + ['--archives', 'dir'], ['--archives', 'dir']):
            with self.subTest(args=args), patch.object(prepare, 'premerged_pair') as load, \
                    redirect_stderr(StringIO()), self.assertRaises(SystemExit) as error:
                prepare.main([*args, str(self.out)])
            self.assertEqual(error.exception.code, 2)
            load.assert_not_called()
        self.assertFalse(self.out.exists())

    def test_premerged_missing_linked_or_changed_archive_fails_before_selection(self):
        self.premerged_fixture()
        pins = self.pair_pins()
        for path in (self.data, self.code):
            saved = path.rename(self.root / path.name)
            for state in ('missing', 'link', 'changed'):
                if state == 'link':
                    path.symlink_to(saved)
                elif state == 'changed':
                    path.unlink()
                    path.write_bytes(saved.read_bytes() + b'changed')
                with self.subTest(path=path.name, state=state), self.assertRaisesRegex(ValueError, path.name):
                    self.select_premerged(pins)
                self.assertFalse(self.out.exists())
            saved.replace(path)
        self.sdl.assert_not_called()

    def test_premerged_rejects_unsafe_members_in_either_zip(self):
        self.premerged_fixture()
        for path, existing in ((self.data, OVERLAY), (self.code, 'boards/test.c')):
            files = kit.runtime.read_zip(path, '')
            special = ZipInfo(existing + '.fifo')
            special.external_attr = 0o010644 << 16
            for name in (existing.upper(), '../escape', 'C:/path', special):
                write_zip(path, {**files, name: b'bad'})
                with self.subTest(path=path.name, name=name), self.assertRaises(ValueError):
                    self.select_premerged()
                self.assertFalse(self.out.exists())
            write_zip(path, files)
        self.sdl.assert_not_called()

    def test_premerged_requires_original_source_supplement_only(self):
        self.premerged_fixture()
        files = kit.runtime.read_zip(self.code, '')
        for name in (iphone.REPORT, iphone.PREFIX.upper() + 'old', iphone.PREFIX.rstrip('/')):
            write_zip(self.code, {**files, name: b'old'})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'already contains'):
                self.select_premerged()
        write_zip(self.code, {'boards/test.c': b'no base'})
        with self.assertRaisesRegex(ValueError, 'Missing Beta 1'):
            self.select_premerged()
        self.sdl.assert_not_called()
        # Whole-ZIP pins do not replace the selector's independent nested source pin.
        write_zip(self.code, {**files, iphone.BASE: b'changed'})
        with self.assertRaisesRegex(ValueError, 'Changed iPhone member'):
            self.select_premerged()
        self.sdl.assert_called_once()
        self.assertFalse(self.out.exists())

    def check_credit_pair(self):
        baseline = self.root / 'without-credits'
        prepare.prepare([self.root], self.root, baseline, iphone_candidate=self.args)
        before = kit.runtime.read_tree(self.stage)
        bundle = kit.runtime.read_tree(self.bundle)
        self.assertEqual(set(bundle), {'SDL-yuv2rgb.txt', 'OpenAL-Soft-BSD-3Clause.txt'})
        prepare.main(['--archives', str(self.root), '--boards', str(self.root),
                      '--iphone-candidate', *map(str, self.args), '--iphone-credits', str(self.bundle),
                      str(self.out)])
        self.assertEqual(kit.runtime.read_tree(self.stage), before)
        self.assertEqual(kit.runtime.read_tree(self.bundle), bundle)
        data = self.out / 'platform-inputs.zip'
        code = self.out / 'platform-sources.zip'
        old_inputs = kit.runtime.read_zip(baseline / data.name, '')
        old_sources = kit.runtime.read_zip(baseline / code.name, '')
        old_review = json.loads(old_sources.pop(iphone.REPORT))
        self.assertTrue(self.additions.keys().isdisjoint(old_inputs))
        self.assertEqual(kit.runtime.read_zip(data, ''), {**old_inputs, **self.additions})
        sources = kit.runtime.read_zip(code, '')
        review = json.loads(sources.pop(iphone.REPORT))
        extra = {iphone.PREFIX + k: v for k, v in self.credit_recipe.items()}
        self.assertTrue(extra.keys().isdisjoint(old_sources))
        self.assertEqual(sources, {**old_sources, **extra})
        old_review['inputs'].update(iphone.CREDIT_INPUTS)
        old_review['sources'].update({iphone.PREFIX + k: v for k, v in iphone.CREDIT_RECIPE.items()})
        old_review['platform_inputs_sha256'] = digest(data.read_bytes())
        self.assertEqual(review, old_review)
        self.assertEqual((self.out / 'SHA256SUMS').read_text(), checksum(data) + checksum(code))

    def test_credits_cannot_bypass_stage_or_replace_a_layer(self):
        import credits
        self.credit_fixture()
        name = next(iter(self.additions))
        path = self.stage / name.removeprefix(check.PREFIX)
        path.write_bytes(self.additions[name])
        with patch.object(credits, 'verified_inputs') as reader:
            with self.assertRaisesRegex(ValueError, 'Unexpected iPhone stage file'):
                self.build(self.bundle)
            path.unlink()
            self.core.side_effect = ValueError('native rejection')
            with self.assertRaisesRegex(ValueError, 'native rejection'):
                self.build(self.bundle)
            self.core.side_effect = None
            reader.assert_not_called()
            self.extract.assert_not_called()

        layers = prepare.layers
        def collide(*args):
            inputs, sources = layers(*args)
            inputs[name.upper()] = b'occupied'
            return inputs, sources
        for name in self.additions:
            with self.subTest(name=name), patch.object(prepare, 'layers', collide):
                with self.assertRaisesRegex(ValueError, 'replace'):
                    self.build(self.bundle)
        self.assertFalse(self.out.exists())

    def test_changed_credit_inputs_or_recipe(self):
        import credits
        self.credit_fixture()
        for name in [*(self.root / k for k in self.credit_recipe),
                     *(self.bundle / name for name in credits.CREDITS.values())]:
            with self.subTest(file=name):
                original = name.read_bytes()
                name.write_bytes(original + b'\n')
                with self.assertRaisesRegex(ValueError, 'SHA-256 mismatch|Changed iPhone credit'):
                    self.build(self.bundle)
                name.unlink()
                with self.assertRaises((ValueError, FileNotFoundError)):
                    self.build(self.bundle)
                name.write_bytes(original)
                self.assertFalse(self.out.exists())
        extra = credits.verified_inputs(self.src, self.bundle)
        extra[credits.PREFIX + 'extra.txt'] = b'other'
        with patch.object(credits, 'verified_inputs', return_value=extra):
            with self.assertRaisesRegex(ValueError, 'Unexpected iPhone credit'):
                self.build(self.bundle)
        self.assertFalse(self.out.exists())

    def test_binding_credits_must_come_from_the_extractor_and_match_all_pins(self):
        self.credit_fixture()
        expected = self.extract.return_value
        name = 'Khronos-GL-registry.txt'
        supplied = self.bundle / name
        supplied.write_bytes(expected[name])
        with self.assertRaisesRegex(ValueError, 'credit bundle inventory'):
            self.build(self.bundle)
        self.extract.assert_not_called()
        supplied.unlink()
        for error, result in (
                ('missing', {k: v for k, v in expected.items() if k != name}),
                ('changed', {**expected, name: expected[name].replace(b'\r\n', b'\n')}),
                ('extra', {**expected, 'other.txt': b'extra'}),
                ('collision', {**expected, 'SDL-yuv2rgb.txt': (self.bundle / 'SDL-yuv2rgb.txt').read_bytes()})):
            with self.subTest(error=error):
                self.extract.return_value = result
                with self.assertRaisesRegex(ValueError, 'Unexpected iPhone credit|replace'):
                    self.build(self.bundle)
                self.assertFalse(self.out.exists())

    def test_written_credit_members_checked_before_promotion(self):
        self.credit_fixture()
        write = prepare.write
        for key in [*self.additions, *(iphone.PREFIX + name for name in self.credit_recipe)]:
            for omit in (True, False):
                def tamper(path, files):
                    if key in files:
                        files = dict(files)
                        if omit:
                            del files[key]
                        else:
                            files[key] += b'\n'
                    return write(path, files)
                with self.subTest(key=key, omit=omit), patch.object(prepare, 'write', tamper):
                    with self.assertRaisesRegex(ValueError, 'Missing iPhone member|Changed iPhone member'):
                        self.build(self.bundle)
                    self.assertFalse(self.out.exists())

    def test_separate_pair_after_last_overlay_and_exact_source_inventory(self):
        original = self.root / 'original'
        prepare.prepare([self.root], self.root, original)
        before = kit.runtime.read_tree(original)
        self.assertEqual(kit.runtime.read_zip(original / 'platform-inputs.zip', ''),
                         {**self.old, OVERLAY: b'keep'})
        self.sdl.assert_not_called()
        self.build()
        self.sdl.assert_called_once()
        self.core.assert_called_once()
        self.assertEqual(kit.runtime.read_tree(original), before)
        data = self.out / 'platform-inputs.zip'
        code = self.out / 'platform-sources.zip'
        inputs = kit.runtime.read_zip(data, '')
        selected = {check.PREFIX + name: value for name, value in self.new.items()}
        self.assertEqual(inputs, {**selected, OVERLAY: b'keep'})
        sources = kit.runtime.read_zip(code, '')
        report = json.loads(sources.pop(iphone.REPORT))
        self.assertEqual(report['platform_inputs_sha256'], digest(data.read_bytes()))
        self.assertEqual(report['inputs'], {k: digest(v) for k, v in selected.items()})
        self.assertEqual(report['checkout_sha256'], iphone.CHECKOUT_SHA256)
        self.assertEqual(sources.pop('boards/test.c'), b'keep')
        self.assertEqual(sources[iphone.BASE], (self.root / offline.SUPPLEMENT).read_bytes())
        self.assertEqual(report['sources'], {k: digest(v) for k, v in sources.items()})
        extras = [*iphone.RECIPE, 'boost.zip', 'cargo/' + self.crate, 'cargo/' + cargo_cache.SDL,
                  *('templates/' + name for name in offline.TEMPLATES)]
        self.assertEqual(set(sources), {iphone.BASE, *(iphone.PREFIX + name for name in extras)})
        self.assertEqual((self.out / 'SHA256SUMS').read_text(), checksum(data) + checksum(code))
        with self.assertRaisesRegex(ValueError, 'new destination'):
            prepare.prepare([self.root], self.root, original, iphone_candidate=self.args)

    def test_partial_stale_and_mixed_candidates_are_rejected(self):
        for name, value in [('assets/fonts/NOTICE', None), ('sdl-java/org/Example.java', b'changed'),
                            ('assets/licenses/iphone/SDL.txt', b'other'), ('extra', b'unreviewed'),
                            *[(k, self.old[check.PREFIX + k]) for k in check.OUTPUTS],
                            (check.SDL, b'other build')]:
            with self.subTest(name=name, value=value):
                path = self.stage / name
                if value is None:
                    path.unlink()
                else:
                    path.write_bytes(value)
                with self.assertRaises(ValueError):
                    self.build()
                self.assertFalse(self.out.exists())
                if name in self.new:
                    path.write_bytes(self.new[name])
                else:
                    path.unlink()
        path = self.stage / check.SDL
        path.unlink()
        path.symlink_to(self.src / check.OUTPUTS[check.SDL])
        with self.assertRaisesRegex(ValueError, 'Unexpected iPhone stage entry'):
            self.build()
        self.assertFalse(self.out.exists())

    def test_failed_native_validation_never_promotes_a_pair(self):
        for data in (elf(4096, flags=6), elf() + b'padding'):
            (self.stage / check.CORE).write_bytes(data)
            (self.src / check.OUTPUTS[check.CORE]).write_bytes(data)
            with self.assertRaisesRegex(ValueError, '16 KiB'):
                self.build()
            self.assertFalse(self.out.exists())
        (self.stage / check.CORE).write_bytes(self.new[check.CORE])
        (self.src / check.OUTPUTS[check.CORE]).write_bytes(self.new[check.CORE])
        self.sdl.side_effect = self.real_sdl
        header = ('Class: ELF64 little endian\nMachine: AArch64\nType: DYN\n'
                  '(SONAME) [libSDL2.so]\n LOAD 0 0 0x1000\n')
        with patch.object(offline.prepare, 'readelf', return_value=header):
            with self.assertRaisesRegex(ValueError, 'SDL load segment'):
                self.build()
            self.assertFalse(self.out.exists())
        self.sdl.side_effect = None
        self.core.side_effect = ValueError('native rejection')
        with self.assertRaisesRegex(ValueError, 'native rejection'):
            self.build()
        self.assertFalse(self.out.exists())

    def test_source_drift_or_omission_blocks_both_archives(self):
        for path in [self.boost, self.cargo / self.crate, self.cargo / cargo_cache.SDL,
                     self.root / 'engines/iphone/openal-archive.patch',
                     self.root / 'engines/iphone/playback.patch',
                     self.root / 'engines/iphone/display.patch',
                     self.root / 'engines/iphone/opensl-pause.patch', self.src / 'Cargo.lock',
                     *(self.src / name for name in offline.TEMPLATES)]:
            with self.subTest(path=path):
                saved = path.read_bytes()
                path.write_bytes(b'changed')
                with self.assertRaises(ValueError):
                    self.build()
                self.assertFalse(self.out.exists())
                path.write_bytes(saved)
        (self.cargo / self.crate).unlink()
        with self.assertRaises(FileNotFoundError):
            self.build()
        self.assertFalse(self.out.exists())

    def test_recheck_written_members_before_promotion(self):
        write = prepare.write
        for key in (check.PREFIX + check.SDL, iphone.BASE, iphone.PREFIX + 'engines/iphone/sdl-host.patch',
                    iphone.REPORT, iphone.PREFIX + 'extra'):
            def change(path, files):
                if key in files or (key.endswith('/extra') and iphone.REPORT in files):
                    files = dict(files)
                    if key == iphone.REPORT:
                        del files[key]
                    else:
                        files[key] = b'changed'
                return write(path, files)
            with self.subTest(key=key), patch.object(prepare, 'write', change):
                with self.assertRaisesRegex(ValueError, 'iPhone member'):
                    self.build()
                self.assertFalse(self.out.exists())


if __name__ == '__main__':
    unittest.main()
