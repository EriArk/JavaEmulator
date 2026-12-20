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

from museum_edition import ROOT, CARD_FIELDS, assemble, read

TOURS = ROOT / 'archive/guided-tours'


def encode(data):
    return base64.b64encode(data).decode('ascii')


def material(key, cover=None, edition=None):
    if edition is None:
        edition = assemble()
    cards = edition['cards']
    if cover and not key.startswith('tour-'):
        raise ValueError('Only tours have covers')
    if key in cards and 'note' in cards[key]:
        return cards[key]['device'], cards[key]['note']
    if key.startswith('card-'):
        card = cards[key[5:]]
        return card['device'], dict(id=key, **{k: card[k] for k in CARD_FIELDS if k in card})
    if key.startswith('photo-'):
        photos = {item['id']: item for item in read(TOURS / 'photos/credits.json')['photos']}
        photo = photos[key[6:]]
        raw = (TOURS / 'photos' / (photo['id'] + '.jpg')).read_bytes()
        if hashlib.sha256(raw).hexdigest() != photo['sha256']:
            raise ValueError('Photo does not match its credit record')
        return photo['subject'], dict(id=key, author=photo['author'], license=photo['license'],
                                      source=photo['sourcePage'], jpeg=encode(raw))
    if not re.fullmatch(r'tour-[0-9]{2,}', key):
        raise ValueError('Expected an exhibit note ID, card-ID, photo-ID or tour-NN')
    route = next(t for t in edition['catalog']['tours'] if t['id'] == key)
    doc = dict(route)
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
    limit = 256 * 1024 if 'notes' in doc else 2 * 1024 * 1024
    if len(payload) > limit:
        parser.error(f'The material exceeds {limit} bytes')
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
