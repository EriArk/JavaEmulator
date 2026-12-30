# SPDX-License-Identifier: GPL-3.0-only
"""Exercise both distribution roots and APK paths without compilers or firmware."""
from contextlib import ExitStack, redirect_stdout
from hashlib import sha256
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZipInfo

import kit
import runtime
import support
from kit import original


class BoardKit(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.out = self.root / 'kit'
        self.inputs = self.out / 'board-inputs.zip'
        self.sources = self.out / 'board-sources.zip'
        self.apk = self.root / 'app.zip'
        build = self.root / 'build'
        generated = {'thumby/lib.json': b'[]', 'thumby/rp2040/board.js': b'board'}
        editor = {'LICENSE': b'terms', 'src/board.ts': b'board'}
        support_files = {'LICENSE': b'terms'}
        src = {'LICENSE': b'terms', 'cpu.c': b'cpu'}
        payloads = {b: {n: (n + b).encode() for n in runtime.REQUIRED} for b in ('esp', 'pico')}
        modules = {
            'espboy': {'espboy/cpu.js': b'lge'},
            'thumby-color': {'color/micropython.wasm': b'py', 'licenses/color-engine.txt': b'terms'},
            'thumby': {k: b'stage' for k in original.DEPENDENCIES if not k.startswith('rp2040/')},
            'rp2040-boot': {'rp2040/thumby.rom': bytes(16384), 'rp2040/guest-source.zip': b'source'},
        }
        stack = ExitStack()
        self.addCleanup(stack.close)
        for change in (
            redirect_stdout(StringIO()),
            patch.multiple(kit, COMPANIONS={k: runtime.digest(v) for k, v in modules.items()}),
            patch.multiple(runtime, BUILD=build, SOURCES=build / 'boards/sources',
                           PINS={k: ('repo', 'rev', runtime.digest(src)) for k in payloads},
                           PAYLOADS={k: runtime.digest(v) for k, v in payloads.items()}),
            patch.multiple(original, RUNTIME_HASH=original.digest(generated), SOURCE_HASH=original.digest(editor)),
            patch.multiple(support, names=lambda _: ['LICENSE'],
                           HASHES={k: runtime.digest(support_files) for k in support.REVISIONS}),
        ):
            stack.enter_context(change)
        for group in support.REVISIONS:
            runtime.write_files(build / 'boards/support' / group, support_files)
        for board, module in runtime.MODULES.items():
            runtime.write_files(runtime.SOURCES / board, src)
            modules[module].update({f'boards/{board}/{k}': v for k, v in payloads[board].items()})
        modules['thumby'].update(generated)
        runtime.write_files(build / 'thumby/sources/thumby-editor', editor)
        self.app = {}
        for module, files in modules.items():
            runtime.write_files(build / module / 'assets', files)
            self.app.update({f'assets/{k}': v for k, v in files.items()})
        for host in (original.HOST, runtime.ROOT / 'engines/espboy/assets',
                     runtime.ROOT / 'engines/thumby/color/assets'):
            self.app.update({f'assets/{k}': v for k, v in runtime.read_tree(host).items()})
        self.app.update({f'assets/boards/common/{k}': v for k, v in runtime.common_scripts().items()})
        self.app['assets/webgames/session.js'] = runtime.SESSION.read_bytes()
        self.app[kit.GPL] = kit.gpl_text()
        kit.export(self.out)

    def test_identical_exports_and_unchanged_destination(self):
        other = self.root / 'second'
        kit.export(other)
        for path in (self.inputs, self.sources):
            self.assertEqual(path.read_bytes(), (other / path.name).read_bytes())
        with self.assertRaisesRegex(ValueError, 'new output directory'):
            kit.export(self.out)
        self.assertEqual(kit.check_inputs(), kit.check_inputs(self.inputs))
        self.assertEqual(kit.check_sources(), kit.check_sources(self.sources))

    def test_final_assets_and_hosts(self):
        kit.write_zip(self.apk, self.app)
        kit.check_apk(self.apk)
        for name in (*self.app, 'assets/rp2040/guest.rom', 'assets/espboy/firmware.bin',
                     'assets/color/module.wasm', 'assets/licenses/color-extra.txt'):
            with self.subTest(name=name), self.assertRaises(ValueError):
                self.apk.unlink()
                kit.write_zip(self.apk, {**self.app, name: b'stale'})
                kit.check_apk(self.apk)

    def test_joint_picosystem_guest_is_explicit_and_exact(self):
        guest = 'assets/rp2040/guest.rom'
        sample = bytes(range(256)) * 64
        with patch.object(kit, 'PICOSYSTEM', sha256(sample).hexdigest()):
            kit.write_zip(self.apk, {**self.app, guest: sample})
            kit.check_apk(self.apk, picosystem=True)
            with self.assertRaises(ValueError):
                kit.check_apk(self.apk)
            for extra in ({}, {guest: b'wrong'}, {guest: sample, 'assets/rp2040/unknown': sample},
                          {guest: sample, 'assets/rp2040/thumby.rom': sample}):
                self.apk.unlink()
                kit.write_zip(self.apk, {**self.app, **extra})
                with self.assertRaises(ValueError):
                    kit.check_apk(self.apk, picosystem=True)

    def test_host_and_archive_cannot_share_a_stale_editor_cache_or_missing_notice(self):
        # A comparison against the whole checkout alone accepts matching mistakes.
        baseline = runtime.read_tree(original.HOST)
        for case, (name, value) in enumerate((
                ('thumby/bootrom.bin', b'old'),
                ('thumby/emulator-firmware.uf2', b'old'),
                ('thumby/rp2040/gdb/server.js', b'cached'),
                ('thumby/lib/__pycache__/thumby.pyc', b'cached'),
                ('licenses/thumby-runtime.txt', None),
                ('licenses/thumby-re15.txt', b''))):
            host = self.root / f'host-{case}'
            files, app = baseline.copy(), self.app.copy()
            if value is None:
                del files[name], app['assets/' + name]
            else:
                files[name] = app['assets/' + name] = value
            runtime.write_files(host, files)
            path = host.with_suffix('.zip')
            kit.write_zip(path, app)
            with patch.object(original, 'HOST', host):
                for check, args in ((kit.check_inputs, ()), (kit.check_apk, (path,))):
                    with self.subTest(name=name, check=check.__name__):
                        with self.assertRaises(ValueError) as error:
                            check(*args)
                        self.assertIn(name, str(error.exception))

    def test_user_images_do_not_belong_in_either_host(self):
        for directory in ('engines/espboy/assets', 'engines/thumby/color/assets'):
            runtime.write_files(self.root / directory, runtime.read_tree(runtime.ROOT / directory))
        with patch.object(runtime, 'ROOT', self.root):
            kit.check_inputs()
            for name in ('engines/espboy/assets/espboy/esp8266.rom',
                         'engines/thumby/color/assets/color/game.uf2'):
                path = self.root / name
                path.write_bytes(b'image')
                with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'unexpected host asset'):
                    kit.check_inputs()
                path.unlink()

    def test_timeout_notice_in_app_and_editor_distribution(self):
        name = 'thumby-zero-timeout.txt'
        notice = self.app.get('assets/boards/common/' + name)
        self.assertIsNotNone(notice)
        self.assertIn(b'Copyright (c) 2010, The Mozilla Foundation', notice)
        self.assertIn(b'SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.', notice)
        without = self.app.copy()
        del without['assets/boards/common/' + name]
        kit.write_zip(self.apk, without)
        with self.assertRaisesRegex(ValueError, 'assets/boards'):
            kit.check_apk(self.apk)
        key = 'board-support/' + name
        sources = kit.check_sources(self.sources)
        self.assertEqual(sources.pop(key), notice)
        for variant, extra in [('missing', {}), ('changed', {key: b'old'})]:
            path = self.root / (variant + '.zip')
            kit.write_zip(path, {**sources, **extra})
            with self.subTest(variant=variant), self.assertRaisesRegex(ValueError, 'zero-timeout'):
                kit.check_sources(path)

    def test_distinct_distribution_roots(self):
        for path, check, names in (
            (self.inputs, kit.check_inputs, ['build/espboy/assets/board.rom',
                                            'build/thumby-color/sources/old.wasm',
                                            'build/rp2040-boot/assets/rp2040/guest.rom']),
            (self.sources, kit.check_sources, ['board-support/firmware/old.uf2', 'boards/test/a',
                                               'thumby-editor/image.bmp', 'board-support/unused/core.a']),
        ):
            entries = check(path)
            for name in names:
                with self.subTest(name=name), self.assertRaises(ValueError):
                    path.unlink()
                    kit.write_zip(path, {**entries, name: b'junk'})
                    check(path)

    def test_board_files_in_the_wrong_archive(self):
        for archive, check, extras in (
                (self.inputs, kit.check_inputs, ['thumby-editor/bootrom.bin',
                                               'board-support/firmware/cache.uf2',
                                               'boards/pico/test.uf2']),
                (self.sources, kit.check_sources, ['build/thumby/assets/thumby/emulator-firmware.uf2',
                                                  'build/espboy/system/esp8266.rom',
                                                  'BUILD/THUMBY-COLOR/cache/game.uf2'])):
            files = check(archive)
            mixed = self.root / ('mixed-' + archive.name)
            kit.write_zip(mixed, {**files, 'supplements/other/README': b'unrelated'})
            self.assertEqual(check(mixed), files)
            for name in [*extras, 'build/boards/support/firmware/cache.uf2']:
                with self.subTest(name=name), self.assertRaises(ValueError):
                    mixed.unlink()
                    kit.write_zip(mixed, {**files, name: b'wrong archive'})
                    check(mixed)

    def test_aliases_and_links(self):
        for key in ('boards/esp/../cpu.c', 'boards\\esp\\extra', '/boards/source.c',
                    'BOARDS/esp/CPU.c', 'boards/esp/link'):
            with self.subTest(key=key), self.assertRaises(ValueError):
                path = self.root / 'alias.zip'
                with ZipFile(path, 'w') as out:
                    out.writestr('boards/esp/cpu.c', b'first')
                    info = ZipInfo(key)
                    if key.endswith('link'):
                        info.external_attr = 0o120777 << 16
                    out.writestr(info, b'file')
                kit.check_paths(path, ('boards/',))

    def test_incomplete_stage_leaves_no_pair(self):
        (runtime.BUILD / 'thumby/assets/thumby/littlefs.wasm').unlink()
        new = self.root / 'incomplete'
        with self.assertRaisesRegex(ValueError, 'companion'):
            kit.export(new)
        self.assertFalse(new.exists())

    def test_extraction_never_replaces_a_file_with_a_directory(self):
        for first, second in (('boards/esp/core.js', 'boards/esp/core.js/'),
                              ('boards', 'boards/esp/LICENSE'),
                              ('boards/esp/src', 'boards/esp/src/test.c')):
            for pair in ((first, second), (second, first)):
                with self.subTest(pair=pair), self.assertRaises(ValueError):
                    path = self.root / 'conflict.zip'
                    with ZipFile(path, 'w') as out:
                        for name in pair:
                            out.writestr(name, b'')
                    kit.check_paths(path, ('boards/esp/',))
        with ZipFile(path, 'w') as out:
            for name in ('boards/', 'boards/esp/LICENSE', 'boards/esp/', 'res/AB.xml', 'res/ab.xml'):
                out.writestr(name, b'')
        kit.check_paths(path, ('boards/esp/',))

    def test_embedded_guest_source_files(self):
        # These four tracked files enter the guest ZIP unchanged. Even an
        # edit to README.md requires a new archive and a reviewed digest.
        pins = {
            'build.sh': 'cb8066f467ebeaf9c75cfa920e6c1cd05cd58095c79d0aba286c344cc2c91ace',
            'guest.S': 'fbb955a2aded9497c22dc5d7b36a02e98bbfea6d6f3f22551395d644d4e5bb14',
            'math.S': '9f51adaf0bc0ffbfeca14ccccbfbc1815f0a2b443e21fe3f1dbac8baef337740',
            'README.md': 'a6b329410e636c69ea8eea73e72a9a93ae5ff27b14f58bca63a90c62ebb4912f',
        }
        base = runtime.ROOT / 'engines/rp2040-boot'
        self.assertEqual({name: kit.sha256((base / name).read_bytes()).hexdigest()
                          for name in pins}, pins)


if __name__ == '__main__':
    unittest.main()
