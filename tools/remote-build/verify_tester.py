#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the private tester's compiled platform gates and reflective installers."""
import argparse
from collections import Counter
from pathlib import Path
import re
from zipfile import ZipFile

from joint import catalogue, check_tester_feed, provider_classes
import portable_dex


def check_selection(configs, definitions):
    if len(configs) != 1:
        raise ValueError('Expected exactly one app BuildConfig in the tester')
    labels, expected = catalogue.registry(catalogue.tester_flags(catalogue.ROOT / catalogue.CATALOGUE))
    if len(expected) < 90 or 61 not in expected:
        raise ValueError('Incomplete combined tester baseline, including Siemens')
    _, actual = catalogue.registry(configs[0])
    catalogue.check_ids(expected, actual, 'Compiled tester platforms')
    providers = provider_classes(expected)
    missing = sorted(p for p in providers if definitions[p] != 1)
    if missing:
        raise ValueError(f'Tester installers missing or repeated: {missing}')
    return {i: labels[i] for i in sorted(actual)}, len(providers)


def verify_update_assets(archive):
    names = Counter(archive.namelist())
    for name in ('catalogue-key.der', 'catalogue.signed.json'):
        path = 'assets/archive/' + name
        reviewed = catalogue.ROOT / 'archive/packages' / name
        if names[path] != 1 or archive.read(path) != reviewed.read_bytes():
            raise ValueError(f'Unexpected tester update asset: {name}')


def verify(archive):
    configs, seen, classes = [], set(), Counter()
    for item in archive.infolist():
        if not re.fullmatch(r'classes(?:[2-9]|[1-9][0-9]+)?\.dex', item.filename):
            continue
        if item.filename in seen:
            raise ValueError('Duplicate tester DEX file')
        seen.add(item.filename)
        data = archive.read(item)
        if b'Lru/playsoftware/j2meloader/BuildConfig;' in data:
            configs.extend(portable_dex.launcher_flags(data))
        classes.update(portable_dex.definitions(data))
    if 'classes.dex' not in seen:
        raise ValueError('Missing primary tester DEX')
    return check_selection(configs, classes)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--for-signing', action='store_true')
    parser.add_argument('--feed-file', type=Path, help='Require the reviewed private tester feed address file')
    parser.add_argument('apk', type=Path)
    args = parser.parse_args()
    with ZipFile(args.apk) as apk:
        check_tester_feed(apk, 'tester', args.feed_file.read_bytes() if args.feed_file else None)
        if args.for_signing:
            verify_update_assets(apk)
        shelves, count = verify(apk)
    print(f'Compiled tester selection: {len(shelves)} shelves, {count} reflective installers')
    for number, label in shelves.items():
        print(number, label, sep='\t')
