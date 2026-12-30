# SPDX-License-Identifier: GPL-3.0-only
"""Focused Android tool result checks. No SDK, APK, keys or device required."""
import subprocess
import unittest
from unittest.mock import patch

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
"""


class AndroidOutput(unittest.TestCase):
    def test_android_tools_check_the_same_file(self):
        with patch.object(subprocess, 'check_call') as call, \
                patch.object(subprocess, 'check_output', side_effect=[CERTS, BADGING, TREE]) as result:
            report = android.inspect('candidate.apk', ELEMENT)
        call.assert_called_once_with(['zipalign', '-c', '-p', '4', 'candidate.apk'])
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
