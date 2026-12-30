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


class AndroidOutput(unittest.TestCase):
    def test_android_tools_check_the_same_file(self):
        with patch.object(subprocess, 'check_call') as call, \
                patch.object(subprocess, 'check_output', side_effect=[CERTS, BADGING]) as result:
            report = android.inspect('candidate.apk', ELEMENT)
        call.assert_called_once_with(['zipalign', '-c', '-p', '4', 'candidate.apk'])
        self.assertEqual([c.args[0] for c in result.call_args_list],
                         [['apksigner', 'verify', '--print-certs', 'candidate.apk'],
                          ['aapt', 'dump', 'badging', 'candidate.apk']])
        self.assertEqual(report['certificateSha256'], 'a' * 64)
        self.assertTrue(report['debug'])
        self.assertEqual(report['abi'], 'arm64-v8a')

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
                android.parse(BADGING.replace(before, after), CERTS, 354, 'test')

    def test_missing_ambiguous_or_invalid_signer(self):
        for signer in ['', CERTS + CERTS.replace('#1', '#2'), CERTS.replace('a' * 64, 'short')]:
            with self.subTest(signer=signer), self.assertRaises(ValueError):
                android.parse(BADGING, signer, 354, 'test')


if __name__ == '__main__':
    unittest.main()
