# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the actual localized Museum, including its individual download files."""
from copy import deepcopy
import json
from pathlib import Path
import runpy
import unittest

from museum_edition import assemble, assets, check_sections, cite_stop, encode, website, WEB_LANGUAGES


class MuseumEditionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.book = assemble()
        cls.cards = cls.book['cards']
        cls.languages = set(cls.book['vocabulary']['locales'])
        cls.material = staticmethod(runpy.run_path(str(Path(__file__).with_name('museum-material.py')))['material'])

    def test_reproducible(self):
        self.assertEqual(encode(self.book), encode(assemble()))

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
