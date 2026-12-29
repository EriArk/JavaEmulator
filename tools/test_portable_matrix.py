# SPDX-License-Identifier: GPL-3.0-only
import unittest
from unittest.mock import patch

import portable_matrix as audit


def build_config(extra=(), exclude=()):
    flags = audit.catalogue.tester_flags(audit.catalogue.ROOT / audit.catalogue.CATALOGUE)
    enabled = set(extra)
    for gates, _ in audit.SELECTIONS.values():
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
        self.assertEqual([s['module'] for s in totals['shelves'] if s['id'] == 52], ['gameking'])

    def test_rejects_disabled_shared_route(self):
        with self.assertRaisesRegex(ValueError, r'missing \[57\]'):
            audit.matrix(build_config(exclude=['WIZ_PROBE']))

    def test_rejects_private_leak(self):
        with self.assertRaisesRegex(ValueError, r'extra \[87\]'):
            audit.matrix(build_config(extra=['MOTOEZX_PROBE']))

    def test_fails_on_unassigned_module(self):
        with patch.dict(audit.SELECTIONS, {'unknown': ('TEST_PROBE', {900})}):
            with self.assertRaisesRegex(ValueError, 'Portable targets'):
                audit.matrix()


if __name__ == '__main__':
    unittest.main()
