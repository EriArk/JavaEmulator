# SPDX-License-Identifier: GPL-3.0-only
"""Offline regression checks. All mutations use in-memory text."""
from contextlib import redirect_stdout
import io
import json
from pathlib import Path
import unittest
from unittest.mock import patch

import audit


class ResourceChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.src = audit.Sources()
        cls.report = audit.audit(cls.src)
        cls.shelves = {s['id']: s for s in cls.report['shelves']}
        cls.tsv = cls.src.read(audit.ROUTES)

    def test_all_shelves_and_baselines(self):
        published = json.loads(self.src.read(audit.DATA / 'published.json'))
        for edition, expected in [('arm64', published['arm64']), ('armv7', published['armv7']),
                                  ('tester', list(range(1, 91)))]:
            ids = [i for i, s in self.shelves.items() for r in s['routes'] if edition in r['editions']]
            self.assertEqual(ids, expected, edition)
        self.assertEqual(self.report['editionTags'], {
            'arm64': published['tag'], 'tester': published['tag'], 'armv7': published['armv7_release']['tag']})
        self.assertEqual(len(self.shelves), len(self.report['shelves']))
        self.assertEqual(sum(len(s['routes']) for s in self.shelves.values()), 126)
        self.assertTrue(all(r['evidence'] for s in self.shelves.values() for r in s['routes']))
        self.assertTrue(all(p['key'].startswith('planned-') for p in self.report['planned']))

    def test_rc13_selects_one_engine_per_shelf(self):
        independent = {i for _, ids in audit.portable_matrix.SELECTIONS.values() for i in ids}
        self.assertEqual(len(independent), 32)
        for i in independent:
            base, chosen = self.shelves[i]['routes']
            self.assertEqual(base['editions'], ['debug'], i)
            self.assertEqual(chosen['selection'], 'matrix', i)
            self.assertEqual(set(chosen['editions']), {'tester'} if i == 61 else {'arm64', 'tester'}, i)
        for i, selector in [(22, 'winceCore=portable'), (23, 'winceCore=portable'), (61, 'pmbCore=portable'),
                            (67, 'badaCore=osp'), (73, 'exenCore=portable')]:
            flags = self.shelves[i]['routes'][1]['flags']
            self.assertIn(selector, flags)
            if i in (22, 23):
                self.assertEqual(flags, ['gizmondoProbe=true', selector])

    def test_private_formats_are_outside_the_tester(self):
        for i in (18, 40, 47, 65):
            base, extra = self.shelves[i]['routes']
            self.assertEqual(set(base['editions']), {'arm64', 'tester'}, i)
            self.assertEqual((extra['selection'], extra['editions']), ('extra', ['debug']), i)

    def test_missing_or_duplicate_selection_cannot_balance_the_totals(self):
        base, chosen = self.shelves[49]['routes']
        duplicate = dict(base, editions=['tester'])
        other = self.shelves[61]
        for routes, expected, error in [([base], {49}, 'missing'),
                                        ([duplicate, chosen], {49}, 'Duplicate'),
                                        ([duplicate, chosen], {49, 61}, 'missing')]:
            with self.subTest(error=error, expected=expected), self.assertRaisesRegex(ValueError, error):
                audit.edition_counts([dict(id=49, routes=routes)], {'tester': expected})
        swapped = [dict(id=49, routes=[chosen, base]), other]
        self.assertEqual(audit.edition_counts(swapped, {'tester': {49, 61}}),
                         {'tester': {'none': 1, 'required': 1}})

    def test_counts_and_display_use_the_selected_routes(self):
        arm64 = dict(none=57, required=23, conditional=4, optional=2, override=2, companion=1)
        self.assertEqual(self.report['counts'], dict(arm64=arm64, armv7={'none': 2},
                                                     tester=dict(arm64, required=24)))
        out = io.StringIO()
        with redirect_stdout(out):
            audit.display(self.report, [47, 49, 61, 67, 73])
        text = out.getvalue()
        self.assertIn('arm64 89 companion=1 conditional=4 none=57 optional=2 override=2 required=23', text)
        self.assertIn('tester 90 companion=1 conditional=4 none=57 optional=2 override=2 required=24', text)
        self.assertIn('armv7 2 none=2 v1.0.0-rc.11', text)
        self.assertIn('Shared ARM64 (portable and OSP) 31 IDs', text)
        self.assertIn('Tester-only PMB 1 ID 61', text)
        self.assertIn('Private formats 4 IDs 18 40 47 65', text)
        self.assertNotIn(self.shelves[47]['dependency'], text)
        self.assertIn('extra debug [none / -]', text)
        self.assertIn('portable tester arm64 zodiacProbe=true zodiacCore=portable [none / -]', text)
        self.assertIn('pmb tester pmb887xProbe=true pmbCore=portable [required / image]', text)
        self.assertIn('portable tester arm64 badaProbe=true badaCore=osp', text)
        self.assertIn('portable tester arm64 exenProbe=true exenCore=portable [required / setup]', text)

    def test_candidate_drift_with_unchanged_shelf_inventory(self):
        overlay = 'engines/handheld/preview.gradle'
        builder = 'tools/remote-build/container-build.sh'
        for file, old, new in [
            (overlay, "'PMB887X_PORTABLE', 'true'", "'PMB887X_PORTABLE', 'false'"),
            (overlay, "if (tester) {", "if (production) {"),
            (overlay, "'GP2X_PORTABLE'", "'WEBOS_PDK_PROBE'"),
            (overlay, "'BADA_OSP'", "'BADA_OSP', 'BADA_MARMALADE'"),
            ('app/build.gradle', "'PMB887X_PROBE', 'false'", "'PMB887X_PROBE', 'true'"),
            (builder, '-PexenCore=portable', '-PexenCore=handyplay'),
            (builder, '-PbadaCore=osp', '-PbadaCore=both'),
            ('settings.gradle', "if (tester) probes.add('pmb887x')", "probes.add('pmb887x')"),
        ]:
            path = Path(file)
            before = self.src.read(path)
            self.assertIn(old, before)
            with self.subTest(old=old), patch.dict(self.src.text, {path: before.replace(old, new, 1)}):
                with self.assertRaises(ValueError):
                    audit.check_candidates(self.src, self.report['shelves'])

    def test_player_is_distinct_from_engine_and_game(self):
        for i, expected in {
            18: ['none', 'none'], 41: ['none', 'none'], 44: ['companion'],
            47: ['required', 'none'], 49: ['conditional', 'none'], 57: ['none', 'none'],
            61: ['image', 'required'], 62: ['required', 'required'], 66: ['none', 'none'],
            69: ['override', 'override'], 73: ['required', 'required'],
        }.items():
            self.assertEqual([r['player'] for r in self.shelves[i]['routes']], expected, i)
        self.assertIsNone(self.shelves[47]['routes'][1]['hint'])
        self.assertFalse(self.shelves[49]['routes'][1]['hint'])
        self.assertIn('gp2xCore=portable', self.shelves[88]['routes'][1]['flags'])

    def test_separate_build_targets_and_required_files(self):
        targets = {i: r['buildTarget'] for i, s in self.shelves.items()
                   for r in s['routes'] if 'buildTarget' in r}
        self.assertEqual([i for i, name in targets.items() if name == 'pmb'], [61])
        self.assertEqual(targets[62], 'portable')
        self.assertEqual(targets[73], 'portable')
        for i in (48, 59, 62, 68, 73, 77, 78, 79, 89):
            for route in self.shelves[i]['routes']:
                self.assertEqual((route['player'], route['entry']), ('required', 'setup'))

    def test_shared_setup_and_backup_review(self):
        lifecycle = self.report['lifecycle']
        self.assertEqual(lifecycle['setup'], [15, 28, 29, 32, 43, 48, 52, 53, 59, 62, 68, 73, 76, 77, 78, 79, 89])
        esp, = self.shelves[32]['routes']
        self.assertEqual((esp['player'], esp['entry']), ('conditional', 'setup'))
        self.assertEqual(set(lifecycle['firmwareDirectories']), {47, 48, 49})
        self.assertEqual(len(lifecycle['firmwareBackup']), 5)

    def test_bbk_model_picker(self):
        route, = self.shelves[76]['routes']
        self.assertEqual((route['player'], route['entry'], route['hint']),
                         ('required', 'setup', 'R.string.platform_files_bbk'))
        refs = audit.rules(self.tsv, set(self.shelves))[76, 'base']['evidence']
        for name, call in [('AppsListFragment', 'pickHandheldFiles(76, true, model)'),
                           ('SetupDialog', 'provider.installSystemFile(context, file, model)'),
                           ('SetupDialog', 'job.pickerModel = model;')]:
            path = audit.APP / (name + '.java')
            broken = self.src.read(path).replace(call, call.replace('model', 'null'))
            with self.subTest(name=name), patch.dict(self.src.text, {path: broken}):
                with self.assertRaisesRegex(ValueError, 'Review source locator'):
                    self.src.evidence(refs, Path('engines/bbk/host/BbkLibrary.java'))

    def test_missing_firmware_restore_policy(self):
        src = audit.Sources()
        path = audit.CAT / 'HandheldBackup.java'
        src.text[path] = src.read(path).replace('"psion", "newton", "zodiac"', '"psion", "newton"')
        with self.assertRaisesRegex(ValueError, 'Firmware backup policy'):
            audit.lifecycle(src, self.report['shelves'])

    def test_release_gate_removed(self):
        matrix = audit.portable_matrix
        gates = matrix.release_gates(self.src.read('settings.gradle'), self.src.read('app/build.gradle'))
        with patch.object(matrix, 'release_gates', return_value=gates - {'GNEX_PROBE'}):
            with self.assertRaisesRegex(ValueError, 'ARM64 public selection'):
                audit.source_selection(self.src)

    def test_incomplete_duplicate_and_unknown_rows(self):
        header, first, rest = self.tsv.split('\n', 2)
        for bad in (header + '\n' + rest, self.tsv + first + '\n',
                    self.tsv + '999' + first[1:] + '\n'):
            with self.assertRaises(ValueError):
                audit.rules(bad, set(self.shelves))

    def test_obsolete_locator(self):
        with self.assertRaisesRegex(ValueError, 'Review source locator'):
            self.src.evidence('catalog/ExternalLibrary.java#noSuchImportMethod(', None)

    def test_missing_picker_or_wrong_legacy_route(self):
        rows = audit.rules(self.tsv, set(self.shelves))
        hints = audit.system_hints(self.src)
        for i, key in [(73, 'base'), (49, 'zodiacCore=portable')]:
            with self.assertRaisesRegex(ValueError, 'System hint mismatch'):
                audit.check_route(i, rows[i, key], self.shelves[i]['catalogue'],
                                  {49: hints[48]}, None, self.src)

    def test_wrong_engine_selector(self):
        p = Path(self.shelves[56]['routes'][0]['evidence'][0].split(':')[0])
        with self.assertRaises(ValueError):
            audit.alternative(self.src, 56, 'noSuchCore=portable', p, 'gp2x')
        with self.assertRaises(ValueError):
            audit.alternative(self.src, 56, 'nokiaCore=portable', p, 'gp2x')

    def test_wrong_archive_owner_path_or_digest(self):
        path = Path('archive/packages/baseline.json')
        original = self.src.read(path)
        for field, value in [('platform', 30), ('override', '../bootrom.bin'), ('sha256', '0' * 64)]:
            payload = json.loads(original)
            item = next(d for d in payload['systemResources'] if d['platform'] == 69)
            item[field] = value
            with patch.dict(self.src.text, {path: json.dumps(payload)}):
                with self.assertRaises(ValueError):
                    audit.archive(self.src)


if __name__ == '__main__':
    unittest.main()
