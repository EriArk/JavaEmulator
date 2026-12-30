# SPDX-License-Identifier: GPL-3.0-only
"""Offline regression checks for app update channel separation."""
import json
from pathlib import Path
import runpy
import sys
import tempfile
import unittest
from unittest.mock import patch

SIGN = runpy.run_path(str(Path(__file__).with_name('sign-catalogue.py')))
CHECK = SIGN['check_catalogue']
BASE = SIGN['ROOT'] / 'archive/packages/baseline.json'


class UpdateChannelTest(unittest.TestCase):
    def setUp(self):
        self.public = json.loads(BASE.read_bytes())
        package, cert = next(iter(SIGN['PUBLIC_APKS'].items()))
        self.public['updates'] = [dict(channel='public', package=package, certificate=cert,
                                       abi='arm64-v8a', minSdk=29, size=42, versionCode=999,
                                       version='fixture', sha256='1' * 64,
                                       url='https://example.invalid/public.apk',
                                       notes='https://example.invalid/notes')]
        self.offer = dict(self.public['updates'][0], channel='tester', url='https://example.invalid/test.apk')
        self.offer['package'], self.offer['certificate'] = next(iter(SIGN['TESTER_APKS'].items()))
        self.tester = dict(schemaVersion=1, version=1, games=[], updates=[self.offer])

    def test_legacy_packages_rejected_after_key_change(self):
        CHECK(self.public)
        for feed, tester in [(self.public, False), (self.tester, True)]:
            entry = feed['updates'][0]
            entry['package'] = entry['package'].replace('.app', '')
            with self.assertRaises(ValueError):
                CHECK(feed, tester=tester)

    def test_mixed_or_relabelled_feed(self):
        CHECK(self.tester, tester=True)
        self.public['updates'].append(self.offer)
        for channel in ('tester', 'public'):
            self.offer['channel'] = channel
            with self.assertRaises(ValueError):
                CHECK(self.public)
        with self.assertRaises(ValueError):
            CHECK(self.tester, tester=True)

    def test_wrong_signer_and_tester_content(self):
        self.public['updates'][0]['certificate'] = '0' * 64
        with self.assertRaises(ValueError):
            CHECK(self.public)
        with self.assertRaises(ValueError):
            CHECK(dict(self.tester, games=self.public['games'][:1]), tester=True)

    def test_wrong_catalogue_key_stops_before_signing_or_writing(self):
        with tempfile.TemporaryDirectory() as tmp:
            output = Path(tmp) / 'feed.json'
            output.write_bytes(b'previous')
            with patch.object(sys, 'argv', ['sign', str(BASE), str(output), '--key', 'unused']), \
                    patch('subprocess.check_output', return_value=b'other') as command, \
                    patch('sys.stderr'), self.assertRaises(SystemExit):
                SIGN['main']()
            command.assert_called_once()
            self.assertEqual(output.read_bytes(), b'previous')


if __name__ == '__main__':
    unittest.main()
