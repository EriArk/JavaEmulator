#!/usr/bin/env python3
"""Regenerate signed edition coverage against the current engine and candidate lists."""
import argparse
import base64
import csv
import hashlib
import json
import re
import sys
from pathlib import Path
from zipfile import BadZipFile, ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import platform_catalogue as platforms

ROOT = platforms.ROOT
DIR = ROOT / 'archive/packages'
INDEX = DIR / 'museum-coverage.json'
LANGUAGES = {'en', 'ru', 'es', 'de', 'pt-BR', 'ja', 'fr', 'zh-CN'}
PLANNED = {'native Windows Phone 8': 'Windows Phone 8 native'}
REPORTS = {
    '2026-12-12-ten-shelves': (
        'pypewpew.pew-frog', 'pypewpew.pew-snake', 'abyssme.coral-shift', 'abyssme.firefly',
        'abyssme.cloud-sort', 'abyssme.harbour-hop', 'abyssme.bloom-loop', 'abyssme.ice-rink',
        'abyssme.night-vault', 'abyssme.pixel-weave', 'tizenteam.tizen-2048', 'abyssme.comet-line',
        'abyssme.mole-pop', 'abyssme.three-marks', 'abyssme.star-lift', 'abyssme.pulse-ring',
        'abyssme.flag-drop', 'abyssme.tile-twins', 'abyssme.brick-bend', 'abyssme.ruby-rush'),
    '2026-12-12-archive-on-demand': (
        'microsoft.memory', 'microsoft.space-destroyer', 'abyssme.dock-push', 'abyssme.switch-rail',
        'abyssme.bat-bay', 'abyssme.gem-trail', 'abyssme.ink-tide', 'abyssme.orbit-stop'),
    '2026-12-11-edition-galleries': ('netpress.sudoku-j2me', 'beepydev.donut-clicker', 'abyssme.pocket-lights'),
    '2026-12-12-museum-games': ('agneay.retro-snake', 'agneay.lost-keep', 'abyssme.beacon-run', 'tinycircuits.annelid'),
    '2026-12-12-portable-arcade': (
        'abyssme.sky-drop', 'abyssme.step-tower', 'abyssme.lamp-grid', 'abyssme.moon-vault',
        'abyssme.prism-pass', 'abyssme.petal-pairs', 'abyssme.sun-dial', 'abyssme.tide-lock',
        'makerclass.picoracer', 'makerclass.picowing'),
}
EVIDENCE = {key: f'docs/checks/{report}.md' for report, ids in REPORTS.items() for key in ids}


def coverage():
    inventory = ROOT / platforms.CATALOGUE
    flags = dict(line.split('=') for line in (inventory / 'tester.properties').read_text().splitlines()
                 if line and not line.startswith('#'))
    labels, tester = platforms.registry({k: v == 'true' for k, v in flags.items()})
    published = json.loads((inventory / 'published.json').read_text())
    public = platforms.inventory(published, 'arm64')
    armv7 = platforms.inventory(published, 'armv7')
    if not armv7 <= public <= tester:
        raise ValueError('Invalid release gates')
    history = platforms.source(platforms.JAVA / 'applist/PlatformHistoryActivity.java', None)
    cards = json.loads('[' + platforms.match(r'CARD_IDS\s*=\s*\{([^}]+)\}', history, 'exhibits') + ']')
    with (inventory / 'system-resources.tsv').open(encoding='utf-8') as src:
        systems = list(csv.DictReader(src, delimiter='\t'))
    leads = {}
    for n, line in enumerate((DIR / 'MUSEUM_GAME_CANDIDATES.md').read_text().splitlines(), 1):
        if re.match(r'^\| [PTR] ', line):
            _, branch, label, games, action, _ = map(str.strip, line.split('|'))
            name = re.sub(r' \(.*\)$', '', label).replace('N-Gage / N-Gage 2.0', 'N-Gage').removeprefix('Early ')
            if name in leads:
                raise ValueError('Duplicate candidate ' + name)
            leads[name] = (n, branch, games, action)
    baseline_bytes = (DIR / 'baseline.json').read_bytes()
    envelope = json.loads((DIR / 'catalogue.signed.json').read_text())
    if base64.b64decode(envelope['payload'], validate=True) != baseline_bytes:
        raise ValueError('Signed payload differs from baseline')
    data = json.loads(baseline_bytes)
    shelf_games = {}
    for game in data['games']:
        shelf = game['platform']
        if shelf not in tester or set(game['description']) != LANGUAGES:
            raise ValueError('Invalid game shelf or languages ' + game['id'])
        path = ROOT / 'app/src/main/assets/archive/edition-frames' / game['sha256']
        if game.get('delivery') != 'remote':
            raise ValueError('Unexpected bundled game ' + game['id'])
        if 'frames' in game:
            path = DIR.parent / 'games' / game['id'].split('.')[-1] / 'frames'
        frames = sorted(str(f.relative_to(ROOT)) for f in path.glob('[0-9]*.*')
                        if f.suffix in {'.jpg', '.png'} and f.stat().st_size)
        if 'frames' in game:
            for frame, record in zip(frames, game['frames'], strict=True):
                frame_bytes = (ROOT / frame).read_bytes()
                if (len(frame_bytes) != record['size']
                        or hashlib.sha256(frame_bytes).hexdigest() != record['sha256']
                        or not record['url'].endswith('/' + frame)):
                    raise ValueError('Mismatched gallery frame ' + frame)
        if len(frames) < 2:
            raise ValueError('Missing edition capture ' + game['id'])
        if game['id'] != 'netpress.sudoku-j2me':
            package = DIR.parent / 'games' / game['id'].split('.')[-1] / game['file']
        else:
            package = ROOT / 'test-games/sudoku-j2me' / game['file']
        if package.stat().st_size != game['size'] or hashlib.sha256(package.read_bytes()).hexdigest() != game['sha256']:
            raise ValueError('Package mismatch ' + game['id'])
        row = {k: game[k] for k in ('id', 'title', 'author', 'version', 'license', 'source',
                                    'url', 'file', 'size', 'sha256')}
        row['evidence'] = EVIDENCE[game['id']]
        if not (ROOT / row['evidence']).is_file():
            raise ValueError('Missing device report for ' + game['id'])
        row['screenshots'] = frames
        license_file = package.with_name('LICENSE')
        if not license_file.is_file():
            raise ValueError('Missing grant for ' + game['id'])
        row['grant'] = str(license_file.relative_to(ROOT))
        row['delivery'] = game.get('delivery', 'bundled')
        shelf_games.setdefault(shelf, []).append(row)
    rows = []
    for system in systems:
        key = system['key']
        shelf = int(key) if key.isdecimal() else None
        name = PLANNED.get(system['platform'], system['platform'])
        if shelf and name != labels[shelf]:
            raise ValueError('System label drift ' + key)
        line, branch, games, action = leads.pop(name)
        if shelf and not cards[shelf]:
            raise ValueError('Missing exhibit ID for ' + name)
        if branch != ('P' if shelf in public else 'T' if shelf in tester else 'R'):
            raise ValueError('Build mismatch ' + name)
        accepted = shelf_games.get(shelf, [])
        count = len({g['title'].casefold().strip() for g in accepted})
        listed = re.findall(r'\bA: \[([^\]]+)\]', games)
        if count != len(accepted) or sorted(listed) != sorted(g['title'] for g in accepted):
            raise ValueError('Check distinct accepted titles for ' + name)
        rows.append(dict(key=key, exhibit=cards[shelf] if shelf else None, name=name,
                         arm64=shelf in public, armv7=shelf in armv7, tester=shelf in tester,
                         titles=count, needed=max(0, 2-count), editions=accepted,
                         candidates=f'MUSEUM_GAME_CANDIDATES.md#L{line}',
                         unresolved=[s.strip() for s in games.split('; ') if not s.startswith('A: ')],
                         system=system['provisioning'], dependency=system['dependency'], nextAction=action))
    if leads or {int(r['key']) for r in rows if r['tester']} != tester:
        raise ValueError('Candidate/registry mismatch ' + repr(leads))
    result = dict(publicReference=published['tag'], revision=data['version'],
                  baselineSha256=hashlib.sha256(baseline_bytes).hexdigest(), platforms=rows)
    for group in ('arm64', 'armv7', 'tester', 'roadmap'):
        subset = [r for r in rows if group == 'roadmap' or r[group]]
        result[group] = dict(shelves=len(subset), atLeastTwo=sum(r['titles']>=2 for r in subset),
                             editions=sum(r['titles'] for r in subset), needed=sum(r['needed'] for r in subset))
    return result


def check_apk(path, report):
    """Check the final package, including assets merged after Gradle ran."""
    entry = 'assets/archive/catalogue.signed.json'
    with ZipFile(path) as apk:
        if apk.namelist().count(entry) != 1:
            raise ValueError('Expected exactly one ' + entry)
        signed = apk.read(entry)
        if signed != (DIR / 'catalogue.signed.json').read_bytes():
            raise ValueError(f"Embedded catalogue differs from reviewed revision {report['revision']}")
        payload = base64.b64decode(json.loads(signed)['payload'], validate=True)
        if hashlib.sha256(payload).hexdigest() != report['baselineSha256']:
            raise ValueError('Embedded catalogue digest differs from the coverage report')
        games = {g['sha256']: g for g in json.loads(payload)['games']}
        sizes = {g['size'] for g in games.values()}
        for item in apk.infolist():
            if item.file_size in sizes:
                game = games.get(hashlib.sha256(apk.read(item)).hexdigest())
                if game:
                    raise ValueError(f"Bundled game {game['id']} in {item.filename}")


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write', action='store_true')
    parser.add_argument('--apk', type=Path, action='append', default=[],
                        help='Check a finished APK for catalogue drift and bundled games (repeatable)')
    args = parser.parse_args()
    report = coverage()
    for path in args.apk:
        try:
            check_apk(path, report)
        except (BadZipFile, OSError, ValueError) as error:
            sys.exit(f'{path}: {error}')
        print(f"{path}: revision {report['revision']}, no matching game packages")
    raw = json.dumps(report, indent=2, ensure_ascii=False) + '\n'
    if args.write:
        INDEX.write_text(raw, encoding='utf-8')
    elif INDEX.read_text(encoding='utf-8') != raw:
        sys.exit('Stale museum-coverage.json. Review and rerun with --write.')
    for group in ('arm64', 'armv7', 'tester', 'roadmap'):
        print(group, report[group])
