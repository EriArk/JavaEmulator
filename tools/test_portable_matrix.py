# SPDX-License-Identifier: GPL-3.0-only
import unittest
from unittest.mock import patch

import portable_matrix as audit


def build_config(extra=(), exclude=(), pmb=False):
    flags = audit.catalogue.tester_flags(audit.catalogue.ROOT / audit.catalogue.CATALOGUE)
    flags.update(GP32_PORTABLE=True, GP2X_PORTABLE=True, ZODIAC_PORTABLE=True, WP7_PORTABLE=True, NOKIAGEOS_PORTABLE=True)
    enabled = {'GP32_PORTABLE', 'GP2X_PORTABLE', 'ZODIAC_PORTABLE', 'WP7_PORTABLE', 'NOKIAGEOS_PORTABLE', *extra}
    flags.update(PMB887X_PORTABLE=False)
    if pmb:
        enabled = {'PMB887X_PORTABLE', 'PMB887X_PROBE', *extra}
    else:
        for core, (gates, _) in audit.SELECTIONS.items():
            if core != audit.portable_cores.PMB:
                enabled.update(gates.split())
    enabled.difference_update(exclude)
    return '\n'.join(f"public static final boolean {key} = {str(key in enabled).lower()};" for key in flags)


class Matrix(unittest.TestCase):
    def test_disjoint_inventory(self):
        totals = audit.matrix(build_config())
        ids = [item['id'] for item in totals['shelves']]
        self.assertEqual(ids, sorted(set(ids)))
        self.assertEqual(totals['replacements'], [73])
        self.assertNotIn(73, ids)
        self.assertEqual(totals['additional'], totals['tester'] - totals['public'])
        self.assertEqual(totals['candidates'] + totals['remaining'], len(ids))
        self.assertEqual([s['id'] for s in totals['shelves'] if s['module'] == 'gp2x'], [56, 57, 58])
        for shelf in (52, 53):
            self.assertEqual([s['module'] for s in totals['shelves'] if s['id'] == shelf], ['gameking'])

    def test_dedicated_siemens_selection(self):
        counts = audit.matrix(build_config(), build_config(pmb=True))
        self.assertEqual(counts['separate_candidates'], [61])
        self.assertEqual(counts['candidates'], counts['shared_candidates'] + 1)
        self.assertEqual([s['id'] for s in counts['shelves'] if s['target'] == 'pmb'], [61])
        for bad in (build_config(pmb=True, exclude=['PMB887X_PORTABLE']),
                    build_config(pmb=True, exclude=['PMB887X_PROBE']),
                    build_config(pmb=True, extra=['GP32_PROBE']),
                    build_config(pmb=True, extra=['MAME_HANDHELDS_PROBE'])):
            with self.assertRaises(ValueError):
                audit.matrix(pmb_config=bad)
        with self.assertRaisesRegex(ValueError, 'PMB887X_PORTABLE'):
            audit.matrix(build_config(extra=['PMB887X_PORTABLE']))

    def test_rejects_disabled_shared_route(self):
        with self.assertRaisesRegex(ValueError, r'missing \[57\]'):
            audit.matrix(build_config(exclude=['WIZ_PROBE']))

    def test_rejects_partial_wince_selection(self):
        for flag, shelf in [('POCKETPC_PROBE', 22), ('GIZMONDO_PROBE', 23)]:
            with self.subTest(flag=flag), self.assertRaisesRegex(ValueError, rf'missing \[{shelf}\]'):
                audit.matrix(build_config(exclude=[flag]))

    def test_rejects_private_routes_on_visible_shelves(self):
        for flag in ('GP32_PORTABLE', 'GP2X_PORTABLE', 'ZODIAC_PORTABLE', 'WP7_PORTABLE', 'NOKIAGEOS_PORTABLE'):
            with self.subTest(flag=flag), self.assertRaisesRegex(ValueError, flag):
                audit.matrix(build_config(exclude=[flag]))

    def test_rejects_mame_even_when_shelves_are_unchanged(self):
        with self.assertRaisesRegex(ValueError, 'MAME_HANDHELDS_PROBE'):
            audit.matrix(build_config(extra=['MAME_HANDHELDS_PROBE']))

    def test_rejects_partial_phone_selection(self):
        for flag, ids in [('NOKIAGEOS_PROBE', '62'), ('WP7_PROBE', '66'), ('LINUX_PHONE_PROBE', '63, 64'), ('MOTOEZX_PROBE', '87'), ('MOTOMAGX_PROBE', '88')]:
            with self.subTest(flag=flag), self.assertRaisesRegex(ValueError, rf'missing \[{ids}\]'):
                audit.matrix(build_config(exclude=[flag]))

    def test_rejects_private_leak(self):
        with self.assertRaisesRegex(ValueError, r'extra \[61\]'):
            audit.matrix(build_config(extra=['PMB887X_PROBE']))

    def test_fails_on_unassigned_module(self):
        with patch.dict(audit.SELECTIONS, {'unknown': ('TEST_PROBE', {900})}):
            with self.assertRaisesRegex(ValueError, 'Portable targets'):
                audit.matrix()


if __name__ == '__main__':
    unittest.main()
