#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Audit source selections against the ARM64 inventory. Does not certify an APK."""
import argparse
import json
from pathlib import Path
import re

import platform_catalogue as catalogue
import portable_cores

# Every addition is explicit. A new flag or driver cannot silently turn an
# extra tester shelf into a candidate. Replacement routes can overlap public IDs.
SELECTIONS = {
    'gp32': ('GP32_PROBE', {9}),
    'gameking': ('GAMEKING_PROBE', {15, 28, 29, 37, 38, 41, 42, 43, 52, 53}),
    'mre': ('MRE_PROBE', {17}),
    'pocketpc': ('POCKETPC_PROBE', {22}),
    'gizmondo': ('GIZMONDO_PROBE', {23}),
    'zodiac': ('ZODIAC_PROBE', {49}),
    'gp2x': ('GP2X_PROBE WIZ_PROBE CAANOO_PROBE', {56, 57, 58}),
    'pmb887x': ('PMB887X_PROBE', {61}),
    'nokiageos': ('NOKIAGEOS_PROBE', {62}),
    'nokia': ('LINUX_PHONE_PROBE', {63, 64}),
    'wp7': ('WP7_PROBE', {66}),
    'bada': ('BADA_PROBE', {67}),
    'picosystem': ('PICOSYSTEM_PROBE', {69}),
    'exen': ('EXEN_PROBE', {73}),
    'zaurus': ('ZAURUS_PROBE', {78}),
    'didj': ('DIDJ_PROBE', {79}),
    'gamebuinometa': ('GAMEBUINOMETA_PROBE', {82}),
    'tinyarcade': ('TINYARCADE_PROBE', {83}),
    'moto': ('MOTOEZX_PROBE MOTOMAGX_PROBE', {87, 88}),
}


def release_gates(settings, app):
    projects = catalogue.match(r'gradle\.ext\.releaseHandhelds\s*=\s*\[([^]]+)\]',
                               settings, 'platformRelease modules')
    # Also account for Java-only and shared project flags such as DoJa,
    # Thumby Color and PewPew. This is a source projection, not Gradle execution.
    block = catalogue.match(r"if \(gradle\.ext\.has\('releaseHandhelds'\)\) \{"
                            r"([\s\S]+?)\n}", app, 'platformRelease source selection')
    extra = catalogue.match(r"\[([^]]+)\]\.each\s*\{\s*field\s*->\s*"
                            r"android\.defaultConfig\.buildConfigField 'boolean', field, 'true'",
                            block, 'platformRelease shared modules')
    return ({p.upper() + '_PROBE' for p in re.findall(r"'([a-z0-9]+)'", projects)}
            | set(re.findall(r"'([A-Z0-9_]+_PROBE)'", extra)) | {'SYMBIAN_EXPERIMENT'})


def matrix(config=None, pmb_config=None, *, include_pmb=False):
    root = catalogue.ROOT
    data = root / catalogue.CATALOGUE
    flags = catalogue.tester_flags(data)
    published = json.loads((data / 'published.json').read_text(encoding='utf-8'))
    public = catalogue.inventory(published, 'arm64')
    labels, tester = catalogue.registry(flags)
    catalogue.categories((data / 'shelves.tsv').read_text(encoding='utf-8'), labels, tester)
    expected = release_gates((root / 'settings.gradle').read_text(encoding='utf-8'),
                             (root / 'app/build.gradle').read_text(encoding='utf-8'))
    release = {key: key in expected for key in flags}
    # platformRelease is the legacy source set. RC 13's public ARM64
    # candidate joins it with the reviewed portable set below.
    platform_release = catalogue.registry(release)[1]
    if not public <= tester:
        raise ValueError(f'Public shelves absent from tester: {sorted(public-tester)}')
    separate = portable_cores.PMB
    catalogue.check_ids({*portable_cores.selections(), separate}, set(SELECTIONS), 'Portable targets')
    if separate in portable_cores.selections():
        raise ValueError('Siemens must use the separate Linux process build')
    blank = dict.fromkeys(flags, False)
    base = catalogue.registry(blank)[1]
    owner = {}
    combined = release.copy()
    for core, (gates, ids) in SELECTIONS.items():
        enabled = set(gates.split())
        if any(not flags.get(name) for name in enabled):
            raise ValueError(f'Missing or disabled tester gate for {core}')
        selected = dict.fromkeys(enabled, True)
        actual = catalogue.registry({**blank, **selected})[1] - base
        catalogue.check_ids(ids, actual, f'Selection {core}')
        if ids & owner.keys():
            raise ValueError(f'Duplicate module coverage for {core}')
        owner.update(dict.fromkeys(ids, core))
        combined.update(selected)
    separate_ids = SELECTIONS[separate][1]
    shared = set(owner) - separate_ids
    # ExEn replaces a legacy player in place. Do not let a new overlap hide
    # a missing portable module or a Siemens route in the base selection.
    replacements = platform_release & owner.keys()
    catalogue.check_ids(SELECTIONS['exen'][1], replacements, 'Replaced platformRelease routes')
    catalogue.check_ids(public, platform_release | shared, 'ARM64 public selection')
    union = platform_release.union(owner)
    catalogue.check_ids(union, catalogue.registry(combined)[1], 'Combined source projection')
    if pmb_config is not None:
        generated = catalogue.config_flags(pmb_config)
        catalogue.check_ids(base | separate_ids, catalogue.registry(generated)[1], 'Siemens debug selection')
        for name, wanted in [('PMB887X_PROBE', True), ('PMB887X_PORTABLE', True),
                             ('MAME_HANDHELDS_PROBE', False)]:
            if generated.get(name) is not wanted:
                raise ValueError(f'Expected {name}={wanted} in Siemens debug build')
    if config is not None:
        # The isolated debug configuration need not include the public hosts.
        generated = catalogue.config_flags(config)
        _, built = catalogue.registry(generated)
        catalogue.check_ids(set(owner) if include_pmb else shared, built - (platform_release - owner.keys()),
                            'Portable debug selection')
        # A visible shelf alone cannot prove which host opens the game.
        for name, wanted in [('GP32_PORTABLE', True), ('GP2X_PORTABLE', True), ('ZODIAC_PORTABLE', True),
                             ('WP7_PORTABLE', True), ('NOKIAGEOS_PORTABLE', True),
                             ('PMB887X_PORTABLE', include_pmb),
                             ('MAME_HANDHELDS_PROBE', False)]:
            if generated.get(name) is not wanted:
                raise ValueError(f'Expected {name}={wanted} in portable debug build')
    return dict(tag=published['tag'], public=len(public), tester=len(tester),
                platform_release=len(platform_release), portable_ids=sorted(shared),
                additional=len(tester-public), candidates=len(union-public),
                shared_candidates=len(shared-public), separate_candidates=sorted(separate_ids-public),
                remaining=len(tester-union), replacements=sorted(replacements),
                shelves=[dict(id=i, name=labels[i], module=owner.get(i),
                              target='pmb' if i in separate_ids else 'portable' if i in shared else None)
                         for i in sorted(tester-public)])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--config', type=Path, help='Optional generated BuildConfig.java for all portable modules')
    parser.add_argument('--pmb-config', type=Path, help='Generated BuildConfig.java for the isolated Siemens target')
    parser.add_argument('--json', action='store_true')
    args = parser.parse_args()
    result = matrix(args.config.read_text(encoding='utf-8') if args.config else None,
                    args.pmb_config.read_text(encoding='utf-8') if args.pmb_config else None)
    if args.json:
        print(json.dumps(result, ensure_ascii=False, indent=2))
    else:
        print('{tag} ARM64 {public}, tester {tester}, additions {additional}, '
              'local source candidates {candidates}, remaining {remaining}'.format(**result))
        print('Shared portable additions:', result['shared_candidates'],
              'Separate Siemens IDs:', *result['separate_candidates'])
        print('Base shelves:', result['platform_release'], 'shared portable IDs:', len(result['portable_ids']),
              'overlapping IDs:', *result['replacements'])
        for shelf in result['shelves']:
            print(f"{shelf['id']:2}  {shelf['module'] or '-':16} {shelf['name']}")
        print('Source selections only. Check packaging, licenses and devices separately.')
