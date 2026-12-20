#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare a pinned Museum edition with packaged bytes and imported web sources."""
import argparse
import base64
import json
from pathlib import Path
from zipfile import ZipFile

from museum_edition import ROOT, assemble, assets, read, require, website


def compare_apk(book, path):
    with ZipFile(path) as apk:
        expected = dict(assets(book))
        expected["guided-tours/cover-layout.json"] = (ROOT / "app/src/main/assets/guided-tours/cover-layout.json").read_bytes()
        bundled = [k[7:] for k in apk.namelist() if k.startswith(
            ('assets/platform-history/', 'assets/guided-tours/', 'assets/museum-photos/')) and not k.endswith('/')]
        require(sorted(bundled) == sorted(expected), 'APK Museum file list mismatch')
        for key, data in expected.items():
            require(apk.read('assets/' + key) == data, 'Wrong APK bytes in ' + key)
        envelope = json.loads(apk.read('assets/archive/catalogue.signed.json'))
        catalogue = json.loads(base64.b64decode(envelope['payload'], validate=True))
        require(catalogue == read(ROOT / 'archive/packages/baseline.json'), 'APK catalogue mismatch')
        print(len(bundled), 'identical APK assets and matching game catalogue', catalogue['version'])


def compare_web(book, path):
    snapshot, routes = (read(path / p) for p in ['snapshot.json', 'routes.json'])
    for obj in (snapshot, routes):
        require(obj['edition'] == book['edition'], 'Imported web revision mismatch')
        require(obj['webEdition'] == book['webEdition'], 'Imported translation revision mismatch')
    require(snapshot['vocabulary'] == book['vocabulary'], 'Web Museum vocabulary mismatch')
    require(routes['labels'] == book['vocabulary']['shelves'], 'Web hall labels mismatch')
    require(routes['halls'] == book['halls'], 'Web hall membership mismatch')
    for name in ['tours', 'groups']:
        require(routes[name] == book['catalog'][name], 'Web route mismatch: ' + name)
    items = snapshot['items']
    require(len(items) == len(book['cards']) and {c['id'] for c in items} == book['cards'].keys(),
            'Web exhibit IDs mismatch')
    for number, item in enumerate(items, 1):
        key = item['id']
        card = book['cards'][key]
        for field in ('public', 'formats', 'instruction', 'system', 'systemMenu', 'files'):
            require(item.get(field) == book['setup'][key].get(field), f'Wrong web instructions for {key}.{field}')
        for field in ['device', 'year', 'maker', 'country', 'specs', 'copy', 'sources',
                      'citations', 'sourceLabels', 'sourceTopics', 'sections', 'photo', 'note']:
            require(item.get(field) == card.get(field), f'Web mismatch for {key}.{field}')
        expected = [game for game in book['games'] if game['platform'] == number]
        require(item['games'] == expected, 'Game editions mismatch for ' + key)
    for lang in book['vocabulary']['locales']:
        print(lang, sum(lang in c['copy'] for c in items), 'exhibits,',
              sum(lang in t['title'] for t in routes['tours']), 'tours,',
              sum(lang in g['description'] for g in book['games']), 'game descriptions')
    print(len(items), 'web records matched, including facts, sources, routes and games')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk', type=Path)
    parser.add_argument('--web', type=Path, help='The site design/pocket-museum directory')
    parser.add_argument('--complete', action='store_true')
    args = parser.parse_args()
    if not (args.apk or args.web):
        parser.error('Supply an APK, a website import or both')
    book = assemble(complete=args.complete)
    print('Museum', book['edition'])
    if args.apk:
        compare_apk(book, args.apk)
    if args.web:
        compare_web(website(book, complete=args.complete), args.web)


if __name__ == '__main__':
    main()
