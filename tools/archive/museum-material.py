#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Export independently signed catalogue entries from the Museum's editorial sources."""
import argparse
import base64
import hashlib
import json
import re
from pathlib import Path
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[2]
TOURS = ROOT / 'archive/guided-tours'


def read(path):
    return json.loads(path.read_text(encoding='utf-8'))


def encode(data):
    return base64.b64encode(data).decode('ascii')


def material(key, cover=None):
    cards = {card['id']: card for file in sorted((ROOT / 'archive/platform-history').glob('0*.json'))
             for card in read(file)['cards']}
    if cover and not key.startswith('tour-'):
        raise ValueError('Only tours have covers')
    if key.startswith('card-'):
        card = cards[key[5:]]
        return card['device'], dict(id=key, copy=card['copy'], sources=card['sources'])
    if key.startswith('photo-'):
        photos = {item['id']: item for item in read(TOURS / 'photos/credits.json')['photos']}
        photo = photos[key[6:]]
        raw = (TOURS / 'photos' / (photo['id'] + '.jpg')).read_bytes()
        if hashlib.sha256(raw).hexdigest() != photo['sha256']:
            raise ValueError('Photo does not match its credit record')
        return photo['subject'], dict(id=key, author=photo['author'], license=photo['license'],
                                      source=photo['sourcePage'], jpeg=encode(raw))
    if not re.fullmatch(r'tour-[0-9]{2,}', key):
        raise ValueError('Expected card-ID, photo-ID or tour-NN')
    catalog = read(TOURS / 'catalog.json')
    route = {entry['id']: entry for entry in catalog['tours']}[key]
    doc = dict(id=key, group=route['group'], title=route['title'], stops=[])
    books = {p.stem: read(p) for p in (TOURS / 'translations').glob('*.json')}
    for lang, book in books.items():
        doc['title'][lang] = book['titles'][key]
    extras = [url for stop in route['stops'] for note in stop.get('editorialNotes', [])
              if note.startswith('**Additional source') for url in re.findall(r'https?://[^\s<>]+', note)]
    for stop in route['stops']:
        copy = stop['copy']
        for lang, book in books.items():
            copy[lang] = book['stops'][stop['id']]
        sources = [url for ref in stop['exhibits'] for url in cards[ref]['sources']]
        sources = list(dict.fromkeys(sources + extras))
        if not sources or any(urlsplit(url).scheme != 'https' or not urlsplit(url).hostname for url in sources):
            raise ValueError(f"Check source URLs for {stop['id']}")
        doc['stops'].append(dict(id=stop['id'], exhibits=stop['exhibits'], copy=copy, sources=sources))
    if cover:
        doc['cover'] = encode(cover.read_bytes())
    return doc['title']['en'], doc


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('id')
    parser.add_argument('directory', type=Path)
    parser.add_argument('--cover', type=Path, help='3:2 WebP for a new or re-illustrated tour')
    parser.add_argument('--url', help='Immutable HTTPS URL for the exported JSON')
    args = parser.parse_args()
    title, doc = material(args.id, args.cover)
    payload = json.dumps(doc, ensure_ascii=False, sort_keys=True, separators=(',', ':')).encode('utf-8')
    if len(payload) > 2 * 1024 * 1024:
        parser.error('The material exceeds 2 MiB')
    if args.url and (urlsplit(args.url).scheme != 'https' or not urlsplit(args.url).hostname):
        parser.error('Expected an HTTPS URL')
    args.directory.mkdir(exist_ok=True, parents=True)
    path = args.directory / (args.id + '.json')
    path.write_bytes(payload)
    record = dict(id=args.id, title=title, size=len(payload), sha256=hashlib.sha256(payload).hexdigest())
    if args.url:
        record['url'] = args.url
    print(json.dumps(record, ensure_ascii=False))


if __name__ == '__main__':
    main()
