# SPDX-License-Identifier: GPL-3.0-only
"""Focused Android output and ZIP checks. No SDK, APK, keys or device required."""
from io import BytesIO
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import joint_apk as android

ELEMENT = dict(versionCode=354, versionName='test')
BADGING = f"""package: name='{android.APP_ID}' versionCode='354' versionName='test' compileSdkVersion='34'
sdkVersion:'29'
targetSdkVersion:'34'
application-debuggable
native-code: 'arm64-v8a'
"""
CERTS = 'Signer #1 certificate SHA-256 digest: ' + 'a' * 64 + '\n'


TREE = """  E: manifest (line=1)
    E: application (line=2)
      A: android:appComponentFactory(0x0101057a)="io.github.eriark.abyssme.wp7.EngineFactory"
      E: activity (line=3)
        A: android:name(0x01010003)="io.github.eriark.abyssme.wp7.Wp7Launch"
        A: android:exported(0x01010010)=(type 0x12)0x0
      E: activity (line=4)
        A: android:name(0x01010003)="io.github.eriark.abyssme.wp7.runtime.Player"
        A: android:process(0x01010011)=":wp7" (Raw: ":wp7")
        A: android:exported(0x01010010)=(type 0x12)0x0
      E: receiver (line=5)
        A: android:name(0x01010003)="io.github.eriark.abyssme.wp7.Wp7Close"
        A: android:process(0x01010011)=":wp7"
        A: android:exported(0x01010010)=(type 0x12)0x0
      E: activity (line=6)
        A: android:name(0x01010003)="io.github.eriark.abyssme.thumby.ThumbyGameActivity"
        A: android:process(0x01010011)=":thumby"
        A: android:exported(0x01010010)=(type 0x12)0x0
      E: activity (line=7)
        A: android:name(0x01010003)="io.github.eriark.abyssme.thumby.ThumbyColorActivity"
        A: android:process(0x01010011)=":thumby_color"
        A: android:exported(0x01010010)=(type 0x12)0x0
      E: activity (line=8)
        A: android:name(0x01010003)="io.github.eriark.abyssme.espboy.EspboyActivity"
        A: android:process(0x01010011)=":espboy"
        A: android:exported(0x01010010)=(type 0x12)0x0
        E: meta-data (line=9)
          A: android:name(0x01010003)="io.github.eriark.abyssme.ignored.Key"
      E: service (line=10)
        A: android:name(0x01010003)="io.github.eriark.abyssme.aux.Host$Service"
      E: provider (line=11)
        A: android:name(0x01010003)="ru.playsoftware.j2meloader.config.LayoutExchange$Provider"
        A: android:authorities(0x01010018)="io.github.eriark.abyssme.jointcheck.debug.layouts"
        A: android:exported(0x01010010)=(type 0x12)0x0
        A: android:grantUriPermissions(0x0101001b)=(type 0x12)0xffffffff
      E: activity (line=12)
        A: android:name(0x01010003)="ru.playsoftware.j2meloader.config.LayoutExchange$Receive"
        A: android:exported(0x01010010)=(type 0x12)0xffffffff
        E: intent-filter (line=13)
          E: action (line=14)
            A: android:name(0x01010003)="android.intent.action.VIEW"
          E: action (line=15)
            A: android:name(0x01010003)="android.intent.action.SEND"
          E: category (line=16)
            A: android:name(0x01010003)="android.intent.category.DEFAULT"
          E: data (line=17)
            A: android:mimeType(0x01010026)="application/vnd.abyssme.layout+json"
"""


class WebOsAssets(unittest.TestCase):
    def setUp(self):
        work = TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.assets = Path(work.name)
        self.bridge = {'assets/webos/mojo.js': b'mojo', 'assets/licenses/webos-art.txt': b'credit'}
        for name, data in self.bridge.items():
            source = self.assets / name.removeprefix('assets/')
            source.parent.mkdir()
            source.write_bytes(data)

    def check(self, entries):
        archive = BytesIO()
        with ZipFile(archive, 'w') as package:
            package.writestr('assets/webos/enyo/build/enyo-build.js', b'enyo')
            package.writestr('assets/licenses/other.txt', b'other')
            for name, data in entries:
                package.writestr(name, data)
        android.check_webos(archive, self.assets)

    def test_bridge_with_staged_framework_and_unrelated_assets(self):
        self.check(self.bridge.items())

    def test_missing_empty_stale_or_duplicate_bridge_file(self):
        for name, data in self.bridge.items():
            for changed in (None, b'', data.upper()):
                entries = self.bridge.copy()
                if changed is None:
                    del entries[name]
                else:
                    entries[name] = changed
                with self.subTest(name=name, changed=changed), self.assertRaisesRegex(ValueError, name):
                    self.check(entries.items())
            with self.subTest(duplicate=name), self.assertWarns(UserWarning), self.assertRaisesRegex(ValueError, name):
                self.check([*self.bridge.items(), (name, data)])

    def test_desktop_applet_is_excluded_even_below_enyo(self):
        for folder in ('assets/webos/', 'assets/webos/enyo/lib/'):
            with self.subTest(folder=folder), self.assertRaisesRegex(ValueError, 'webOSconnect_1_3.jar'):
                self.check([*self.bridge.items(), (folder + 'webOSconnect_1_3.jar', b'd')])


class AndroidOutput(unittest.TestCase):
    def test_android_tools_check_the_same_file(self):
        with patch.object(android, 'check_webos') as bridge, patch.object(subprocess, 'check_call') as call, \
                patch.object(subprocess, 'check_output', side_effect=[CERTS, BADGING, TREE]) as result:
            report = android.inspect('candidate.apk', ELEMENT)
        call.assert_called_once_with(['zipalign', '-c', '-p', '4', 'candidate.apk'])
        bridge.assert_called_once_with('candidate.apk')
        self.assertEqual([c.args[0] for c in result.call_args_list],
                         [['apksigner', 'verify', '--print-certs', 'candidate.apk'],
                          ['aapt', 'dump', 'badging', 'candidate.apk'],
                          ['aapt', 'dump', 'xmltree', 'candidate.apk', 'AndroidManifest.xml']])
        self.assertEqual(report['appComponentFactory'], android.FACTORY)
        self.assertEqual(report['certificateSha256'], 'a' * 64)
        self.assertTrue(report['debug'])
        self.assertEqual(report['abi'], 'arm64-v8a')

    def test_merged_wp7_components_are_present_private_and_in_the_right_process(self):
        for before, after in [('EngineFactory', 'OtherFactory'), ('Wp7Launch', 'OtherLaunch'),
                              ('runtime.Player', 'runtime.Open'), ('Wp7Close', 'OtherReceiver'),
                              ('0x12)0x0', '0x12)0xffffffff'), ('E: receiver', 'E: activity'),
                              ('":wp7" (Raw:', '":other" (Raw:'),
                              ('E: activity (line=4)', '  E: activity (line=4)')]:
            with self.subTest(change=before), self.assertRaisesRegex(ValueError, 'WP7'):
                android.check_manifest(TREE.replace(before, after))
        with self.assertRaisesRegex(ValueError, 'WP7'):
            android.check_manifest(TREE + TREE[TREE.index('      E: receiver'):])

    def test_boards_require_private_processes_and_only_direct_components_count(self):
        names = android.check_manifest(TREE)
        self.assertEqual(names, ['aux/Host$Service', 'espboy/EspboyActivity', 'thumby/ThumbyColorActivity',
                                 'thumby/ThumbyGameActivity', 'wp7/Wp7Close', 'wp7/Wp7Launch', 'wp7/runtime/Player'])
        for before, after in [('ThumbyGameActivity', 'Other'), (':thumby_color', ':thumby'),
                              (':espboy"', ':espboy"\n        A: android:enabled(0x0101000e)=(type 0x12)0x0'),
                              ('0x0\n        E: meta-data', '0xffffffff\n        E: meta-data')]:
            with self.subTest(change=before), self.assertRaisesRegex(ValueError, 'board'):
                android.check_manifest(TREE.replace(before, after))

    def test_layout_import_filter_and_private_sharing(self):
        for before, after in [('debug.layouts', 'debug.files'), ('grantUriPermissions', 'unused'),
                              ('Provider"', 'Other"'), ('Receive"', 'Missing"'),
                              ('0xffffffff\n        E: intent-filter', '0x0\n        E: intent-filter'),
                              ('action.VIEW', 'action.MAIN'), ('category.DEFAULT', 'category.OTHER'),
                              ('layout+json', 'layout+xml'),
                              ('          E: action (line=15)', '        E: intent-filter\n          E: action')]:
            with self.subTest(change=before), self.assertRaisesRegex(ValueError, 'layout'):
                android.check_manifest(TREE.replace(before, after))

    def test_bad_signature_never_resolves_to_a_report(self):
        with patch.object(subprocess, 'check_call'), \
                patch.object(subprocess, 'check_output', side_effect=subprocess.CalledProcessError(1, 'apksigner')):
            with self.assertRaises(subprocess.CalledProcessError):
                android.inspect('candidate.apk', ELEMENT)

    def test_variant_or_version_mismatch(self):
        for before, after in [('jointcheck', 'dingoocheck'), ('application-debuggable', ''),
                              ('354', '355'), ("'test'", "'changed'"), ("'29'", "'30'"),
                              ("'34'", "'35'"), ('arm64-v8a', 'x86'), ("'arm64-v8a'", "'arm64-v8a' 'x86'"),
                              ('native-code:', "native-code: 'x86'\nnative-code:")]:
            with self.subTest(change=before), self.assertRaises(ValueError):
                android.parse(BADGING.replace(before, after), CERTS, 354, 'test', TREE)

    def test_missing_ambiguous_or_invalid_signer(self):
        for signer in ['', CERTS + CERTS.replace('#1', '#2'), CERTS.replace('a' * 64, 'short')]:
            with self.subTest(signer=signer), self.assertRaises(ValueError):
                android.parse(BADGING, signer, 354, 'test', TREE)


if __name__ == '__main__':
    unittest.main()
