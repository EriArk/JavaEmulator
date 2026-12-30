# SPDX-License-Identifier: GPL-3.0-only
"""Tester distribution gates without a private APK."""
from collections import Counter
import unittest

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

    def test_without_siemens_is_not_a_tester(self):
        with self.assertRaisesRegex(ValueError, r'missing \[61\]'):
            tester.check_selection([dict(self.flags, PMB887X_PROBE=False)], self.providers)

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
