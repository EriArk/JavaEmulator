#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare the resource catalogue with the current launcher, providers and engine choices.

Keep names, distribution lists, dependencies and their references in docs/catalogue.
In routes.tsv give every ID one base decision. Group IDs with the same decision.
An extra row records a privately gated format on the same shelf. A Core
property identifies an independent engine. Use = to retain the base player
or entry decision. The matrix selects the route for each ARM64 edition.
The debug label keeps other source options separate from the RC 13 tester.
Shelf dependency text is copied from the cross-build catalogue. Use each
route's editions, player and entry for the selected system requirements.

Player describes additional inputs, independent of the supplier of the engine.
Entry locates the action. Setup means a shelf picker with a shared missing-file
check. A shelf picker alone does not imply such a check. Image means ordinary
card import. Use - for no separate action.

Separate evidence with |. Class#literal resolves beside the Java provider,
catalog/ is relative to the app Java package, other paths use the repository
root. Dated reports need only a path. Anchors locate code for human review.
"""
import argparse
from collections import Counter
import csv
from hashlib import sha256
import io
import json
from pathlib import Path
import re
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent))
import platform_catalogue as cat
import portable_matrix

ROOT = cat.ROOT
DATA = cat.CATALOGUE
APP = cat.JAVA / 'applist'
CAT = cat.JAVA / 'catalog'
ROUTES = HERE.relative_to(ROOT) / 'routes.tsv'
# These paths have a different importer from ExternalLibrary.packageProvider.
OTHER = {1, 2, 3, 4, 33, 34, 50, 51}
ENTRIES = {
    'none': {'-', 'artwork'}, 'required': {'phone', 'shelf', 'setup', 'player', 'image'},
    'conditional': {'shelf', 'setup'}, 'override': {'shelf'}, 'optional': {'shelf'},
    'companion': {'android'}, 'image': {'image'},
}


class Sources:
    """Resolve host classes in the two source layouts. Never scan staging or player storage."""
    def __init__(self):
        self.text = {}
        self.hosts = {}
        for pattern in ('*/host/*Library.java', '*/host/io/github/eriark/abyssme/*/*Library.java'):
            for path in (ROOT / 'engines').glob(pattern):
                rel = path.relative_to(ROOT)
                package = cat.match(r'\bpackage\s+([\w.]+);', self.read(rel), str(rel))
                name = package + '.' + path.stem
                if name in self.hosts:
                    raise ValueError(f'Duplicate library class {name}')
                self.hosts[name] = rel

    def read(self, path):
        path = Path(path)
        if path not in self.text:
            self.text[path] = (ROOT / path).read_text(encoding='utf-8')
        return self.text[path]

    def locate(self, path, token):
        text = self.read(path)
        if not token or token not in text:
            raise ValueError(f'Review source locator {path}#{token}')
        line = text.count('\n', 0, text.index(token)) + 1
        return f'{path}:{line}'

    def evidence(self, refs, provider):
        result = []
        for ref in refs.split('|'):
            file, _, token = ref.partition('#')
            path = Path(file)
            if path.parts[:1] in (('catalog',), ('handheld',)):
                path = cat.JAVA / path
            elif re.fullmatch(r'\w+', file) and provider:
                path = provider.with_name(file + '.java')
            if path.is_absolute() or '..' in path.parts or 'build' in path.parts:
                raise ValueError(f'Expected a repository source locator, got {ref}')
            if not token and file.startswith('docs/checks/') and file.endswith('.md'):
                if not (ROOT / path).is_file():
                    raise ValueError(f'Missing report {path}')
                result.append(file)
            else:
                result.append(self.locate(path, token))
        return result

    def fingerprints(self):
        return {str(path): sha256(value.encode()).hexdigest() for path, value in sorted(self.text.items())}


def providers(src, ids):
    java = src.read(CAT / 'ExternalLibrary.java')
    result = {}
    # A single provider can own two cases or several nested classes.
    for cases, name in re.findall(r'((?:case [\w.]+:\s*)+)provider = "([\w.$]+)"', java):
        outer, _, inner = name.partition('$')
        if outer not in src.hosts:
            raise ValueError(f'Missing Java provider {outer}')
        path = src.hosts[outer]
        src.locate(path, 'class ' + (inner or path.stem))
        for value in re.findall(r'case ([\w.]+):', cases):
            if not value.isdecimal():
                owner, field = value.split('.')
                value = cat.match(rf'\b{field}\s*=\s*(\d+)', src.read(CAT / (owner + '.java')), value)
            i = int(value)
            if i in result:
                raise ValueError(f'Duplicate provider for {i}')
            result[i] = path
    cat.check_ids(ids - OTHER, set(result), 'Package providers')
    return result


def rules(tsv, ids):
    rows = csv.DictReader(io.StringIO(tsv), delimiter='\t')
    if rows.fieldnames != ['ids', 'route', 'player', 'entry', 'evidence', 'scope']:
        raise ValueError('Unexpected resource route columns')
    result = {}
    for row in rows:
        route = row['route']
        if None in row or not all(row.values()) or not re.fullmatch(r'base|extra|\w+Core=(?:portable|osp)', route):
            raise ValueError(f'Invalid route at line {rows.line_num}')
        for value in row['ids'].split(','):
            key = int(value), route
            if key[0] not in ids or key in result:
                raise ValueError(f'Unknown or duplicate resource route {key}')
            result[key] = row
    cat.check_ids(ids, {i for i, key in result if key == 'base'}, 'Reviewed base routes')
    return result


def system_hints(src):
    path = APP / 'AppsListFragment.java'
    java = src.read(path)
    for token in ('id != 47 && systemFilesHint(id) != R.string.platform_no_system',
                  'if (id == 44) openPlaydateCompanion()', 'if (id == 3 || id == 4) openSymbianSystemFiles()',
                  'if (id == 76) pickBbkFirmware()', 'pickHandheldFiles(id, true, null)'):
        src.locate(path, token)
    block = cat.match(r'int systemFilesHint\(int id\)\s*\{(.*?)default:', java, 'system picker hints')
    hints = {int(i): expr for i, expr in re.findall(r'case (\d+):\s*return ([^;]+);', block)}
    if len(hints) != block.count('case '):
        raise ValueError('Review systemFilesHint switch')
    for i, expr in hints.items():
        if not re.fullmatch(r'(?:BuildConfig\.\w+ \? R\.string\.platform_\w+ : )?R\.string\.platform_files_\w+', expr):
            raise ValueError(f'Review hint expression for {i}')
    for key in ('provider.installSystemFile(', 'game.missingSystemFile(', 'job.ready.missingSystemFile('):
        src.locate(APP / 'SetupDialog.java', key)
    src.locate(cat.JAVA / 'handheld/ManagedGameLibrary.java', 'SetupDialog.offer(')
    src.locate(APP / 'ArchiveActivity.java', 'AppsListFragment.hasSystemInstaller(shelf)')
    return hints


def selected_routes(records, edition):
    """Select by edition, independently of the ledger order."""
    return ((s['id'], r) for s in records for r in s['routes'] if edition in r['editions'])


def edition_counts(records, inventories):
    """Require exactly one resource decision for every visible shelf."""
    counts = {}
    for edition, expected in inventories.items():
        selected = list(selected_routes(records, edition))
        cat.check_ids(expected, {i for i, _ in selected}, f'{edition} resource routes')
        if len(selected) != len(expected):
            raise ValueError(f'Duplicate {edition} resource route')
        counts[edition] = Counter(r['player'] for _, r in selected)
    return counts


def lifecycle(src, records):
    """Locate the shared launch and restore paths. Literal paths only, no runtime inference."""
    backup = CAT / 'HandheldBackup.java'
    shared = [
        src.locate(CAT / 'LibraryArchive.java', 'engine + "/system"'),
        src.locate(backup, 'p[1].equals("system")'),
        src.locate(backup, 'merge(system,'),
        src.locate(CAT / 'LibraryImporter.java', 'card.restore(destination,cancelled)'),
    ]
    firmware = {}
    for shelf in records:
        # Preserve backup checks for imported data from earlier engines,
        # including Zodiac firmware even though the portable player skips it.
        paths = {Path(ref.partition(':')[0]) for r in shelf['routes'] for ref in r['evidence']}
        for path in sorted(paths):
            if path.suffix != '.java':
                continue
            for line in src.read(path).splitlines():
                if 'StoragePaths.library(' not in line:
                    continue
                match = re.search(r'"(\w+/firmware)(?:/|")', line)
                if match:
                    firmware[shelf['id']] = dict(root=match[1], source=src.locate(path, match[1]))
    policy = cat.match(r'FIRMWARE_ENGINES = Collections\.unmodifiableList\(Arrays\.asList\(([^)]+)\)\)',
                       src.read(backup), 'Backup firmware policy')
    installed = {f['root'].split('/')[0] for f in firmware.values()}
    if set(re.findall(r'"(\w+)"', policy)) != installed:
        raise ValueError('Firmware backup policy differs from the installed image directories')
    archive = CAT / 'LibraryArchive.java'
    handlers = [
        src.locate(archive, 'packFirmware(root, handhelds'),
        src.locate(archive, 'manifest.addProperty("version", 3)'),
        src.locate(archive, 'HandheldBackup.validateFirmware('),
        src.locate(backup, 'restoreFirmware(destination, cancelled)'),
        src.locate(backup, 'stage.restoreSelection('),
    ]
    return dict(backup=shared, firmwareDirectories=firmware, firmwareBackup=handlers,
                setup=[i for i, r in selected_routes(records, 'tester') if r['entry'] == 'setup'])


def board_assets(src):
    """Check the Sync inputs, independently of the preBuild existence checks."""
    bridge = 'engines/thumby/bridge/build.gradle'
    src.locate(bridge, "def publicPlatforms = gradle.ext.has('releaseHandhelds')")
    src.locate(bridge, "def preview = gradle.ext.has('previewHosts')")
    gradle = src.read(bridge)
    # The preview and both portableCandidate builds set previewHosts.
    guests = cat.match(r"(?m)^def guestFiles = \[([^\]]+)\]\s*"
                       r"^if \(preview\) guestFiles\.add\('guest\.rom'\)$", gradle, 'RP2040 guest list')
    if sorted(item.strip() for item in guests.split(',')) != ["'guest-source.zip'", "'thumby.rom'"]:
        raise ValueError('Review public RP2040 guests and source archive')
    sync = cat.match(r"(?m)^def runtime = tasks\.register\('prepareThumbyAssets', Sync\) \{(.*?)^\}",
                     gradle, 'Thumby asset task')
    if not re.search(r"(?m)^\s*if \(publicPlatforms\) \{\s*"
                     r"from\(rootProject\.file\('build/rp2040-boot/assets'\)\) \{\s*"
                     r"include guestFiles\.collect \{ 'rp2040/' \+ it \}\s*\}\s*\}", sync):
        raise ValueError('Review RP2040 guest asset paths')
    includes = cat.match(r"(?m)^\s*from\(rootProject\.file\('build/thumby/assets'\)\) \{\s*"
                         r"include\s+([^}]+)\}", sync, 'Thumby firmware inputs')
    firmware = 'thumby/firmware/micropython.uf2'
    inputs = {item.strip() for item in includes.split(',')}
    if not {f"'{firmware}'", "'licenses/thumby-firmware.txt'"} <= inputs:
        raise ValueError('Review Thumby firmware asset and notice')

    dependencies = cat.match(r'DEPENDENCIES = \(([^)]+)\)', src.read('engines/thumby/prepare.py'),
                             'Thumby runtime dependencies')
    required = {firmware, 'licenses/thumby-firmware.txt', 'rp2040/thumby.rom', 'rp2040/guest-source.zip'}
    if not required <= set(re.findall(r"'([^']+)'", dependencies)):
        raise ValueError('Review Thumby runtime dependencies')
    stage = 'engines/rp2040-boot/stage.py'
    src.locate(stage, 'dest = args.assets / "rp2040"')
    src.locate(stage, 'archive = Path(tmp) / "guest-source.zip"')
    src.locate(stage, 'shutil.copyfile(archive, dest / archive.name)')
    src.locate(CAT / 'Rp2040Boot.java', 'getAssets().open("rp2040/" + boardImage)')
    host = Path('engines/thumby/host/io/github/eriark/abyssme/thumby')
    src.locate(host / 'ThumbyFirmware.java', 'StoragePaths.library(c), "thumby/system"')
    src.locate(host / 'ThumbyGameActivity.java', 'ThumbyFirmware.BOOT), "thumby.rom")')
    src.locate(host / 'ThumbyGameActivity.java', f'getAssets().open("{firmware}")')
    src.locate('engines/thumby/firmware/build.sh', f'install -m 644 "$build/firmware.uf2" "$out/{firmware}"')
    src.locate('engines/picosystem/host/PicoActivity.java', 'PicoLibrary.boot(this), "guest.rom")')
    return {
        'thumby.rp2040-boot': (30, 'rp2040/thumby.rom', 16384),
        'thumby.micropython': (30, firmware, 648192),
        'picosystem.rp2040-boot': (69, 'rp2040/guest.rom', 16384),
    }


def archive(src):
    src.locate('archive/packages/assets.gradle', 'docs/catalogue/system-resources.tsv')
    src.locate(APP / 'ArchiveCatalogue.java', 'archive/system-resources.tsv')
    src.locate(APP / 'ArchiveCatalogue.java', 'getJSONArray("systemResources")')
    descriptors = json.loads(src.read('archive/packages/baseline.json'))['systemResources']
    system = APP / 'ArchiveSystemFile.java'
    expected = set(re.findall(r'case "([^"]+)":', src.read(system)))
    cat.check_ids(expected, {d['id'] for d in descriptors}, 'Archive override handlers')
    assets = board_assets(src)
    cat.check_ids(set(assets), expected, 'Archive board assets')
    for key in ('id', 'asset', 'override'):
        if len({d[key] for d in descriptors}) != len(descriptors):
            raise ValueError(f'Duplicate Archive {key}')
    for d in descriptors:
        if not (type(d['platform']) is int and type(d['size']) is int and d['size'] > 0
                and d['license'] and d['source'] and isinstance(d['sha256'], str)
                and re.fullmatch('[0-9a-f]{64}', d['sha256'])):
            raise ValueError(f"Review Archive metadata {d['id']}")
        for field in ('asset', 'override'):
            path = Path(d[field])
            if path.is_absolute() or '..' in path.parts:
                raise ValueError(f'Invalid {field} path {path}')
        # Bind the metadata to both the consuming player and the asset recipe.
        if (d['platform'], d['asset'], d['size']) != assets[d['id']]:
            raise ValueError(f"Review Archive board asset {d['id']}")
        boot = d['id'].endswith('.rp2040-boot')
        origin = 'rp2040-boot' if boot else 'thumby'
        license_name = 'GPL-2.0-only' if boot else 'MicroPython MIT and bundled component notices'
        if (d['license'] != license_name or
                d['source'] != 'https://github.com/EriArk/JavaEmulator/tree/eef4c641/engines/' + origin):
            raise ValueError(f"Review Archive provenance {d['id']}")
        if d['platform'] == 30:
            if boot:
                src.locate('docs/checks/2026-12-10-rp2040.md', f"| Thumby guest | `{d['sha256']}` |")
            else:
                src.locate('docs/checks/2026-12-10-thumby-firmware.md', f"UF2 has SHA-256 `{d['sha256']}`")
            src.locate(CAT / 'Rp2040SystemImage.java',
                       ('BOOT' if boot else 'FLASH') + ' = "' + Path(d['override']).name + '"')
            if d['override'] != 'thumby/system/' + Path(d['override']).name:
                raise ValueError('Unexpected Thumby override directory')
        else:
            src.locate('engines/boards/kit.py', "PICOSYSTEM = '" + d['sha256'] + "'")
            src.locate('engines/picosystem/host/PicoLibrary.java',
                       'StoragePaths.library(context), "' + d['override'] + '"')
            src.locate('tools/portable_cores.py', "files.get('" + d['asset'] + "', b'')")
        if boot:
            src.locate('engines/rp2040-boot/stage.py',
                       'shutil.copyfile(work / "rp2040.rom", dest / "' + Path(d['asset']).name + '")')
    return descriptors


def source_selection(src):
    data = ROOT / DATA
    flags = cat.tester_flags(data)
    labels, ids = cat.registry(flags)
    published = json.loads(src.read(DATA / 'published.json'))
    # Reuse the repository's release predicate and per-core isolation checks.
    matrix = portable_matrix.matrix()
    public = cat.inventory(published, 'arm64')
    v7 = cat.inventory(published, 'armv7')
    cat.check_ids(ids - public, set(matrix['separate_candidates']), 'Tester-only routes')
    cat.check_ids(v7, cat.registry(dict.fromkeys(flags, False))[1], 'ARMv7 base preset')
    src.locate('app/build.gradle', "if (armv7) ndk { abiFilters 'armeabi-v7a' }")
    src.locate('settings.gradle', "providers.gradleProperty('symbianRelease').orNull != 'true'")
    for path in (APP / 'LibraryQuery.java', APP / 'LibraryNavigation.java', DATA / 'tester.properties',
                 DATA / 'shelves.tsv', 'tools/portable_matrix.py', 'tools/portable_cores.py',
                 'tools/platform_catalogue.py', ROUTES.with_name('audit.py')):
        src.read(path)
    roadmap = (ROOT / 'docs/PLATFORM_ISSUES.md').read_text(encoding='utf-8')
    planned = int(cat.match(r'\bof (\d+) planned shelves\b', roadmap, 'roadmap count'))
    path = DATA / 'system-resources.tsv'
    cat.check_resources(ROOT / path, labels, ids, planned, roadmap)
    items = list(csv.DictReader(io.StringIO(src.read(path)), delimiter='\t'))
    shelves = {int(r['key']): r for r in items if r['key'].isdecimal()}
    plans = [r for r in items if not r['key'].isdecimal()]
    cat.check_ids(set(range(1, len(labels))), ids, 'All launcher IDs in tester')
    return shelves, plans, public, v7, matrix


def check_candidates(src, records):
    """Check the candidate switches that shelf availability alone cannot distinguish."""
    settings = 'settings.gradle'
    app = 'app/build.gradle'
    preview = 'engines/handheld/preview.gradle'
    src.locate(settings, "def tester = candidate == 'tester'")
    src.locate(settings, "if (tester) probes.add('pmb887x')")
    src.locate(settings, "def expected = ['nokiaCore': 'portable', 'motoCore': 'portable']")
    src.locate(settings, "def selector = [gizmondo: 'wince', nokiageos: 'geos', pmb887x: 'pmb'][name] ?: name")
    src.locate(settings, "expected[selector + 'Core'] = name == 'bada' ? 'osp' : 'portable'")
    src.locate(settings, "gradle.ext.previewHosts = ((probes - 'exen') + 'pocketpc')")
    src.locate(app, "if (preview) apply from: rootProject.file('engines/handheld/preview.gradle')")
    src.locate(app, "providers.gradleProperty('gamekingCore').getOrElse('mame') != 'portable'")
    src.locate(app, "buildConfigField 'boolean', 'MAME_HANDHELDS_PROBE', mameHandhelds.toString()")
    src.locate(app, "providers.gradleProperty('gp32Core').getOrElse('gp32emu') == 'portable'")
    for field in ('WEBOS_PDK_PROBE', 'BADA_MARMALADE', 'PMB887X_PROBE', 'PMB887X_PORTABLE'):
        src.locate(app, f"buildConfigField 'boolean', '{field}', 'false'")
    src.locate(preview, "def tester = channel == 'tester'")
    overlay = src.read(preview)
    tester = cat.match(r'(?m)^if \(tester\) \{(.*?)^\}', overlay, 'tester-only fields')
    for field in ('PMB887X_PROBE', 'PMB887X_PORTABLE'):
        if f"fields.buildConfigField 'boolean', '{field}', 'true'" not in tester or overlay.count(field) != 1:
            raise ValueError(f'Review tester-only {field}')
    shared = cat.match(r"\[([^\]]+)\]\.each \{ field ->\s*fields.buildConfigField 'boolean', field, 'true'",
                       overlay, 'shared candidate fields')
    for field in ('GP2X_PROBE', 'GP2X_PORTABLE', 'ZODIAC_PORTABLE', 'NOKIAGEOS_PORTABLE', 'WP7_PORTABLE', 'BADA_OSP'):
        if f"'{field}'" not in shared:
            raise ValueError(f'Missing shared candidate field {field}')
    for field in ('WEBOS_PDK_PROBE', 'MAME_HANDHELDS_PROBE', 'PSION_SIBO', 'BADA_MARMALADE'):
        if field in overlay:
            raise ValueError(f'Review private candidate field {field}')

    # Both RC 13 recipes use the joint engine switches. Only the tester
    # adds the separate Siemens pair. Compare the emitted selectors too.
    builder = src.read('tools/remote-build/container-build.sh')
    probes = cat.match(r'def probes = \[([^\]]+)\]', src.read(settings), 'shared candidate probes')
    for target, case in [('portable', 'portable|joint'), ('pmb', 'pmb')]:
        block = cat.match(rf'(?m)^  {re.escape(case)}\).*?engine=\(([^)]+)\)', builder, target)
        expected = {flag[2:] for flag in block.split() if flag.startswith('-P')}
        if target == 'portable':
            cat.check_ids({name + 'Probe=true' for name in re.findall(r"'(\w+)'", probes)},
                          {f for f in expected if 'Probe=' in f}, 'Shared candidate probes')
        actual = {flag for shelf in records for r in shelf['routes'] if r.get('buildTarget') == target
                  for flag in r['flags']}
        cat.check_ids(expected, actual, f'{target} route flags')


def alternative(src, i, route, provider, matrix_core):
    """Confirm the selector on its bridge and report the candidate's actual probe."""
    prop, choice = route.split('=')
    name = prop[:-4]
    module = provider.parts[1]
    bridge = Path('engines', module, 'bridge/build.gradle')
    probe = 'wp7' if module == 'winphone' else module
    if matrix_core == 'pocketpc':
        # The candidate adds the Pocket PC host through Gizmondo.
        probe = 'gizmondo'
    flags = [probe + 'Probe=true']
    if name in ('nokia', 'moto'):
        src.locate(bridge, "['nokia', 'moto'].findAll")
        src.locate('app/build.gradle', f"gradleProperty('{prop}').orNull == 'portable'")
        flags.append('gp2xCore=portable')
        selector = 'gp2xCore'
    elif name == 'wince' or name in ('gamebuinometa', 'tinyarcade'):
        shared = 'wince-portable' if name == 'wince' else 'samd21'
        shared_path = f'engines/{shared}/bridge.gradle'
        src.locate(bridge, shared_path)
        bridge = Path(shared_path)
        src.locate(bridge, module)
        selector = prop if name == 'wince' else '${board}Core'
    else:
        selector = prop
    src.locate(bridge, "'" + choice + "'")
    where = src.locate(bridge, selector)
    src.locate('settings.gradle', f"'{probe}Probe'")
    if matrix_core:
        expected = {module} if name == 'wince' else {name}
        if name in ('pmb', 'geos'):
            expected.add(module)
        if matrix_core not in expected:
            raise ValueError(f'Shelf {i} uses {matrix_core}, review {route}')
        src.locate('engines/handheld/portable.gradle', f"'{matrix_core}'")
    else:
        # Review stand-alone selections when the common builder catches up.
        src.locate(bridge, "gradleProperty('platformRelease')")
        src.locate(bridge, "gradleProperty('armv7')")
        src.locate('app/build.gradle', f"findProject(':{probe}-probe')")
        flags_off = dict.fromkeys(cat.tester_flags(ROOT / DATA), False)
        gate = probe.upper() + '_PROBE'
        projected = cat.registry({**flags_off, gate: True})[1] - cat.registry(flags_off)[1]
        cat.check_ids({i}, projected, route)
    return dict(selection='matrix' if matrix_core else 'separate', gate=where, flags=flags + [route])


def check_route(i, row, policy, hints, provider, src):
    player, entry, route = row['player'], row['entry'], row['route']
    if entry not in ENTRIES.get(player, set()):
        raise ValueError(f'Invalid player or entry for {i} {route}')
    if route == 'extra':
        return
    if route == 'base':
        if policy == 'manual' and player not in ('required', 'image'):
            raise ValueError(f'Manual input omitted for {i}')
        if policy in ('none', 'bundled') and player not in ('none', 'override'):
            raise ValueError(f'Unexpected user dependency for {i}')
        if (policy == 'companion') != (player == 'companion'):
            raise ValueError(f'Companion mismatch for {i}')
    hint = hints.get(i, '')
    if ' ? ' in hint:
        gate, branches = hint.split(' ? ')
        yes, no = branches.split(' : ')
        hint = yes if gate == 'BuildConfig.' + route.split('Core=')[0].upper() + '_PORTABLE' else no
    if hint == 'R.string.platform_no_system':
        hint = ''
    if bool(hint) != (entry not in ('-', 'image')):
        raise ValueError(f'System hint mismatch for {i} {route}')
    if provider:
        code = src.read(provider)
        if ('String missingSystemFile(' in code) != (entry == 'setup'):
            raise ValueError(f'Review missingSystemFile for {i}')
        if 'void installSystemFile(' in code and not hint and route == 'base':
            raise ValueError(f'Installer without a hint for {i}')
    return hint


def audit(src):
    shelves, plans, public, v7, matrix = source_selection(src)
    ids = set(shelves)
    hosts = providers(src, ids)
    hints = system_hints(src)
    if hints.keys() - ids:
        raise ValueError(f'Unknown system file hints {sorted(hints.keys() - ids)}')
    entries = rules(src.read(ROUTES), ids)
    descriptors = archive(src)
    cores = {i: name for name, (_, group) in portable_matrix.SELECTIONS.items() for i in group}
    independent = [i for i, key in entries if '=' in key]
    if len(set(independent)) != len(independent):
        raise ValueError('Duplicate independent engine route')
    targets = dict.fromkeys(matrix['portable_ids'], 'portable')
    targets.update(dict.fromkeys(matrix['separate_candidates'], 'pmb'))
    cat.check_ids(cores.keys() & public, set(matrix['portable_ids']), 'Shared ARM64 routes')
    cat.check_ids(cores.keys() - public, set(matrix['separate_candidates']), 'Separate ARM64 routes')
    cat.check_ids({18, 40, 47, 65}, {i for i, key in entries if key == 'extra'}, 'Private format routes')
    # Count independent bridge options even before they enter the common matrix.
    standalone = {i for i, path in hosts.items() if i not in public and
                  "'portable'" in src.read(Path('engines', path.parts[1], 'bridge/build.gradle'))}
    cat.check_ids(standalone | set(cores), set(independent), 'Independent route review')
    records = []
    for i, item in sorted(shelves.items()):
        policy = item['provisioning']
        provider = hosts.get(i)
        base = entries[i, 'base']
        refs = src.evidence(base['evidence'], provider)
        if provider:
            refs.insert(0, src.locate(provider, 'class ' + provider.stem))
        base_hint = check_route(i, base, policy, hints, provider, src)
        # A base row supplies defaults and legacy evidence even when the
        # selected player replaces it in place (ExEn) or changes its inputs.
        arm64 = ['tester'] + (['arm64'] if i in public else [])
        editions = ([] if i in targets else arm64) + (['armv7'] if i in v7 else [])
        routes = [dict(selection='base', editions=editions or ['debug'], player=base['player'], entry=base['entry'],
                       hint=base_hint, evidence=refs, scope=base['scope'])]
        for (shelf, key), row in entries.items():
            if shelf != i or key == 'base':
                continue
            detail = dict(row)
            for field in ('entry', 'player'):
                if detail[field] == '=':
                    detail[field] = base[field]
            hint = check_route(i, detail, policy, hints, provider, src)
            if key == 'extra':
                target = dict(selection='extra', editions=['debug'])
            else:
                target = alternative(src, i, key, provider, cores.get(i))
                target['editions'] = arm64 if i in targets else ['debug']
                if i in targets:
                    target['buildTarget'] = targets[i]
            routes.append(dict(target, player=detail['player'], entry=detail['entry'], hint=hint,
                               evidence=src.evidence(row['evidence'], provider), scope=row['scope']))
        records.append(dict(id=i, platform=item['platform'], catalogue=policy,
                            dependency=item['dependency'], reference=item['evidence'], routes=routes,
                            archive=[d for d in descriptors if d['platform'] == i]))
    check_candidates(src, records)
    counts = edition_counts(records, dict(arm64=public, armv7=v7, tester=ids))
    cat.check_ids({i for i, r in selected_routes(records, 'tester') if r['player'] == 'override'},
                  {d['platform'] for d in descriptors}, 'Archive override shelves')
    paths = lifecycle(src, records)
    published = json.loads(src.read(DATA / 'published.json'))
    tags = dict(arm64=matrix['tag'], tester=matrix['tag'], armv7=published['armv7_release']['tag'])
    pins = src.fingerprints()
    stamp = sha256(json.dumps(pins, sort_keys=True).encode()).hexdigest()
    return dict(tag=matrix['tag'], editionTags=tags, counts=counts, shelves=records, planned=plans,
                lifecycle=paths, fingerprint=stamp, sources=pins)


def display(report, selected):
    print('Source only. Catalogue baseline', report['tag'], '·', len(report['planned']), 'planned separately')
    for edition, counts in report['counts'].items():
        print(edition, sum(counts.values()), *(f'{k}={v}' for k, v in sorted(counts.items())),
              report['editionTags'][edition])
    print('debug marks other source options outside these editions.')
    for kind, label in [('portable', 'Shared ARM64 (portable and OSP)'), ('pmb', 'Tester-only PMB'),
                        ('extra', 'Private formats'), ('separate', 'Standalone probes')]:
        group = [s['id'] for s in report['shelves'] for r in s['routes']
                 if r.get('buildTarget', r['selection']) == kind]
        if group:
            print(label, len(group), 'ID' if len(group) == 1 else 'IDs', *group)
    print('Shared missingSystemFile IDs', *report['lifecycle']['setup'])
    print('Separate firmware backup handlers for IDs', *report['lifecycle']['firmwareDirectories'])
    print('Source fingerprint', report['fingerprint'])
    for shelf in report['shelves']:
        if selected is None or (selected and shelf['id'] not in selected):
            continue
        print(f"\n{shelf['id']} {shelf['platform']}")
        print('  Catalogue reference', shelf['reference'])
        # Keep historical catalogue prose in the JSON. Show the selected
        # route first, without presenting old tester notes as current advice.
        for r in sorted(shelf['routes'], key=lambda row: 'debug' in row['editions']):
            target = ' '.join(r['editions'] + r.get('flags', []))
            group = r.get('buildTarget', r['selection'])
            print(f"  {group} {target} [{r['player']} / {r['entry']}] {r['scope']}")
            print('   ', *r['evidence'])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group()
    group.add_argument('--json', action='store_true', help='Include per-route evidence, metadata and source hashes')
    group.add_argument('--show', type=int, nargs='*', help='Show selected shelf IDs, or all if no IDs given')
    args = parser.parse_args()
    try:
        result = audit(Sources())
        if args.json:
            print(json.dumps(result, ensure_ascii=False, indent=2))
        else:
            unknown = set(args.show or []) - {s['id'] for s in result['shelves']}
            if unknown:
                raise ValueError(f'Unknown shelf IDs {sorted(unknown)}')
            display(result, args.show)
    except (ValueError, KeyError, OSError) as exc:
        sys.exit(f'Resource audit failed: {exc}')
