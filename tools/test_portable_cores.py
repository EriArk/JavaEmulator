# SPDX-License-Identifier: GPL-3.0-only
"""Packaging checks with small local fixtures. No Android toolchain or guest inputs."""
from contextlib import ExitStack, redirect_stdout
from hashlib import sha256
from importlib import import_module
from io import StringIO
from pathlib import Path
import re
import struct
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from xml.etree import ElementTree
from zipfile import ZipFile

import portable_cores as cores
import portable_dex
import kit
import runtime


def digest(data):
    return sha256(data).hexdigest()


def elf(core):
    header = bytearray(64)
    header[:6] = b'\x7fELF\x02\x01'
    struct.pack_into('<HH', header, 16, 3, 183)
    return bytes(header) + core.encode()


def dex(names, references=()):
    """Small DEX table fixture for the class reader, no executable code."""
    count = len(names) + len(references)
    strings = 112
    types = strings + count * 4
    classes = types + count * 4
    data = bytearray(classes + len(names) * 32)
    data[:8] = b'dex\n039\x00'
    struct.pack_into('<IIII', data, 56, count, strings, count, types)
    struct.pack_into('<II', data, 96, len(names), classes)
    for i, name in enumerate([*names, *references]):
        struct.pack_into('<I', data, strings + 4 * i, len(data))
        struct.pack_into('<I', data, types + 4 * i, i)
        if i < len(names):
            struct.pack_into('<I', data, classes + 32 * i, i)
        desc = b'Lio/github/eriark/abyssme/' + name.encode() + b';'
        size = len(desc)
        while size >= 128:
            data.append(128 | (size & 127))
            size >>= 7
        data.append(size)
        data.extend(desc + b'\0')
    struct.pack_into('<III', data, 32, len(data), 112, 0x12345678)
    return bytes(data)


def osp_dex(*, finger='finger', args='IIII', result='V', flags=0x108, code=0, owner=0,
            reference_only=False, virtual=False):
    """One bridge declaration. The test table has no executable method bodies."""
    names = ['Lio/github/eriark/abyssme/bada/OspCore;', 'I', 'V', 'Z', '[I', 'Ljava/lang/String;']
    methods = [(finger, args, result), ('frame', ['[I'], 'Z'), ('inspect', [names[5]], 'Z'),
               ('key', 'IZ', 'V'), ('start', [names[5]] * 3, 'Z'), ('stop', [], 'V')]
    strings = names + [method for method, _, _ in methods]
    data = bytearray(112)
    data[:8] = b'dex\n039\0'

    def table(offset, count, stride):
        start = len(data)
        struct.pack_into('<II', data, offset, count, start)
        data.extend(bytes(count * stride))
        return start

    s = table(56, len(strings), 4)
    t = table(64, len(names), 4)
    p = table(72, len(methods), 12)
    m = table(88, len(methods), 8)
    c = table(96, 1, 32)
    for i, (_, params, result) in enumerate(methods):
        struct.pack_into('<III', data, p + 12*i, 0, names.index(result), len(data) if params else 0)
        if params:
            data.extend(struct.pack('<I', len(params)))
            for arg in params:
                data.extend(struct.pack('<H', names.index(arg)))
            data.extend(bytes(-len(data) % 4))
        struct.pack_into('<HHI', data, m + i*8, 0 if i else owner, i, len(names) + i)
    for i, name in enumerate(strings):
        struct.pack_into('<I', data, s + 4*i, len(data))
        data.extend(bytes([len(name)]) + name.encode() + b'\0')
        if i < len(names):
            struct.pack_into('<I', data, t + 4*i, i)
    struct.pack_into('<I', data, c + 24, len(data))
    count = len(methods) - int(reference_only)
    data.extend([0, 0, 0, count] if virtual else [0, 0, count, 0])
    for i in range(int(reference_only), len(methods)):
        for value in ((1 if i else 0), 0x108 if i else flags, 0 if i else code):
            while value >= 128:
                data.append(128 | (value & 127))
                value >>= 7
            data.append(value)
    struct.pack_into('<III', data, 32, len(data), 112, 0x12345678)
    return bytes(data)


def debug_classes(selected):
    names = set().union(*(portable_dex.REQUIRED[name] for name in selected))
    extra = {}
    if 'bada/OspCore' in names:
        names.remove('bada/OspCore')
        extra['classes2.dex'] = osp_dex()
    return {'classes.dex': dex(sorted(names)), **extra}


def report(core):
    cls, methods = cores.JNI[core]
    return '\n'.join([
        '  LOAD 0x00 0x00 0x00 0x00 0x00 R E 0x4000',
        '  LOAD 0x01 0x01 0x01 0x01 0x01 RW  0x10000',
        f'  (SONAME) Library soname: [{cores.library(core)}]',
        '  (NEEDED) Shared library: [libc.so]',
        '  1: 0 0 FUNC GLOBAL DEFAULT UND Java_in_another_library',
        *[f'  2: 1 12 FUNC GLOBAL DEFAULT 11 Java_io_github_eriark_abyssme_{cores.JNI_PACKAGE.get(core, core)}_{cls}_{m}'
          for m in methods.split()]
    ])


class OptimizedResources(unittest.TestCase):
    def test_stickers_resolve_to_real_payloads(self):
        dump = ('    resource 0x7f080001 drawable/sticker_tigerlcd\n'
                '      () (file) res/a.xml type=XML\n'
                '    resource 0x7f080002 drawable/sticker_wp7\n'
                '      (nodpi) (file) res/b.webp\n')
        with TemporaryDirectory() as tmp, ZipFile(Path(tmp) / 'release.zip', 'w') as package:
            package.writestr('resources.arsc', b'table')
            package.writestr('res/a.xml', b'xml')
            package.writestr('res/b.webp', b'art')
            package.writestr('assets/unreviewed.rom', b'rom')
            view = cores.ReleaseResources(package, dump)
            self.assertEqual(view.read(view.infolist()[-1]), b'art')
            self.assertEqual(view.read('res/drawable/sticker_tigerlcd.xml'), b'xml')
            self.assertIn('assets/unreviewed.rom', view.namelist())
            self.assertIn('res/a.xml', view.namelist())
            self.assertEqual(len(package.infolist()), 4)
            for broken in ('', dump * 2, dump.replace('b.webp', 'c.webp'),
                           dump.replace('nodpi', 'hdpi'), dump.replace('res/a.xml', 'assets/a.xml'),
                           dump + '      (nodpi) (file) res/b.webp\n'):
                with self.assertRaises(ValueError):
                    cores.ReleaseResources(package, broken)


class PortablePackaging(unittest.TestCase):
    def setUp(self):
        stack = ExitStack()
        self.addCleanup(stack.close)
        self.tmp = Path(stack.enter_context(TemporaryDirectory()))
        self.build = self.tmp / 'build'
        self.archive = self.tmp / 'sources.zip'
        self.app = self.tmp / 'merged.zip'
        self.reports = {cores.library(c): report(c) for c in cores.JNI}
        notices = {c: {name: digest(name.encode()) for name in names}
                   for c, names in cores.NOTICES.items()}
        guest = {'rp2040/guest-source.zip': b'sources', 'rp2040/thumby.rom': b'thumby'}
        stage = self.build / 'rp2040-boot/assets'
        runtime.write_files(stage, {**guest, 'rp2040/guest.rom': b'pico'})
        stack.enter_context(redirect_stdout(StringIO()))
        stack.enter_context(patch.multiple(cores, BUILD=self.build, NOTICES=notices,
                                           PICOSYSTEM=digest(b'pico')))
        stack.enter_context(patch.multiple(kit, PICOSYSTEM=digest(b'pico'),
                                           COMPANIONS={'rp2040-boot': runtime.digest(guest)}))
        stack.enter_context(patch.object(cores.subprocess, 'check_output',
                                         side_effect=lambda command, **kw: self.reports[command[-1].name]))
        for c, names in notices.items():
            runtime.write_files(self.build / cores.stage_name(c), {
                f'jniLibs/{cores.ABI}/{cores.library(c)}': elf(c),
                **{'assets/licenses/' + name: name.encode() for name in names}
            })

    def merged(self, items):
        if self.app.exists():
            self.app.unlink()
        cores.write_zip(self.app, items)

    def test_gizmondo_filters_jni_in_secondary_modules(self):
        workspace = import_module('wince-portable.workspace')
        src = self.tmp / workspace.JNI / 'src'
        src.mkdir(parents=True)
        keep = 'Java_io_github_eriark_abyssme_pocketpc_GizmondoBridge_rate'
        other = 'Java_com_pockethle_app_NativeBridge_nativeCreatePresentation'
        method = '#[no_mangle]\npub extern "system" fn {}(e: JNIEnv, c: JClass) {{}}\n'
        (src / 'lib.rs').write_text(method.format(keep))
        graphics = src / 'graphics.rs'
        graphics.write_text(method.format(other))
        signatures = {keep: (['JNIEnv', 'JClass'], 'void')}
        with patch.object(workspace, 'java_signatures', return_value=signatures):
            workspace.restrict_jni(self.tmp, 'giz')
            self.assertEqual(graphics.read_text(), method.format(other).split('\n', 1)[1])
            graphics.write_text(method.format(keep))
            with self.assertRaisesRegex(ValueError, 'Duplicate export'):
                workspace.restrict_jni(self.tmp, 'giz')

    def test_wince_sources_and_bridges(self):
        self.assertEqual(cores.WINCE, {'pocketpc': 'pc', 'gizmondo': 'giz'})
        for core, profile in cores.WINCE.items():
            hashes = cores.wince_inputs.source_hashes(profile)
            self.assertEqual(len(hashes), 268 if core == 'pocketpc' else 464)
            self.assertEqual({p for p in hashes if p.startswith('wine/')},
                             {'wine/LICENSE', 'wine/fonts/genttf.ff'} if core == 'gizmondo' else set())
            self.assertEqual(len(cores.wince.exports(profile)), 12 if core == 'pocketpc' else 10)
            self.assertEqual(cores.wince.library(profile), cores.library(core))
            self.assertFalse(any('unicorn' in p.lower() for p in hashes))
            self.assertIn('registry/index.jsonl', hashes)
            with patch.object(cores.wince_inputs, 'source_hashes', return_value={'src': digest(b'input')}):
                cores.check_source(core, {'src': b'input'})
                for wrong in ({}, {'src': b'other'}, {'src': b'input', 'lib.so': b'e'}):
                    with self.assertRaises(ValueError):
                        cores.check_source(core, wrong)

    def test_wince_native_and_package_exclusions(self):
        artwork = {}
        for core, profile in cores.WINCE.items():
            symbols = sorted(cores.wince.exports(profile))
            lib = cores.library(core)
            self.reports[lib] = '\n'.join([
                '  LOAD 0x00 0x00 0x00 0x00 0x00 R E 0x4000',
                f'  (SONAME) Library soname: [{lib}]',
                '  (NEEDED) Shared library: [libc.so]',
                '  (NEEDED) Shared library: [libEGL.so]' if profile == 'giz' else '',
                *[f'  2: 1 12 FUNC GLOBAL DEFAULT 11 {symbol}' for symbol in symbols]
            ])
            old = self.reports[lib]
            for before, after in [(lib, 'other.so'), ('0x4000', '0x1000'),
                                  ('libc.so', 'libunicorn.so'), (symbols[0], 'removed')]:
                self.reports[lib] = old.replace(before, after)
                with self.assertRaises(ValueError):
                    cores.staged([core], 'test-readelf')
            self.reports[lib] = old
            artwork[f'res/drawable-nodpi-v4/sticker_{core}.webp'] = (
                cores.ROOT / 'design-concepts/platform-stickers' / (core + '.webp')).read_bytes()
        files = cores.staged(cores.WINCE, 'test-readelf')
        self.merged({**files, **artwork})
        cores.check_apk(self.app, files, False)
        for name in [*artwork, 'assets/pocketpc/game.exe', 'assets/other.crate',
                     'assets/licenses/pocketpc/x.txt', 'assets/licenses/gizmondo/x.txt',
                     'assets/licenses/pocketpc-art.txt', 'assets/licenses/gizmondo-art.txt',
                     'lib/arm64-v8a/libpockethle_jni.so', 'lib/arm64-v8a/libunicorn.so',
                     'lib/arm64-v8a/libgizmondo_jni.so']:
            with self.subTest(name=name):
                self.merged({**files, **artwork, name: b'changed'})
                with self.assertRaises(ValueError):
                    cores.check_apk(self.app, files, False)

    def test_inventory_matches_java_methods(self):
        for core, (cls, expected) in cores.JNI.items():
            folder = cores.ROOT / 'engines' / core / 'host'
            if core in cores.PHONES:
                source = 'mobile' if core == 'nokia' else 'motorola-portable'
                folder = cores.ROOT / 'engines/gp2x' / source / 'java'
            path, = folder.rglob('NokiaPlayer.java' if core == 'nokia' else cls + '.java')
            actual = set(re.findall(r'\bnative\s+\w+(?:\[\])*\s+(\w+)\(', path.read_text()))
            if core in cores.PHONES:
                # Shared native frontend hooks that these phones do not call from Java.
                shared = (cores.ROOT / 'engines/handheld/native/frontend.h').read_text()
                for method in (['button', 'speed', 'pause'] if core == 'nokia' else ['button', 'speed']):
                    self.assertIn('JNI_METHOD(' + method + ')', shared)
                    actual.add(method)
            if core == 'mre':
                # The legacy MIDI bank is not used in portable mode.
                actual.remove('assets')
                activity = path.with_name('MreGameActivity.java').read_text()
                self.assertIn('if (!BuildConfig.PORTABLE) MreCore.assets(', activity)
                # The shared C frontend also exports button(). This host
                # dispatches phone keys and stylus events through key/pen.
                shared = (cores.ROOT / 'engines/handheld/native/frontend.h').read_text()
                self.assertIn('JNI_METHOD(button)', shared)
                actual.add('button')
            self.assertEqual(actual, set(expected.split()), core)

    def test_gamecom_uses_main_activity_for_external_files(self):
        android = '{http://schemas.android.com/apk/res/android}'
        for profile in ('portable', 'main'):
            manifest = cores.ROOT / 'engines/gameking/bridge/src' / profile / 'AndroidManifest.xml'
            activities = ElementTree.parse(manifest).findall('application/activity')
            console, = [a for a in activities if a.get(android + 'name').endswith('.GameComActivity')]
            self.assertEqual('false', console.get(android + 'exported'))
            self.assertEqual(':gamecom', console.get(android + 'process'))
            launcher, = [a for a in activities if a.get(android + 'name').endswith('.MainActivity')]
            for ext in ('.tgc', '.TGC'):
                filters = [f for f in launcher.findall('intent-filter') if any(
                    d.get(android + 'pathSuffix') == ext and d.get(android + 'pathPattern') == '.*' + ext
                    for d in f.findall('data'))]
                self.assertEqual(len(filters), 2, (profile, ext))
                self.assertEqual({any(d.get(android + 'mimeType') for d in f.findall('data'))
                                  for f in filters}, {False, True})

    def handheld_resources(self):
        return {'res/drawable-nodpi-v4/sticker_leapster.webp':
                    (cores.ROOT / 'design-concepts/platform-stickers/leapster.webp').read_bytes(),
                'res/drawable-nodpi-v4/sticker_vsmile.webp':
                    (cores.ROOT / 'design-concepts/platform-stickers/vsmile.webp').read_bytes(),
                'res/drawable/sticker_tigerlcd.xml': b'\x03\x00\x08\x00compiled-xml-test',
                'res/drawable-nodpi-v4/sticker_gamecom.webp':
                    (cores.ROOT / 'design-concepts/platform-stickers/gamecom.webp').read_bytes(),
                'res/drawable-nodpi-v4/sticker_rzone.webp':
                    (cores.ROOT / 'design-concepts/platform-stickers/rzone.webp').read_bytes()}

    def samd_resources(self):
        return {f'res/drawable-nodpi-v4/sticker_{c}.webp':
                (cores.ROOT / f'design-concepts/platform-stickers/{c}.webp').read_bytes()
                for c in cores.SAMD}

    def test_ndk_notices_follow_the_selection(self):
        notices = cores.ndk_notices(['exen'])
        self.assertEqual(len(notices), 4)
        self.assertEqual(cores.ndk_notices(['gp32', 'bada', 'wp7']), notices)
        for selected in (['wp7'], ['pmb887x'], ['nokiageos'], ['gameking', 'nokiageos']):
            self.assertEqual(cores.ndk_notices(selected), {})
        files = cores.staged(cores.SAMD, 'test-readelf')
        package = {**files, **self.samd_resources()}
        for key, text in notices.items():
            self.assertEqual(files[key], text)
            for replacement in (None, b'edited'):
                edited = dict(package)
                if replacement is None:
                    del edited[key]
                else:
                    edited[key] = replacement
                self.merged(edited)
                with self.assertRaisesRegex(ValueError, 'missing or changed'):
                    cores.check_apk(self.app, files, False)
        self.merged({**package, 'assets/licenses/ndk-r28c-unknown.txt': b'extra'})
        with self.assertRaisesRegex(ValueError, 'Unexpected NDK'):
            cores.check_apk(self.app, files, False)
        with patch.object(cores, 'read_tree', return_value={}):
            with self.assertRaisesRegex(ValueError, 'NDK r28c notice'):
                cores.ndk_notices(['mre'])

    def test_samd_isolation(self):
        self.assertEqual(cores.sources(cores.SAMD), {})
        with self.assertRaisesRegex(ValueError, 'extra source'):
            cores.sources(cores.SAMD, archive={'portable/gamebuinometa/gm0.c': b'unreviewed'})
        files = cores.staged(cores.SAMD, 'test-readelf')
        package = {**files, **self.samd_resources()}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for board in cores.SAMD:
            loader = next((cores.ROOT / f'engines/{board}/host').glob('*Core.java')).read_text()
            self.assertIn(f'BuildConfig.PORTABLE ? "abyss{board}_portable" : "abyss{board}"', loader)
            for extra in (f'lib/arm64-v8a/libabyss{board}.so', f'assets/licenses/{board}.txt'):
                self.merged({**package, extra: b'private'})
                with self.subTest(extra=extra), self.assertRaisesRegex(ValueError, 'private component'):
                    cores.check_apk(self.app, files, False)
        for name in (*self.samd_resources(), 'assets/sd.img', 'assets/flash.bin',
                     'assets/gm0.zip', 'assets/game.bin'):
            self.merged({**package, name: b'unreviewed'})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'SAMD21|device artwork'):
                cores.check_apk(self.app, files, False)

    def test_leapster_catalogue_and_player_inputs(self):
        files = cores.staged(['gameking'], 'test-readelf')
        self.assertEqual(len(files['assets/leapster-cart-crcs.txt'].splitlines()), 136)
        art = 'assets/licenses/gameking-art.txt'
        credit = (cores.ROOT / 'engines/gameking/bridge/src/portable' / art).read_bytes()
        package = {**files, art: credit, **self.handheld_resources()}
        for item in ('assets/leapster-cart-crcs.txt', 'assets/user.leapster', 'assets/BIOS/155-10072-A.BIN',
                     'assets/leapster2/rom', 'assets/152-12659_m9.bin', 'assets/Leapster2_1008.bin',
                     'assets/leapster.system', 'assets/leapster-v1-123.cart',
                     'assets/leapster.zip', 'assets/slot.pocketstate', 'res/drawable/sticker_leapster.png'):
            self.merged({**package, item: b'unreviewed'})
            with self.subTest(item=item), self.assertRaisesRegex(ValueError, 'Leapster|leapster|handheld state'):
                cores.check_apk(self.app, files, False)

    def test_vsmile_excludes_firmware_and_cartridges(self):
        files = cores.staged(['gameking'], 'test-readelf')
        art = 'assets/licenses/gameking-art.txt'
        credit = (cores.ROOT / 'engines/gameking/bridge/src/portable' / art).read_bytes()
        package = {**files, art: credit, **self.handheld_resources()}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for item in ('assets/vsmile-cart-crcs.txt', 'assets/vsmile_v103.bin', 'assets/user.vsmile',
                     'assets/bios/VSMILE.ZIP', 'assets/game.U3', 'assets/vsmile/save',
                     'res/drawable/sticker_vsmile.png'):
            self.merged({**package, item: b'unreviewed'})
            with self.subTest(item=item), self.assertRaisesRegex(ValueError, 'V.Smile|vsmile'):
                cores.check_apk(self.app, files, False)

    def test_tiger_history_requires_exact_exhibit(self):
        path = 'assets/platform-history/tigerlcd.json'
        sample = b'{"id":"tigerlcd"}'
        images = self.handheld_resources()
        with patch.object(cores, 'TIGER_HISTORY', cores.sha256(sample).hexdigest()):
            for name, data in [(path, sample), (path, b'other'), ('assets/tigerlcd.json', sample)]:
                self.merged({**images, name: data})
                with self.subTest(path=name, data=data), ZipFile(self.app) as package:
                    if name == path and data == sample:
                        cores.check_tiger_resources(package)
                    else:
                        with self.assertRaisesRegex(ValueError, 'Tiger'):
                            cores.check_tiger_resources(package)

    def test_tiger_assets_exclude_cabinet_photo_and_player_files(self):
        files = cores.staged(['gameking'], 'test-readelf')
        art = 'assets/licenses/gameking-art.txt'
        credit = (cores.ROOT / 'engines/gameking/bridge/src/portable' / art).read_bytes()
        resources = self.handheld_resources()
        for name in (*resources, 'res/drawable-nodpi-v4/sticker_tigerlcd.webp', 'assets/rztoshden.zip',
                     'assets/TBATMANA.svg', 'assets/N81.program', 'assets/12_02.melody',
                     'res/drawable/sticker_gamecom.webp', 'assets/GameCom.zip', 'assets/bios/INTERNAL.BIN',
                     'assets/external.bin', 'assets/TEST.tgc', 'assets/gamecom.sram',
                     'assets/slot.pocketstate', 'assets/slot.gamekingstate'):
            self.merged({**files, art: credit, **resources, name: b'unreviewed'})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'Tiger|R-Zone|sticker_vsmile|sticker_leapster|handheld state'):
                cores.check_apk(self.app, files, False)

    def test_zodiac_isolated_program_and_files(self):
        lib = cores.library('zodiac')
        valid = '\n'.join([
            'Class: ELF64', 'Machine: AArch64', 'Type: DYN',
            '[Requesting program interpreter: /system/bin/linker64]',
            '  LOAD 0x00 0x00 0x00 0x00 0x00 R E 0x4000',
            '  (NEEDED) Shared library: [libc.so]',
            '  (NEEDED) Shared library: [libz.so]',
            '  1: 0 4 OBJECT GLOBAL DEFAULT 11 abyssme_zodiac_portable_v1',
        ])
        self.reports[lib] = valid
        files = cores.staged(['zodiac'], 'test-readelf')
        for bad in [valid.replace('0x4000', '0x1000'), valid.replace('libz.so', 'libunicorn.so'),
                    valid.replace('linker64', 'linker'), valid.replace('zodiac', 'another'),
                    valid.replace('(NEEDED) Shared library: [libz.so]', ''), valid + '\n(RUNPATH) [.]']:
            self.reports[lib] = bad
            with self.subTest(report=bad), self.assertRaises(ValueError):
                cores.staged(['zodiac'], 'test-readelf')
        sticker = 'res/drawable-nodpi-v4/sticker_zodiac.webp'
        package = {**files, sticker: (cores.ROOT / 'design-concepts/platform-stickers/zodiac.webp').read_bytes()}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for name in (sticker, 'res/drawable/sticker_zodiac.png', 'assets/zodiac/rom',
                     'assets/SCUMMVM.ZIP', 'assets/data/Game.PRC', 'assets/companion.PDB',
                     'assets/zodiac.rom', 'assets/licenses/zodiac/private', 'lib/arm64-v8a/libzodiac_runner.so'):
            self.merged({**package, name: b'unreviewed'})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'Zodiac|private component'):
                cores.check_apk(self.app, files, False)

    def test_zodiac_has_its_own_prc_filters(self):
        manifest = ElementTree.parse(cores.ROOT / 'engines/zodiac/bridge/src/portable/AndroidManifest.xml')
        android = '{http://schemas.android.com/apk/res/android}'
        activity = manifest.find('application/activity')
        self.assertEqual(activity.get(android + 'name'), 'ru.playsoftware.j2meloader.MainActivity')
        filters = activity.findall('intent-filter')
        self.assertEqual(len(filters), 2)
        for group in filters:
            paths = {data.get(android + 'pathSuffix') for data in group.findall('data')}
            self.assertEqual(paths - {None}, {'.prc', '.PRC'})
        self.assertEqual({any(d.get(android + 'mimeType') for d in group.findall('data'))
                          for group in filters}, {False, True})

    def test_linux_stages_require_private_data_to_stay_outside_package(self):
        resources = {}
        for core in cores.RUNNERS:
            lib = cores.library(core)
            self.reports[lib] = '\n'.join([
                'Class: ELF64', 'Machine: AArch64', 'Type: DYN',
                '[Requesting program interpreter: /system/bin/linker64]',
                '  LOAD 0x00 0x00 0x00 0x00 0x00 R E 0x4000',
                '  (NEEDED) Shared library: [libc.so]',
                '  (NEEDED) Shared library: [libEGL.so]' if core == 'didj' else '',
                f'  1: 0 4 OBJECT GLOBAL DEFAULT 11 abyssme_{core}_portable_v1',
            ])
            runtime.write_files(self.build / cores.stage_name(core), {
                f'jniLibs/{cores.ABI}/{lib}': elf(core),
                f'assets/licenses/{core}-portable.txt': core.encode(),
            })
            resources[f'res/drawable/sticker_{core}.xml'] = b'compiled vector'
        with patch.object(cores.linux_stage, 'NOTICE', {c: digest(c.encode()) for c in cores.RUNNERS}):
            files = cores.staged(cores.RUNNERS, 'test-readelf')
            for core in cores.RUNNERS:
                original = self.reports[cores.library(core)]
                for bad in (original.replace('_portable_v1', '_private_v1'),
                            original.replace('0x4000', '0x6000'),
                            original + '\n (NEEDED) Shared library: [libunicorn.so]'):
                    self.reports[cores.library(core)] = bad
                    with self.assertRaises(ValueError):
                        cores.staged([core], 'test-readelf')
                self.reports[cores.library(core)] = original
        package = {**files, **resources}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for name in ('lib/arm64-v8a/libdidj_unicorn.so', 'lib/arm64-v8a/libzaurus_main.so',
                     'assets/licenses/zaurus/other.txt', 'assets/licenses/didj/LICENSE',
                     'res/drawable-nodpi/sticker_didj.webp', 'res/drawable/sticker_zaurus.png',
                     'assets/nand.bin', 'assets/Frond.apk', 'assets/zaurus/system.img'):
            self.merged({**package, name: b'unreviewed'})
            with self.subTest(name=name), self.assertRaises(ValueError):
                cores.check_apk(self.app, files, False)

    def test_linux_sources_require_exact_unpatched_manifest(self):
        for core in cores.RUNNERS:
            pins = cores.linux_sources.manifest(cores.ROOT / 'engines' / core)[1]
            self.assertGreater(len(pins), 50)
            sample = {'src/LICENSE': b'test'}
            with patch.object(cores.linux_sources, 'manifest', return_value=({}, {'src/LICENSE': digest(b'test')})):
                cores.check_source(core, sample)
                for bad in ({}, {'src/LICENSE': b'changed'}, {**sample, 'app.apk': b'private'}):
                    with self.assertRaises(ValueError):
                        cores.check_source(core, bad)

    def gamepark_resources(self, phones=()):
        models = list(cores.GAMEPARK_ART)
        for phone in phones:
            models.extend(cores.PHONES[phone])
        art = cores.ROOT / 'design-concepts/platform-stickers'
        return {f'res/drawable-nodpi-v4/sticker_{model}.webp': (art / f'{model}.webp').read_bytes()
                for model in models}

    def test_gamepark_isolation(self):
        files = cores.staged(['gp2x'], 'test-readelf')
        package = {**files, **self.gamepark_resources()}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for name in (*self.gamepark_resources(), 'res/drawable/sticker_gp2x.png',
                     'assets/gp2x/wiz.img', 'assets/gp2x/phones.img', 'assets/board.dtb',
                     'assets/sd.qcow2', 'assets/card.pkg', 'assets/gph.files', 'assets/game.GPE',
                     'assets/slot.gphstate', 'lib/arm64-v8a/libgp2x_main.so'):
            self.merged({**package, name: b'unreviewed'})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'GamePark'):
                cores.check_apk(self.app, files, False)
        portable = cores.ROOT / 'engines/gp2x/bridge/src/portable/AndroidManifest.xml'
        activity, = ElementTree.parse(portable).findall('application/activity')
        android = '{http://schemas.android.com/apk/res/android}'
        self.assertEqual(':gp2x', activity.get(android + 'process'))
        self.assertEqual('false', activity.get(android + 'exported'))
        self.assertTrue(activity.get(android + 'name').endswith('.Gp2xActivity'))

    def test_siemens_runtime_and_firmware_are_separate(self):
        core = cores.PMB
        self.assertNotIn(core, cores.selections())
        lib = f'lib/arm64-v8a/{cores.library(core)}'
        libraries = {lib: b'runner', 'lib/arm64-v8a/libpmb_portable_parent.so': b'parent',
                     'lib/arm64-v8a/libpmb_portable_libc_so_6.so': b'libc',
                     'assets/pmb887x/libraries': b'map', 'assets/licenses/pmb887x/runtime.tsv': b'index',
                     'assets/licenses/pmb887x/debian/libc.so.6.txt': b'copyright'}
        with patch.object(cores.pmb_stage, 'apk_files', return_value=libraries) as stage:
            files = cores.staged([core], 'test-readelf')
            stage.assert_called_once_with(self.build / 'pmb887x-portable', 'test-readelf')
        self.assertEqual(files, {cores.GPL: cores.gpl_text(), **libraries})
        sticker = 'res/drawable-nodpi-v4/sticker_pmb887x.webp'
        art = (cores.ROOT / 'design-concepts/platform-stickers/pmb.webp').read_bytes()
        package = {**files, sticker: art, **debug_classes([core])}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for name in (*libraries, sticker, 'res/drawable/sticker_pmb887x.png', 'classes.dex',
                     'assets/pmb887x/reference.properties', 'assets/licenses/pmb887x.txt',
                     'assets/siemens/phone.bin', 'assets/PHONE.BIN.0602.PROM', 'assets/test.cfi-otp1', 'assets/test.cfi-efa',
                     'assets/0801.drom', 'assets/pmb8876-r16.brom', 'assets/fullflash.bin',
                     'lib/arm64-v8a/libpmb_qemu_system_arm.so', 'lib/arm64-v8a/libpmb_parent.so',
                     'lib/arm64-v8a/libpmb_portable_mystery.so', 'assets/qemu-system-arm'):
            self.merged({**package, name: b'wrong'})
            with self.subTest(name=name), self.assertRaises(ValueError):
                cores.check_apk(self.app, files, False)
        self.merged(package)
        with self.assertRaisesRegex(ValueError, 'Siemens'):
            cores.check_apk(self.app, {cores.GPL: cores.gpl_text()}, False)

    def test_communicator_sources_and_independent_stage(self):
        core = 'nokiageos'
        self.assertEqual(len(cores.geos_inputs.manifest()), 166)
        self.assertEqual(cores.library(core), 'libnokiageos_run.so')
        with patch.object(cores.geos_inputs, 'manifest', return_value={'source': digest(b'input')}):
            folder = self.build / 'portable-upstreams' / core
            runtime.write_files(folder, {'source': b'input'})
            self.assertEqual(cores.sources([core]), {'portable/nokiageos/source': b'input'})
            copy = self.tmp / 'external'
            (folder / 'source').rename(copy)
            (folder / 'source').symlink_to(copy)
            with self.assertRaisesRegex(ValueError, 'Linked'):
                cores.sources([core])
            for wrong in ({}, {'source': b'bad'}, {'source': b'input', 'boot.fdpack': b'x'}):
                with self.assertRaises(ValueError):
                    cores.check_source(core, wrong)
        gate = cores.geos_stage
        assets = {gate.NOTICE: b'notice', gate.BOOT: b'boot'}
        root = self.build / cores.stage_name(core)
        runtime.write_files(root, {gate.RUNNER: elf(core), **assets})
        self.reports[cores.library(core)] = (
            'Class: ELF64\nType: DYN\nMachine: AArch64\n'
            '[Requesting program interpreter: /system/bin/linker64]\n'
            'LOAD 0 0 0 0 0 R E 0x4000\n(FLAGS_1) Flags: NOW PIE\n'
            '(NEEDED) Shared library: [libc.so]\n(NEEDED) Shared library: [libaaudio.so]\n'
            '10: 0 8 OBJECT GLOBAL DEFAULT 11 abyssme_nokiageos_portable_v1\n')
        with patch.object(gate, 'FILES', {k: digest(v) for k, v in assets.items()}):
            files = cores.staged([core], 'test-readelf')
            lib = 'lib/arm64-v8a/libnokiageos_run.so'
            self.assertEqual(files, {cores.GPL: cores.gpl_text(), lib: elf(core), **assets})
            extra = root / 'assets/nokiageos/boot.fdpack'
            extra.write_bytes(b'private')
            with self.assertRaisesRegex(ValueError, 'Unexpected stage'):
                cores.staged([core], 'test-readelf')
            sticker = 'res/drawable-nodpi-v4/sticker_nokiageos.webp'
            package = {**files, sticker: gate.STICKER.read_bytes(), **debug_classes([core])}
            self.merged(package)
            cores.check_apk(self.app, files, False)
            for name in (lib, gate.BOOT, gate.NOTICE, sticker, 'res/drawable/sticker_nokiageos.png',
                         'assets/nokiageos/boot.fdpack', 'assets/nokiageos/system/portable.zip',
                         'assets/licenses/nokiageos.txt', 'assets/EXTRAS/NET.INI', 'assets/DOS/KERNEL.SYS',
                         'assets/phone/loader.exe', 'assets/APP.GEO', 'assets/portable.img',
                         'lib/arm64-v8a/libgeosrunner.so', 'lib/arm64-v8a/libgeomtools.so',
                         'lib/arm64-v8a/libretro.so', 'classes.dex'):
                self.merged({**package, name: b'wrong'})
                with self.subTest(name=name), self.assertRaises(ValueError):
                    cores.check_apk(self.app, files, False)
            self.merged(package)
            with self.assertRaisesRegex(ValueError, 'Communicator'):
                cores.check_apk(self.app, {cores.GPL: cores.gpl_text()}, False)

    def test_wp7_is_java_only_and_excludes_old_runtime_and_player_files(self):
        self.assertEqual(cores.sources(['wp7'], archive={}), {})
        with self.assertRaises(ValueError):
            cores.sources(['wp7'], archive={'portable/wp7/engine.apk': b'private'})
        with self.assertRaisesRegex(ValueError, 'WP7'):
            with patch.object(cores, 'WP7_CREDIT', 'changed'):
                cores.staged(['wp7'], None)
        files = cores.staged(['wp7'], None)
        self.assertEqual(set(files), {cores.GPL, cores.WP7_NOTICE})
        sticker = 'res/drawable-nodpi-v4/sticker_wp7.webp'
        package = {**files, sticker: (cores.ROOT / 'design-concepts/platform-stickers/wp7.webp').read_bytes(),
                   **debug_classes(['wp7'])}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for name in (sticker, 'res/drawable/sticker_wp7.png', 'assets/wp7/engine.apk', 'assets/nested/engine.apk',
                     'assets/wpr/fonts', 'assets/licenses/wp7/credits', 'assets/games/DEMO.XAP', 'assets/Mono.dll',
                     'lib/arm64-v8a/libmonosgen-2.0.so', 'assets/portable-settings.bin'):
            self.merged({**package, name: b'unknown'})
            with self.subTest(item=name), self.assertRaisesRegex(ValueError, 'WP7'):
                cores.check_apk(self.app, files, False)
        android = '{http://schemas.android.com/apk/res/android}'
        base = cores.ROOT / 'engines/winphone/bridge/src/portable'
        app = ElementTree.parse(base / 'AndroidManifest.xml').find('application')
        self.assertTrue(app.get(android + 'appComponentFactory').endswith('wp7.EngineFactory'))
        activities = {a.get(android + 'name'): a for a in app.findall('activity')}
        player = activities['io.github.eriark.abyssme.wp7.runtime.Player']
        self.assertEqual(player.get(android + 'process'), ':wp7')
        self.assertEqual(player.get(android + 'exported'), 'false')
        self.assertFalse(any(n.endswith('.Open') for n in activities))

    def test_reflective_providers_must_be_defined_exactly_once_across_dex_files(self):
        provider = 'thumby/ThumbyColorLibrary'
        app = 'espboy/EspboyLibrary'
        self.merged({'classes.dex': dex([app], [provider]), 'classes2.dex': dex([provider])})
        with ZipFile(self.app) as archive:
            portable_dex.verify(archive, [], providers={provider, app})
        for other in ([], [provider, provider], [app, provider]):
            self.merged({'classes.dex': dex([app], [provider]), 'classes2.dex': dex(other)})
            with self.subTest(other=other), ZipFile(self.app) as archive, self.assertRaisesRegex(
                    ValueError, 'DEX class selection mismatch'):
                portable_dex.verify(archive, [], providers={provider, app})

    def test_wp7_requires_all_portable_runtime_classes(self):
        runtime = cores.ROOT / 'engines/winphone/portable'
        names = {'wp7/runtime/' + path.stem for path in runtime.glob('*.java')}
        required = portable_dex.REQUIRED['wp7']
        names.update({'wp7/runtime/Player', 'wp7/runtime/PlayerSession', 'wp7/EngineLoader',
                      'wp7/EngineFactory', 'wp7/Wp7Launch', 'wp7/Wp7Close', 'wp7/Wp7Controls', 'wp7/Wp7Library'})
        self.assertEqual(names, required)
        for name in sorted(names):
            # A reference to an unloaded helper cannot satisfy a class definition.
            self.merged({'classes.dex': dex(sorted(required - {name}), [name])})
            with self.subTest(missing=name), ZipFile(self.app) as archive, self.assertRaisesRegex(ValueError, name):
                portable_dex.verify(archive, ['wp7'])

    def test_osp_package_requires_the_current_finger_declaration(self):
        self.assertEqual({key.decode() for key in portable_dex.OSP_BRIDGE},
                         set(cores.JNI['bada'][1].split()))
        files = cores.staged(['bada'], 'test-readelf')
        hosts = ['bada/BadaLibrary', 'bada/BadaActivity', 'bada/OspActivity', 'bada/OspPlayer', 'bada/OspArchive']
        package = {**files, 'classes.dex': dex(hosts, ['bada/OspCore']), 'classes2.dex': osp_dex()}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for change in ({'finger': 'touch', 'args': 'III'}, {'args': 'III'}, {'args': 'IIIZ'},
                       {'args': 'IIIII'}, {'result': 'Z'}, {'virtual': True}, {'finger': 'frame'},
                       {'flags': 0x100}, {'flags': 8}, {'code': 1}, {'owner': 1}, {'reference_only': True}):
            self.merged({**package, 'classes2.dex': osp_dex(**change)})
            with self.subTest(change=change), self.assertRaisesRegex(ValueError, 'DEX'):
                cores.check_apk(self.app, files, False)
        for name in hosts:
            self.merged({**package, 'classes.dex': dex(sorted(set(hosts) - {name}), [name])})
            with self.subTest(missing=name), self.assertRaisesRegex(ValueError, 'DEX'):
                cores.check_apk(self.app, files, False)

    def test_osp_rejects_invalid_class_data_and_prototype_offsets(self):
        data = osp_dex()
        classes, = struct.unpack_from('<I', data, 100)
        prototypes, = struct.unpack_from('<I', data, 76)
        encoded, = struct.unpack_from('<I', data, classes + 24)
        for offset, bad in ((encoded, b'\x80' * 4 + b'\x10'), (encoded + 4, b'\x7f'),
                            (encoded + 8, b'\0'), (classes + 24, struct.pack('<I', len(data) - 1)),
                            (prototypes + 8, struct.pack('<I', len(data) + 4))):
            broken = data[:offset] + bad + data[offset + len(bad):]
            with self.subTest(offset=offset), self.assertRaisesRegex(ValueError, 'DEX'):
                list(portable_dex.definitions(broken, osp=True))

    def test_debug_dex_requires_selected_definitions_even_with_references(self):
        names = sorted(set().union(*portable_dex.REQUIRED.values()) - {'bada/OspCore'})
        extra = ['unrelated/' + 'LongName' * 20]
        package = {'classes.dex': dex(names[1:] + extra, [names[0]]), 'classes2.dex': dex(names[:1]), 'classes3.dex': osp_dex()}
        self.merged(package)
        with ZipFile(self.app) as z:
            portable_dex.verify(z, portable_dex.REQUIRED)
            self.assertIn(extra[0], set(portable_dex.definitions(z.read('classes.dex'))))
            with self.assertRaisesRegex(ValueError, 'unexpected'):
                portable_dex.verify(z, ['wp7'])
        for bad in (dex([]), dex(names), dex(names[:1] + ['wp7/EngineLoader$RuntimeApplication']),
                    dex(names[:1] + ['wp7/runtime/Open']), package['classes2.dex'][:-1], b'not dex'):
            self.merged({**package, 'classes2.dex': bad})
            with ZipFile(self.app) as z, self.assertRaisesRegex(ValueError, 'DEX'):
                portable_dex.verify(z, portable_dex.REQUIRED)
        for offset in (32, 36, 40, 60, 68, 100, 112, 116, 120):
            bad = bytearray(package['classes2.dex'])
            struct.pack_into('<I', bad, offset, 0xffffffff)
            with self.subTest(offset=offset), self.assertRaisesRegex(ValueError, 'DEX'):
                list(portable_dex.definitions(bad))

    def test_debian_mime_filter_does_not_register_sailfish(self):
        manifest = cores.ROOT / 'engines/gp2x/bridge/src/nokia/AndroidManifest.xml'
        android = '{http://schemas.android.com/apk/res/android}'
        activity, = ElementTree.parse(manifest).findall('application/activity')
        self.assertEqual(activity.get(android + 'name'), 'ru.playsoftware.j2meloader.MainActivity')
        filters = activity.findall('intent-filter/data')
        self.assertEqual({data.get(android + 'mimeType') for data in filters} - {None},
                         {'application/vnd.debian.binary-package', 'application/x-debian-package'})

    def test_nokia_header_pins_match_the_kit(self):
        directory = cores.ROOT / 'engines/gp2x/mobile'
        lines = (directory / 'stb.sha256').read_text().splitlines()
        expected = {k: v for k, v in cores.gamepark.FILES.items() if k.startswith('stb/')}
        self.assertEqual(len(lines), len(expected))
        self.assertEqual({'stb/' + name: value for value, name in map(str.split, lines)}, expected)

    def test_phones_share_only_the_reviewed_gamepark_inputs(self):
        source = {'portable/gp2x/' + name: name.encode() for name in cores.gamepark.FILES}
        with patch.object(cores.gamepark, 'FILES', {k: digest(k.encode()) for k in cores.gamepark.FILES}):
            for selected in [('nokia',), ('moto',), ('gp2x', *cores.PHONES)]:
                self.assertEqual(cores.sources(selected, archive=source), source)
                for extra in ('portable/nokia/phones.img', 'portable/gp2x/lib/libSDL.so'):
                    with self.assertRaises(ValueError):
                        cores.sources(selected, archive={**source, extra: b'private'})

    def test_independent_phone_artwork_and_no_player_content(self):
        for phones in [('nokia',), ('moto',), tuple(cores.PHONES)]:
            files = cores.staged(['gp2x', *phones], 'test-readelf')
            package = {**files, **self.gamepark_resources(phones), **debug_classes(phones)}
            self.merged(package)
            cores.check_apk(self.app, files, False)
            for name in (*self.gamepark_resources(cores.PHONES), 'assets/gph.legacy', 'assets/phone.legacy', 'assets/payload.zip',
                         'assets/slot.motostate', 'assets/game.mot', 'assets/moto.files',
                         'assets/motoezx.img', 'assets/phone-kernel', 'assets/maemo/loader', 'assets/demo.MPKG',
                         'assets/guest.deb', 'assets/handset.pep', 'assets/game.MGX', 'assets/gp2x/phones.img'):
                self.merged({**package, name: b'unknown'})
                with self.subTest(phones=phones, name=name), self.assertRaisesRegex(ValueError, 'GamePark'):
                    cores.check_apk(self.app, files, False)

    def exen_resources(self):
        return {'res/drawable-nodpi-v4/sticker_exen.webp':
                    (cores.ROOT / 'design-concepts/platform-stickers/exen.webp').read_bytes()}

    def test_exen_only_accepts_the_independent_player(self):
        self.assertEqual({}, cores.sources(['exen']))
        with self.assertRaisesRegex(ValueError, 'source paths'):
            cores.sources(['exen'], archive={'portable/exen/gensimu.exe': b'dummy'})
        files = cores.staged(['exen'], 'test-readelf')
        package = {**files, **self.exen_resources()}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        for key in (*self.exen_resources(), 'res/drawable/sticker_exen.png', 'assets/demo.EXN',
                    'assets/GENSIMU.exe', 'assets/exen/EEPROM.dat', 'assets/eeprom.bin',
                    'assets/slot.exnstate', 'lib/arm64-v8a/libabyssexen.so',
                    'assets/licenses/exen/Handyplay-AGPL-3.0.txt'):
            self.merged({**package, key: b'unreviewed'})
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, 'ExEn|private component'):
                cores.check_apk(self.app, files, False)

    def test_release_and_private_art_credits(self):
        files = cores.staged(cores.JNI, 'test-readelf')
        art = 'assets/licenses/gameking-art.txt'
        for profile in ('main', 'portable'):
            credit = (cores.ROOT / 'engines/gameking/bridge/src' / profile / art).read_bytes()
            self.merged({**files, art: credit, **self.handheld_resources(), **self.samd_resources(),
                         **self.exen_resources(), **self.gamepark_resources(cores.PHONES), **debug_classes([*cores.PHONES, 'bada'])})
            cores.check_apk(self.app, files, True)
            if profile == 'main':
                with self.assertRaisesRegex(ValueError, 'gameking-art'):
                    cores.check_apk(self.app, files, False)
            else:
                cores.check_apk(self.app, files, False)
        self.merged(files)
        with self.assertRaisesRegex(ValueError, 'gameking-art'):
            cores.check_apk(self.app, files, True)

    def test_elf_checks_architecture_layout_links_and_exports(self):
        path = self.build / 'gp32-portable/jniLibs' / cores.ABI / cores.library('gp32')
        for bad in (b'empty', elf('gp32').replace(b'\xb7\0', b'\x3e\0'), b'\0' * 64):
            path.write_bytes(bad)
            with self.assertRaisesRegex(ValueError, 'AArch64'):
                cores.staged(['gp32'], 'test-readelf')
        path.write_bytes(elf('gp32'))
        for before, after, diagnostic in [
                ('0x4000', '0x1000', 'alignment'), ('0x10000', '0x5000', 'alignment'),
                ('libc.so', 'libunicorn.so', 'linked'), ('libc.so', 'libc++_shared.so', 'linked'),
                ('gp32_portable.so', 'gp32.so', 'SONAME'), ('LOAD ', 'NOTE ', 'alignment'),
                ('Gp32Core_stop', 'Gp32Core_unknown', 'JNI'), ('GLOBAL', 'LOCAL', 'JNI'),
                ('FUNC', 'OBJECT', 'JNI'), ('DEFAULT 11', 'DEFAULT UND', 'JNI')]:
            with self.subTest(after=after), self.assertRaisesRegex(ValueError, diagnostic):
                self.reports[path.name] = report('gp32').replace(before, after)
                cores.staged(['gp32'], 'test-readelf')

    def test_only_the_reviewed_microvision_list_is_staged(self):
        files = cores.staged(['gameking'], 'test-readelf')
        name = 'assets/microvision/catalog.xml'
        self.assertEqual(digest(files[name]), cores.MICROVISION_LIST)
        art = 'assets/licenses/gameking-art.txt'
        credit = (cores.ROOT / 'engines/gameking/bridge/src/portable' / art).read_bytes()
        for item in (name, 'assets/microvision/cart.mv'):
            self.merged({**files, art: credit, **self.handheld_resources(), item: b'unreviewed'})
            with self.subTest(item=item), self.assertRaisesRegex(ValueError, 'microvision'):
                cores.check_apk(self.app, files, False)

    def test_no_stale_stages_or_guest_files(self):
        for core, name in [('gp32', 'jniLibs/x86/libabyssgp32_portable.so'),
                           ('mre', 'assets/licenses/mre-portable.txt'),
                           ('bada', 'assets/bada/runtime.zip')]:
            runtime.write_files(self.build / cores.stage_name(core), {name: b'wrong'})
            with self.subTest(core=core), self.assertRaises(ValueError):
                cores.staged([core], 'test-readelf')
        for name in ('guest.rom', 'thumby.rom', 'guest-source.zip'):
            file = self.build / 'rp2040-boot/assets/rp2040' / name
            good = file.read_bytes()
            file.unlink()
            with self.subTest(guest=name), self.assertRaises(ValueError):
                cores.staged(['picosystem'], 'test-readelf')
            file.write_bytes(good)

    def test_package_exclusions_and_mixed_mode(self):
        files = cores.staged(['bada', 'gp32'], 'test-readelf')
        package = {**files, **debug_classes(['bada'])}
        self.merged(package)
        cores.check_apk(self.app, files, False)
        self.merged({name: data for name, data in package.items() if name != kit.GPL})
        with self.assertRaisesRegex(ValueError, 'GPL-3.0.txt'):
            cores.check_apk(self.app, files, False)
        for name in ('assets/licenses/GP32-miniz.txt', 'assets/bada/runtime.zip',
                     'lib/arm64-v8a/libunicorn.so', 'lib/arm64-v8a/libgkmame.so'):
            self.merged({**package, name: b'private'})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, 'private component'):
                cores.check_apk(self.app, files, False)
            cores.check_apk(self.app, files, True)
        for name in (*files, 'lib/arm64-v8a/libabyssmre_portable.so',
                     'lib/x86/libabyssgp32_portable.so', 'assets/licenses/GP32-PORTABLE.txt'):
            self.merged({**package, name: b'wrong'})
            with self.subTest(name=name), self.assertRaises(ValueError):
                cores.check_apk(self.app, files, True)

    def test_unifont_travels_with_the_license(self):
        with patch.object(cores.mre, 'FILES', {'font': digest(b'font')}), patch.object(cores.sky, 'FILES', {}):
            folder = self.build / 'mre-portable/sources'
            runtime.write_files(folder, {'font': b'font'})
            files = cores.sources(['mre'])
            notice = 'portable/mre/mre-unifont.txt'
            self.assertIn(b'SIL OPEN FONT LICENSE', files.pop(notice))
            with self.assertRaisesRegex(ValueError, 'mre-unifont'):
                cores.sources(['mre'], archive=files)

    def test_source_archive_identity_selection_and_no_overwrite(self):
        source = {'src/arm7.h': b'test header', 'LICENSE': b'terms'}
        runtime.write_files(self.build / 'gp32-portable/sources', source)
        selected = ['gp32']
        with patch.object(cores.sky, 'FILES', {k: digest(v) for k, v in source.items()}):
            cores.export(selected, self.archive, None)
            entries = cores.verify_zip(selected, self.archive)
            self.assertEqual(len(entries), 2)
            copy = self.tmp / 'copy.zip'
            cores.export(selected, copy, None)
            self.assertEqual(self.archive.read_bytes(), copy.read_bytes())
            with self.assertRaises(FileExistsError):
                cores.export(selected, self.archive, None)
            for name in ('portable/gp32/src/arm7.h', 'portable/gp32/extra', 'guest.bin',
                         'portable/bada/shim.so', 'portable/GP32/LICENSE', 'portable'):
                self.merged({**entries, name: b'wrong'})
                with self.subTest(name=name), self.assertRaises(ValueError):
                    cores.verify_zip(selected, self.app)
            with ZipFile(self.archive) as archive:
                self.assertEqual(set(archive.namelist()), set(entries))


if __name__ == '__main__':
    unittest.main()
