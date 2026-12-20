# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the actual localized Museum, including its individual download files."""
from copy import deepcopy
import hashlib
import json
from pathlib import Path
import runpy
import unittest
from tempfile import TemporaryDirectory

from museum_edition import (WEB_LANGUAGES, assemble, assets, check_sections, cite_stop,
                            encode, route_references, website)


class MuseumEditionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.book = assemble()
        cls.cards = cls.book['cards']
        cls.languages = set(cls.book['vocabulary']['locales'])
        cls.material = staticmethod(runpy.run_path(str(Path(__file__).with_name('museum-material.py')))['material'])

    def test_media_index_points_to_current_exhibits_and_evidence(self):
        root = Path(__file__).resolve().parents[2]
        index = json.loads((root / 'archive/guided-tours/media-sources.json').read_text(encoding='utf-8'))
        linked = {key for route in self.book['catalog']['tours'] for stop in route['stops']
                  for key in stop['exhibits']}
        self.assertEqual(set(index['exhibits']), linked)
        for key, media in index['exhibits'].items():
            record = media['historyRecord']
            with self.subTest(exhibit=key):
                self.assertEqual(record['id'], key)
                self.assertEqual(media['device'], self.cards[key]['device'])
                ledger = json.loads((root / record['evidence']).read_text(encoding='utf-8'))
                self.assertEqual(ledger['id'], key)
                self.assertEqual([r['url'] for r in ledger['references']], self.cards[key]['sources'])

    def test_reproducible(self):
        self.assertEqual(encode(self.book), encode(assemble()))

    def test_bundled_index_covers_the_exact_individual_downloads(self):
        items = json.loads(dict(assets(self.book))['platform-history/materials.json'])
        expected = {'card-' + key for key in self.cards}
        expected.update(key for key, card in self.cards.items() if 'note' in card)
        expected.update(tour['id'] for tour in self.book['catalog']['tours'])
        self.assertEqual(set(items), expected)
        for key, descriptor in items.items():
            _, doc = self.material(key, edition=self.book)
            data = json.dumps(doc, ensure_ascii=False, sort_keys=True, separators=(',', ':')).encode()
            self.assertEqual(descriptor, dict(size=len(data), sha256=hashlib.sha256(data).hexdigest()))

    def test_exhibit_notes_keep_their_own_sources_and_download_ids(self):
        note = self.cards['playdate']['note']
        self.assertEqual(set(note['notes']), self.languages)
        self.assertEqual(self.material('playdate', edition=self.book)[1], note)
        self.assertNotIn('note', self.material('card-playdate', edition=self.book)[1])
        self.assertNotIn(note['sources'][0], self.cards['playdate']['sources'])
        web = website(self.book)['cards']['playdate']['note']
        self.assertEqual(set(web['notes']), self.languages.union(WEB_LANGUAGES))
        for lang in WEB_LANGUAGES:
            self.assertNotEqual(web['notes'][lang], note['notes']['en'])
            self.assertEqual(len(web['sourceTopics'][lang]), len(note['sources']))

    def test_web_only_translations_preserve_the_app_and_its_evidence(self):
        before = encode(self.book)
        web = website(self.book)
        self.assertEqual(before, encode(self.book))
        self.assertEqual(web['edition'], self.book['edition'])
        self.assertNotEqual(web['edition'], web['webEdition'])
        self.assertEqual(web['webEdition'], website(self.book)['webEdition'])
        stop = next(r['stops'][1] for r in web['catalog']['tours'] if r['id'] == 'tour-07')
        for lang in WEB_LANGUAGES:
            self.assertNotIn(lang, self.languages)
            self.assertNotEqual(stop['copy']['en'], stop['copy'][lang])
            for i, ref in enumerate(stop['citations']):
                key, num = ref.split(':')
                self.assertEqual(stop['sourceTopics'][lang][i], web['cards'][key]['sourceTopics'][lang][int(num)-1])

    def test_packaged_and_downloaded_articles(self):
        bundle = dict(assets(self.book))
        for key, card in self.cards.items():
            self.assertEqual(card, json.loads(bundle[f'platform-history/{key}.json']))
            _, doc = self.material('card-' + key, edition=self.book)
            self.assertEqual(doc.pop('id'), 'card-' + key)
            self.assertEqual(doc.pop('edition'), self.book['edition'])
            self.assertEqual(doc, {k: card[k] for k in doc})
            for name in ('sections', 'citations', 'sourceLabels', 'sourceTopics', 'copy', 'sources', 'specs'):
                if name in card:
                    self.assertEqual(doc[name], card[name])
        for route in self.book['catalog']['tours']:
            _, doc = self.material(route['id'], edition=self.book)
            self.assertEqual(doc, route)
            for stop in route['stops']:
                self.assertNotIn('playPromptEditorial', stop)
                self.assertEqual(set(stop['copy']), self.languages)

    def test_two_stops_do_not_get_a_pooled_bibliography(self):
        first, second = next(route['stops'][:2] for route in self.book['catalog']['tours']
                             if route['id'] == 'tour-07')
        self.assertNotEqual(first['sources'], second['sources'])
        for stop in (first, second):
            expected = set()
            for ref in stop['citations']:
                key, number = ref.split(':')
                expected.add(self.cards[key]['sources'][int(number) - 1])
            self.assertEqual(expected, set(stop['sources']))
        for bad in ['doja:0', 'doja:999', 'missing:1']:
            with self.assertRaises(ValueError):
                cite_stop(dict(second, citations=[bad]), self.cards)

    def test_route_only_source_is_visible_only_on_its_own_stop(self):
        route = deepcopy(next(t for t in self.book['catalog']['tours'] if t['id'] == 'tour-07'))
        first, second = route['stops'][:2]
        first['citations'].append('tour-07:1')
        url = 'https://example.org/archive/194'
        record = dict(id=route['id'], stops={s['id']: dict(sources=list(s['citations']), supports='Claim')
                                            for s in route['stops']},
                      references=[dict(url=url, by='Author', title='Interview',
                                       topics={lang: lang + ' talk' for lang in self.languages})])
        with TemporaryDirectory() as folder:
            path = Path(folder) / 'archive/editorial/routes/tour-07.json'
            path.parent.mkdir(parents=True)
            path.write_bytes(encode(record))
            source = route_references(Path(folder), route, complete=True)
            for stop in (first, second):
                cite_stop(stop, self.cards, source)
            self.assertEqual(first['sources'][-1], url)
            self.assertEqual(first['sourceTopics']['ru'][-1], 'ru talk')
            self.assertNotIn(url, second['sources'])
            first['citations'].pop()
            with self.assertRaisesRegex(ValueError, 'Attribution mismatch'):
                route_references(Path(folder), route)
            record['stops'][first['id']]['sources'].pop()
            path.write_bytes(encode(record))
            with self.assertRaisesRegex(ValueError, 'Unused or missing'):
                route_references(Path(folder), route)

    def test_broken_reading(self):
        card = deepcopy(self.cards['doja'])
        card['sections'][0]['copy']['ru']['paragraphs'].pop()
        with self.assertRaises(ValueError):
            check_sections(card, self.languages)
        card = deepcopy(self.cards['doja'])
        card['citations']['facts'].append(1000000)
        with self.assertRaises(ValueError):
            check_sections(card, self.languages)


if __name__ == '__main__':
    unittest.main()
