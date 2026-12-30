#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare verified WinCE sources and a target-specific offline Cargo registry."""
import argparse
from collections import defaultdict
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tomllib

if __package__:
    from .prepare import HERE, inputs, PINS
    from .notices import notices
    from .workspace import workspace
else:
    from prepare import HERE, inputs, PINS
    from notices import notices
    from workspace import workspace

if not __package__:
    sys.path.insert(0, str(HERE.parent))
from arm.sky import prepare as sky

TARGET = 'aarch64-linux-android'
TREE = ['cargo', 'tree', '--locked', '-p', 'pocket-android-jni', '--no-default-features',
        '--features', 'sky', '--target', TARGET, '-e', 'normal,build', '--prefix', 'none',
        '--format', '{p}|{l}']


def packages(profile):
    result = {}
    for package in tomllib.loads((HERE / (profile + '.lock')).read_text())['package']:
        if 'source' not in package:
            continue
        if package['source'] != 'registry+https://github.com/rust-lang/crates.io-index':
            raise ValueError('Only checksummed crates.io packages are accepted')
        result[package['name'], package['version']] = package['checksum']
    return result


def source_kinds(profile):
    return {'pc': ('pc', 'xmp', 'newtua'), 'giz': ('giz', 'wine')}[profile]


def source_hashes(profile):
    """Paths relative to portable/pocketpc or portable/gizmondo in a source kit."""
    files = {'sky/' + name: digest for name, digest in sky.FILES.items()}
    for line in (HERE / 'sources.sha256').read_text().splitlines():
        digest, name = line.split()
        kind = name.split('/')[0]
        if kind in source_kinds(profile):
            files[name] = digest
    registry = (HERE / (profile + '.registry')).read_text().splitlines()
    files['registry/index.jsonl'] = registry[0].split()[0]
    crates = {f'{n}-{v}.crate': digest for (n, v), digest in packages(profile).items()}
    for name in registry[1:]:
        files['registry/' + name] = crates[name]
    return files


def index_path(name):
    if len(name) <= 2:
        return str(len(name)) + '/' + name
    if len(name) == 3:
        return '3/' + name[0] + '/' + name
    return name[:2] + '/' + name[2:4] + '/' + name


def sparse_index(profile, cache):
    # Read the Cargo 1.91.1 sparse cache. Keep only the exact locked records.
    lines = []
    for (name, version), checksum in sorted(packages(profile).items()):
        entries = (cache / index_path(name)).read_bytes().split(b'\0')
        record = json.loads(entries[entries.index(version.encode()) + 1])
        if (record['name'], record['vers'], record['cksum']) != (name, version, checksum):
            raise ValueError(f'Mismatched index entry for {name} {version}')
        lines.append(json.dumps(record, sort_keys=True, separators=(',', ':')) + '\n')
    return ''.join(lines).encode()


def verify(profile, sources):
    expected = source_hashes(profile)
    actual = set()
    for path in sources.rglob('*'):
        if path.is_symlink():
            raise ValueError(f'Unexpected symlink {path}')
        if path.is_file():
            name = path.relative_to(sources).as_posix()
            if expected.get(name) != sha256(path.read_bytes()).hexdigest():
                raise ValueError(f'Unexpected source or checksum for {name}')
            actual.add(name)
    if actual != expected.keys():
        raise ValueError(f'Missing sources {expected.keys() - actual}')
    print(f'{profile} verified {len(actual)} source files', flush=True)


def collect(profile, cache, sources, fetch):
    sources.mkdir(parents=True, exist_ok=False)
    for kind in source_kinds(profile):
        for name, data in inputs(kind, cache / 'src' / kind, fetch, HERE / 'sources.sha256', binary=True).items():
            path = sources / kind / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if not fetch and not os.environ.get('ABYSSME_SKYEMU_SOURCES'):
        raise ValueError('Set ABYSSME_SKYEMU_SOURCES for offline collection')
    sky.prepare(sources / 'sky')
    home = cache / 'cargo-home'
    if fetch:
        # Cargo only resolves and downloads here. No upstream build script is executed.
        root = cache / ('resolve-' + profile)
        workspace(profile, cache / 'src', root)
        subprocess.run(TREE, cwd=root, check=True, stdout=subprocess.DEVNULL,
                       env={**os.environ, 'CARGO_HOME': str(home.resolve()), 'CARGO_BUILD_JOBS': '1',
                            'CARGO_TARGET_DIR': str((cache / 'resolve-target').resolve())})
    registry = sources / 'registry'
    registry.mkdir()
    idx = 'index.crates.io-1949cf8c6b5b557f'
    index = sparse_index(profile, home / 'registry/index' / idx / '.cache')
    (registry / 'index.jsonl').write_bytes(index)
    for name in source_hashes(profile):
        if name.endswith('.crate'):
            shutil.copyfile(home / 'registry/cache' / idx / Path(name).name, sources / name)
    verify(profile, sources)


def restore(profile, sources, dest):
    """Use only the input allowlist and fresh writable work and Cargo directories."""
    verify(profile, sources)
    dest.mkdir(parents=True, exist_ok=False)
    root = dest / 'hle'
    workspace(profile, sources, root)
    registry = dest / 'registry'
    index = defaultdict(list)
    for line in (sources / 'registry/index.jsonl').read_bytes().splitlines(keepends=True):
        index[index_path(json.loads(line)['name'])].append(line)
    for name, entries in index.items():
        path = registry / 'index' / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(b''.join(entries))
    for path in (sources / 'registry').glob('*.crate'):
        shutil.copyfile(path, registry / path.name)
    home = dest / 'cargo-home'
    home.mkdir()
    (home / 'config.toml').write_text(
        '[net]\noffline = true\n[build]\njobs = 1\n'
        '[source.crates-io]\nreplace-with = "wince"\n'
        '[source.wince]\nlocal-registry = ' + json.dumps(str(registry.resolve())) + '\n')
    env = {**os.environ, 'CARGO_HOME': str(home.resolve()), 'CARGO_TARGET_DIR': str((dest / 'target').resolve()),
           'CARGO_BUILD_JOBS': '1'}
    tree = subprocess.check_output([*TREE, '--frozen'], text=True, cwd=root, env=env)
    selected = set()
    locked = packages(profile)
    inventory = set()
    for line in tree.splitlines():
        match = re.fullmatch(r'(\S+) v([^ |]+)( \(.*\))?\|(.+?)(?: \(\*\))?', line)
        if not match or match[4] == '<unknown>' or 'unicorn' in line.lower():
            raise ValueError(f'Unexpected Cargo dependency {line}')
        name, version, path, license_id = match.groups()
        inventory.add(f'{name} {version}  {license_id}')
        if (name, version) in locked:
            selected.add(f'{name}-{version}.crate')
        elif not path or str(root.resolve()) not in path:
            raise ValueError(f'Unexpected local package {line}')
    # Cargo reads this optional package while resolving Reborn. It does not
    # appear in the target's normal or build edges.
    extra = {'base64ct-1.8.3.crate'} if profile == 'giz' else set()
    if selected | extra != {p.name for p in registry.glob('*.crate')} or selected & extra:
        raise ValueError('Android graph and verified registry differ')
    (dest / 'resolved.txt').write_text('\n'.join(sorted(inventory)) + '\n')
    notices(profile, sources, dest)
    print(f'{profile} offline Android tree has {len(selected)} registry and '
          f'{len(inventory) - len(selected)} local packages', flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_subparsers(dest='cmd', required=True)
    save = actions.add_parser('collect')
    save.add_argument('profile', choices=PINS)
    save.add_argument('cache', type=Path)
    save.add_argument('sources', type=Path)
    save.add_argument('--fetch', action='store_true')
    for command in ('verify', 'restore'):
        action = actions.add_parser(command)
        action.add_argument('profile', choices=PINS)
        action.add_argument('sources', type=Path)
        if command == 'restore':
            action.add_argument('dest', type=Path)
    args = vars(parser.parse_args())
    command = args.pop('cmd')
    {'collect': collect, 'verify': verify, 'restore': restore}[command](**args)
