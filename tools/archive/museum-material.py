#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Export independently signed catalogue entries from the Museum's editorial sources."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
from urllib.parse import urlsplit

from museum_edition import ROOT, assemble, read, readings, download_bytes

TOURS = ROOT / 'archive/guided-tours'


def encode(data):
    return base64.b64encode(data).decode('ascii')


def material(key, cover=None, edition=None):
    if edition is None:
        edition = assemble()
    if cover and not key.startswith('tour-'):
        raise ValueError('Only tours have covers')
    if key.startswith('photo-'):
        photos = {item['id']: item for item in read(TOURS / 'photos/credits.json')['photos']}
        photo = photos[key[6:]]
        raw = (TOURS / 'photos' / (photo['id'] + '.jpg')).read_bytes()
        if hashlib.sha256(raw).hexdigest() != photo['sha256']:
            raise ValueError('Photo does not match its credit record')
        return photo['subject'], dict(id=key, author=photo['author'], license=photo['license'],
                                      source=photo['sourcePage'], jpeg=encode(raw))
    for title, item in readings(edition):
        if item['id'] == key:
            doc = dict(item)
            if cover:
                doc['cover'] = encode(cover.read_bytes())
            return title, doc
    raise ValueError('Expected an exhibit note ID, card-ID, photo-ID or tour-NN')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('id')
    parser.add_argument('directory', type=Path)
    parser.add_argument('--cover', type=Path, help='3:2 WebP for a new or re-illustrated tour')
    parser.add_argument('--url', help='Immutable HTTPS URL for the exported JSON')
    args = parser.parse_args()
    title, doc = material(args.id, args.cover)
    payload = download_bytes(doc)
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
