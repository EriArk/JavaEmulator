# SPDX-License-Identifier: GPL-3.0-only
"""Tester distribution gates without a private APK."""
from collections import Counter
from io import BytesIO
import unittest
from zipfile import ZipFile

import verify_tester as tester


class CombinedTester(unittest.TestCase):
    def setUp(self):
        cat = tester.catalogue
        self.flags = cat.tester_flags(cat.ROOT / cat.CATALOGUE)
        self.ids = cat.registry(self.flags)[1]
        self.providers = Counter(tester.provider_classes(self.ids))

    def test_complete_inventory(self):
        shelves, count = tester.check_selection([self.flags], self.providers)
        self.assertEqual(set(shelves), self.ids)
        self.assertIn(61, shelves)
        self.assertEqual(count, len(self.providers))

    def test_update_assets_match_current_baseline(self):
        for changed in (None, 'catalogue-key.der', 'catalogue.signed.json'):
            with self.subTest(changed=changed), ZipFile(BytesIO(), 'w') as apk:
                for name in ('catalogue-key.der', 'catalogue.signed.json'):
                    path = tester.catalogue.ROOT / 'archive/packages' / name
                    apk.writestr('assets/archive/' + name, b'old' if name == changed else path.read_bytes())
                if changed:
                    with self.assertRaisesRegex(ValueError, 'update asset'):
                        tester.verify_update_assets(apk)
                else:
                    tester.verify_update_assets(apk)

    def test_without_siemens_is_not_a_tester(self):
        with self.assertRaisesRegex(ValueError, r'missing \[61\]'):
            tester.check_selection([dict(self.flags, PMB887X_PROBE=False)], self.providers)

    def test_feed_only_in_tester_and_exact_expected_bytes(self):
        sample = b'https://cloud.abysstail.art' + b'/index.php/s/TESTONLY/download\n'
        with ZipFile(BytesIO(), 'w') as apk:
            tester.check_tester_feed(apk, 'public')
            tester.check_tester_feed(apk, 'tester')
            with self.assertRaisesRegex(ValueError, 'Missing'):
                tester.check_tester_feed(apk, 'tester', sample)
            apk.writestr('assets/tester-feed.txt', sample)
            tester.check_tester_feed(apk, 'tester', sample)
            for candidate in ('public', None):
                with self.assertRaisesRegex(ValueError, 'unexpected'):
                    tester.check_tester_feed(apk, candidate)
            with self.assertRaisesRegex(ValueError, 'differs'):
                tester.check_tester_feed(apk, 'tester', sample.rstrip())

    def test_invalid_feed_fails_without_echoing_the_address(self):
        for data in (b'', b'http://example.org/TESTONLY', b'https://TESTONLY@host/',
                     b'https://example.org/', b'X' * 2049, b'\x00'):
            with ZipFile(BytesIO(), 'w') as apk:
                apk.writestr('assets/tester-feed.txt', data)
                with self.assertRaises(ValueError) as caught:
                    tester.check_tester_feed(apk, 'tester')
                self.assertNotIn('TESTONLY', str(caught.exception))

    def test_duplicate_or_missing_provider(self):
        for count in (0, 2):
            self.providers['pmb887x/PmbLibrary'] = count
            with self.subTest(count=count), self.assertRaisesRegex(ValueError, 'PmbLibrary'):
                tester.check_selection([self.flags], self.providers)

    def test_single_app_configuration(self):
        for configs in ([], [self.flags, self.flags]):
            with self.assertRaisesRegex(ValueError, 'BuildConfig'):
                tester.check_selection(configs, self.providers)


if __name__ == '__main__':
    unittest.main()
