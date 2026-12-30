#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Resolve the iPhone Android ARM64 Cargo graph in a fresh offline directory."""
import argparse
from collections import defaultdict
from hashlib import sha256
from io import BytesIO
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import subprocess
import tarfile

from cargo_cache import GIT, REGISTRY, REV, SDL, TAG, archives, checked, packages

TARGET = 'aarch64-linux-android'
FEATURES = ['--no-default-features', '--features', 'touchHLE_openal_soft_wrapper/static']
EXPECTED = {
    'touchHLE': '',
    'touchHLE_openal_soft_wrapper': 'static',
    'sdl2': 'default,hidapi',
    'sdl2-sys': 'default',
}


def checksum(directory, files, digest):
    with (directory / '.cargo-checksum.json').open('x') as out:
        json.dump({'files': files, 'package': digest}, out, sort_keys=True)


def unpack(data, prefix, dest, digest):
    """Create Cargo directory sources from the original, already verified bytes."""
    files = {}
    with tarfile.open(fileobj=BytesIO(data), mode='r:gz') as archive:
        if digest is None and archive.pax_headers.get('comment') != REV:
            raise ValueError('Unexpected rust-sdl2 archive commit')
        for item in archive:
            path = PurePosixPath(item.name).relative_to(prefix)
            if '..' in path.parts or not (item.isfile() or item.isdir()):
                raise ValueError(f'Unexpected archive entry {item.name}')
            if item.isdir():
                continue
            target = dest / path
            target.parent.mkdir(parents=True, exist_ok=True)
            content = archive.extractfile(item).read()
            with target.open('xb') as out:
                out.write(content)
            files[str(path)] = sha256(content).hexdigest()
    checksum(dest, files, digest)
    if digest is None:
        # Keep the fork's relative path dependency intact and expose both Git packages
        # to Cargo's directory source, which only looks one level deep.
        bindings = dest.parent / 'sdl2-sys'
        shutil.copytree(dest / 'sdl2-sys', bindings)
        checksum(bindings, {p.removeprefix('sdl2-sys/'): h for p, h in files.items()
                            if p.startswith('sdl2-sys/')}, None)


def prepare(source, cache, work):
    locked = packages(source)
    if work.is_relative_to(source.resolve()):
        raise ValueError('Keep the probe outside the touchHLE sources')
    work.mkdir(mode=0o700, parents=True, exist_ok=False)
    root = work / 'touchHLE'
    # Only Cargo inputs and Rust sources are needed. Never run Cargo in the original.
    shutil.copytree(source / 'src', root / 'src')
    (root / '.cargo').mkdir()
    for name in ('Cargo.lock', 'Cargo.toml', '.cargo/config.toml', 'build.rs', 'LICENSE'):
        shutil.copyfile(source / name, root / name)
    packages(root)
    crates = work / 'crates'
    fork = work / 'fork'
    with (work / 'archives.sha256').open('x') as out:
        for name, digest, _ in archives(locked):
            data = checked((cache / name).read_bytes(), digest, name)
            if name == SDL:
                unpack(data, f'rust-sdl2-{REV}', fork / 'sdl2', None)
            else:
                stem = name.removesuffix('.crate')
                unpack(data, stem, crates / stem, digest)
            print(digest, name, sep='  ', file=out)
    home = work / 'cargo-home'
    home.mkdir()
    (home / 'config.toml').write_text(
        '[net]\noffline = true\n[build]\njobs = 1\n'
        '[source.crates-io]\nreplace-with = "local-crates"\n'
        f'[source.local-crates]\ndirectory = {json.dumps(str(crates))}\n'
        f'[source.touchhle-sdl2]\ngit = "{GIT}"\ntag = "{TAG}"\nreplace-with = "local-sdl2"\n'
        f'[source.local-sdl2]\ndirectory = {json.dumps(str(fork))}\n')
    return root


def query(root):
    work = root.parent
    env = {key: os.environ[key] for key in ('PATH', 'LD_LIBRARY_PATH') if key in os.environ}
    env.update(HOME=str(work), CARGO_HOME=str(work / 'cargo-home'),
               CARGO_TARGET_DIR=str(work / 'target'), CARGO_BUILD_JOBS='1')
    for tool in ('tree', 'metadata'):
        if tool == 'tree':
            args = ['-p', 'touchHLE', '--target', TARGET, '--edges', 'normal,build',
                    '--prefix', 'none', '--format', '{p}|{f}|{l}']
            result = work / 'tree.txt'
        else:
            args = ['--format-version', '1', '--filter-platform', TARGET]
            result = work / 'metadata.json'
        command = ['cargo', tool, '--frozen', *FEATURES, *args]
        print(' '.join(command), flush=True)
        output = subprocess.check_output(command, env=env, cwd=root)
        result.write_bytes(output)
        packages(root)


def validate(root, tree, metadata):
    """Compare package identities and the feature choices affecting the SDL rebuild."""
    locked = packages(root)
    variants = defaultdict(set)
    for line in tree.splitlines():
        label, flags, license_id = line.removesuffix(' (*)').rsplit('|', 2)
        name, version = label.split()[:2]
        variants[name, version.removeprefix('v')].add((flags, license_id))

    selected = {(p['name'], p['version']): p for p in metadata['packages']}
    nodes = {node['id']: node for node in metadata['resolve']['nodes']}
    if set(variants) != set(selected) or len(selected) != 124:
        raise ValueError('Android tree and metadata must agree on all 124 packages')
    if not {key for key, p in locked.items() if p.get('source') != REGISTRY} <= selected.keys():
        raise ValueError('Missing touchHLE workspace or rust-sdl2 package')
    if set(nodes) != {p['id'] for p in selected.values()}:
        raise ValueError('Metadata contains unresolved packages')
    if metadata['resolve']['root'] != selected['touchHLE', '0.3.0']['id']:
        raise ValueError('Expected the touchHLE 0.3.0 root')

    rows = ['name\tversion\tsource\tlicense\tmetadata features\ttree feature sets']
    for key, p in sorted(selected.items()):
        name, version = key
        source = p['source']
        if key not in locked or source != locked[key].get('source'):
            raise ValueError(f'Unlocked source or version for {name} {version}')
        manifest = Path(p['manifest_path'])
        if source == REGISTRY:
            expected = root.parent / 'crates' / f'{name}-{version}'
        elif source:
            expected = root.parent / 'fork' / name
        else:
            expected = root
        if not manifest.is_relative_to(expected):
            raise ValueError(f'Unexpected source path for {name} {version}')
        if not p['license'] or {lic for _, lic in variants[key]} != {p['license']}:
            raise ValueError(f'Check license declaration for {name} {version}')
        node = nodes[p['id']]
        flags = ','.join(node['features'])
        sets = sorted({f for f, _ in variants[key]})
        if name in EXPECTED and (flags != EXPECTED[name] or sets != [EXPECTED[name]]):
            raise ValueError(f'Unexpected features for {name}: {flags}, {sets}')
        if name == 'sdl2-sys' and selected['cmake', '0.1.49']['id'] in node['dependencies']:
            raise ValueError('Unexpected CMake dependency from sdl2-sys')
        rows.append('\t'.join([name, version, source or 'workspace', p['license'], flags,
                               json.dumps(sets)]))
    return '\n'.join(rows) + '\n'


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('touchhle', type=Path)
    parser.add_argument('cache', type=Path)
    parser.add_argument('work', type=Path, help='Fresh, private output directory')
    args = parser.parse_args()
    checkout = prepare(args.touchhle, args.cache, args.work.resolve())
    query(checkout)
    packages(args.touchhle)
    inventory = validate(checkout, (args.work / 'tree.txt').read_text(),
                         json.loads((args.work / 'metadata.json').read_bytes()))
    (args.work / 'resolved.tsv').write_text(inventory)
    print(f'Android ARM64 graph verified. Inventory SHA-256 {sha256(inventory.encode()).hexdigest()}')
