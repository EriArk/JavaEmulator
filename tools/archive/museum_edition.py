#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Assemble the same offline Museum for Gradle, catalogue materials and the website.

No network, Git, timestamps or machine-dependent paths enter the edition ID.
Only the explicitly listed public texts and seven credited images are packaged.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path
from urllib.parse import urlsplit
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
CARD_FIELDS = ('device', 'year', 'maker', 'country', 'specs', 'copy', 'sources',
               'sourceLabels', 'sourceTopics', 'citations', 'sections', 'edition')
GAME_FIELDS = ('id', 'platform', 'version', 'title', 'author', 'license', 'source', 'sha256',
               'description', 'sources', 'sourceLabels', 'sourceTopics', 'imageCredit', 'notice', 'file')


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def encode(data, *, canonical=False):
    return json.dumps(data, ensure_ascii=False, sort_keys=canonical, separators=(',', ':')).encode()


def require(condition, message):
    if not condition:
        raise ValueError(message)


def index(items):
    result = {}
    for item in items:
        key = item['id']
        require(re.fullmatch('[a-z0-9]+(?:[.-][a-z0-9]+)*', key) and key not in result, f'Bad or duplicate ID {key}')
        result[key] = item
    return result


def check_copy(key, data, languages, fields):
    require(set(data) == languages, f'Wrong locales at {key}')
    for lang, words in data.items():
        for field in fields:
            value = words[field] if field else words
            require(isinstance(value, str) and value.strip() and '\ufffd' not in value, f'{key}: invalid {lang} {field}')


def sources(item):
    urls = item['sources']
    require(urls and len(set(urls)) == len(urls), f"Missing or duplicate source: {item['id']}")
    for url in urls:
        address = urlsplit(url)
        require(address.scheme == 'https' and address.hostname and not address.username
                and not re.search(r'\s', url), f"Invalid Museum link in {item['id']}: {url}")
    if 'sourceLabels' in item:
        labels = item['sourceLabels']
        require(len(urls) == len(labels) and all(s.strip() for s in labels), f"Unlabelled source: {item['id']}")


def check_topics(item, languages):
    topics = item['sourceTopics']
    require(set(topics) == set(languages), f"Missing topics in {item['id']}")
    for values in topics.values():
        require(len(values) == len(item['sources']) and all(isinstance(t, str) and t.strip() for t in values),
                f"Missing translated source summary in {item['id']}")


def check_sections(card, languages):
    check_topics(card, languages)
    key = card['id']
    used = set()

    def check_numbers(numbers):
        require(numbers and len(set(numbers)) == len(numbers) and
                all(type(i) is int and 1 <= i <= len(card['sources']) for i in numbers),
                f'{key}: citation outside reference list')
        used.update(numbers)

    for name in ('card', 'facts'):
        check_numbers(card['citations'][name])
    groups = []
    for section in card['sections']:
        kind = section['kind']
        if not groups or kind != groups[-1]:
            groups.append(kind)
        check_copy(key, section['copy'], languages, ['heading'])
        for copy in section['copy'].values():
            paragraphs = copy['paragraphs']
            require(paragraphs and len(paragraphs) == len(section['citations'])
                    and all(isinstance(p, str) and p.strip() and '\ufffd' not in p for p in paragraphs),
                    f'{key}: missing or unreferenced paragraph')
        for numbers in section['citations']:
            check_numbers(numbers)
    require(groups in (['object'], ['platform', 'device']), f'{key}: check section order')
    require('sourceLabels' in card and len(used) == len(card['sources']), f'{key}: orphan reference')


def translate(catalog, directory, languages):
    titles = index(catalog['groups'] + catalog['tours'])
    stops = index(stop for route in catalog['tours'] for stop in route['stops'])
    for path in sorted(directory.glob('*.json')):
        language = path.stem
        book = read(path)
        require(language in languages and language not in catalog['locales']
                and titles.keys() == book['titles'].keys() and stops.keys() == book['stops'].keys(),
                f'Tour translation mismatch: {path.name}')
        for key, title in book['titles'].items():
            titles[key]['title'][language] = title
        for key, copy in book['stops'].items():
            require(copy.keys() == stops[key]['copy']['en'].keys(), f'Incomplete stop: {key} ({language})')
            stops[key]['copy'][language] = copy
        catalog['locales'].append(language)
    require(set(catalog['locales']) == languages, 'Incomplete tour languages')
    for key, item in titles.items():
        check_copy(key, item['title'], languages, [None])
    for key, stop in stops.items():
        check_copy(key, stop['copy'], languages, ['title', 'narration'])


def cite_stop(stop, cards):
    require(stop['exhibits'] and all(key in cards for key in stop['exhibits']), f"Unknown exhibit: {stop['id']}")
    selected, topics = {}, {}
    # A transition may cite a second exhibit without changing the saved route or adding a navigation target.
    for ref in stop.get('citations', []):
        key, number = ref.rsplit(':', 1)
        n = int(number) - 1
        require(key in cards and 0 <= n < len(cards[key]['sources']), f"Invalid source {ref} on {stop['id']}")
        source = cards[key]
        url = source['sources'][n]
        selected[url] = source['sourceLabels'][n]
        topics[url] = {lang: row[n] for lang, row in source['sourceTopics'].items()}
    if not selected:
        # Legacy manuscripts only. Never spread a note from the last stop over the entire route.
        for key in stop['exhibits']:
            card = cards[key]
            for i, url in enumerate(card['sources']):
                selected[url] = card.get('sourceLabels', card['sources'])[i]
    stop['sources'] = list(selected)
    stop['sourceLabels'] = list(selected.values())
    if topics:
        stop['sourceTopics'] = {lang: [topics[url][lang] for url in selected] for lang in stop['copy']}
        check_topics(stop, stop['copy'])
    sources(stop)


def credit_index(root):
    entries = {}
    for line in (root / 'design-concepts/platform-stickers/README.md').read_text(encoding='utf-8').splitlines():
        cols = line.split('|')
        if len(cols) < 6:
            continue
        image = re.search(r'\(([^)]+\.webp)\)', cols[2])
        source = re.search(r'\]\((https?://.+)\)', cols[3])
        if image and source:
            entries[Path(image[1]).name] = (source[1], cols[4].strip())
    return entries



def shelf_names(root, languages, halls):
    """Keep the display names in Android resources. Include them in the edition fingerprint."""
    labels = {}
    for lang in languages:
        folder = 'values' if lang == 'en' else 'values-' + lang.replace('-', '-r')
        xml = ET.parse(root / 'app/src/main/res' / folder / 'archive.xml')
        values = {e.get('name'): ''.join(e.itertext()).replace("\\'", "'") for e in xml.findall('string')}
        shelf = {key: values['museum_' + key] for key in ['tours', 'halls', *['hall_' + h for h in halls]]}
        labels[lang] = dict(shelf, games=values['archive_games'])
    return labels

def assemble(root=ROOT, complete=False):
    history = root / 'archive/platform-history'
    tours = root / 'archive/guided-tours'
    vocabulary = read(history / 'localization.json')
    languages = set(vocabulary['locales'])
    catalog = read(tours / 'catalog.json')
    require(set(catalog['targetLocales']) == languages, 'History and tour languages differ')
    translate(catalog, tours / 'translations', languages)
    halls = read(history / 'halls.json')
    vocabulary['shelves'] = shelf_names(root, vocabulary['locales'], halls)
    assignment = {}
    for hall, members in halls.items():
        for key in members:
            require(key not in assignment, f'Duplicate hall assignment for {key}')
            assignment[key] = hall
    credits = credit_index(root)
    photos = index(read(tours / 'photos/credits.json')['photos'])
    cards = index(card for path in sorted(history.glob('0*.json')) for card in read(path)['cards'])
    require(cards.keys() == assignment.keys(), 'Unassigned exhibit or unknown hall member')
    require(photos.keys() <= cards.keys(), 'Unknown photograph subject')
    exhibits = []
    for key, card in sorted(cards.items()):
        check_copy(key, card['copy'], languages, ['headline', 'article'])
        sources(card)
        if 'sections' in card or complete:
            check_sections(card, languages)
        art = Path(card['image'])
        card['creditSource'], card['credit'] = credits[art.name]
        if key in photos:
            photo = photos[key]
            filename = key + '.jpg'
            data = (tours / 'photos' / filename).read_bytes()
            require(hashlib.sha256(data).hexdigest() == photo['sha256'], f'Incorrect photograph for {key}')
            card['photo'] = dict(file=filename, author=photo['author'], license=photo['license'],
                                 source=photo['sourcePage'], sha256=photo['sha256'])
        date = re.search('[12][0-9]{3}', card['year'])
        exhibits.append(dict(hall=assignment[key], sortYear=int(date[0]) if date else 2147483647,
                             id=key, device=card['device'], year=card['year'], maker=card['maker'],
                             country=card['country'], art=art.stem))
    for route in catalog['tours']:
        route.pop('manuscript', None)
        for stop in route['stops']:
            if complete:
                require(stop.get('citations'), f"Unaudited stop: {stop['id']}")
            cite_stop(stop, cards)
            # These are author instructions, not captions or playable downloads.
            stop.pop('playPromptEditorial', None)
            stop.pop('editorialNotes', None)
    for key in ('editorialStatus', 'date'):
        catalog.pop(key, None)
    games = [{k: game[k] for k in GAME_FIELDS if k in game}
             for game in read(root / 'archive/packages/baseline.json')['games']]
    for game in index(games).values():
        check_copy(game['id'], game['description'], languages, [None])
        if 'sources' in game:
            sources(game)
            check_topics(game, languages)
    edition = dict(cards=cards, catalog=catalog, vocabulary=vocabulary, exhibits=exhibits, halls=halls, games=games)
    digest = hashlib.sha256(encode(edition, canonical=True)).hexdigest()
    edition['edition'] = digest
    for doc in [catalog, vocabulary, *catalog['tours'], *cards.values()]:
        doc['edition'] = digest
    return edition


def assets(edition, root=ROOT):
    for key, card in edition['cards'].items():
        yield f'platform-history/{key}.json', encode(card)
        if 'photo' in card:
            filename = card['photo']['file']
            yield f'museum-photos/{filename}', (root / 'archive/guided-tours/photos' / filename).read_bytes()
    yield 'platform-history/localization.json', encode(edition['vocabulary'])
    yield 'platform-history/exhibits.json', encode(edition['exhibits'])
    yield 'guided-tours/catalog.json', encode(edition['catalog'])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=ROOT)
    parser.add_argument('--assets', type=Path, help='Empty Gradle asset destination')
    parser.add_argument('--json', type=Path, help='Lossless website import')
    parser.add_argument('--complete', action='store_true', help='Require the full editorial review')
    args = parser.parse_args()
    edition = assemble(args.root, args.complete)
    if args.assets:
        for filename, data in assets(edition, args.root):
            path = args.assets / filename
            path.parent.mkdir(exist_ok=True, parents=True)
            path.write_bytes(data)
    if args.json:
        args.json.write_bytes(encode(edition) + b'\n')
    print('Museum', edition['edition'], len(edition['cards']), 'exhibits,',
          len(edition['catalog']['tours']), 'tours,', len(edition['games']), 'game editions')


if __name__ == '__main__':
    main()
