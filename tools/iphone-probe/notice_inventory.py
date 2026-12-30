#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare touchHLE 0.3.0 notice inputs with two saved Cargo graphs. No Cargo or network."""
import argparse
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path, PurePosixPath
import re
import tarfile
import tomllib

from cargo_cache import REGISTRY, REV, SDL, archives, checked, packages

INPUTS = Path(__file__).with_name('notice-inputs.sha256')
BUILD = Path(__file__).resolve().parents[2] / 'build'
ROOT = ('touchHLE', '0.3.0')
# Path-independent projections of the two Cargo 1.91.1 snapshots (see the check record).
DEFAULT = '2fa598c0f26124e636465e3401dc6d5fbd5a7df8bbe3d05b6ec796ab35d04c67'
ARM64 = 'ee9bcfa31185b0e82709cc81ad56014462896ea25cd6203693f7f0bfb03ae5f0'
NOTICE = re.compile(r'(?:licen[sc]e|unlicense|copyright|copying|authors|notice|patents)(?:[-_.].*)?', re.I)
REFERENCES = {
    'cargo-license-0.5.1/src/lib.rs', 'cargo_metadata-0.15.3/src/lib.rs',
    'gl_generator-0.14.0/registry/mod.rs', 'khronos_api-3.1.0/src/lib.rs',
    'khronos_api-3.1.0/api/xml/gl.xml', f'rust-sdl2-{REV}/sdl2-sys/build.rs',
}


def graph(metadata, locked):
    """Keep resolved edge kinds, including mixed normal/build edges. Discard machine paths."""
    by_id = {p['id']: (p['name'], p['version']) for p in metadata['packages']}
    rows = {by_id[p['id']]: p for p in metadata['packages']}
    resolve = metadata['resolve']
    if len(rows) != len(metadata['packages']) or by_id.get(resolve['root']) != ROOT:
        raise ValueError('Expected distinct packages rooted at touchHLE 0.3.0')
    edges = {}
    projection = []
    for node in resolve['nodes']:
        key = by_id[node['id']]
        p = rows[key]
        if key in edges or key not in locked or p['source'] != locked[key].get('source'):
            raise ValueError(f'Duplicate node or unlocked dependency: {key}')
        if not p['license']:
            raise ValueError(f'No license declared for {key}')
        edges[key] = set()
        kinds = []
        for dep in node['deps']:
            child = by_id[dep['pkg']]
            # cargo-license 0.5.1 falls back to *all* edges if any kinds are absent.
            # Reject such a snapshot instead of treating it as normal-only evidence.
            if not dep['dep_kinds']:
                raise ValueError(f'Missing dependency kinds for {key} -> {child}')
            for kind in dep['dep_kinds']:
                if kind['kind'] not in (None, 'build', 'dev'):
                    raise ValueError(f'Unexpected dependency kind for {key} -> {child}')
                kinds.append((child, kind['kind'] or 'normal', kind['target'] or ''))
                if kind['kind'] is None:
                    edges[key].add(child)
        projection.append((key, p['source'], p['authors'], p['license'],
                           sorted(node['features']), sorted(kinds)))
    if edges.keys() != rows.keys():
        raise ValueError('Incomplete resolution')
    seen = set()
    stack = [ROOT]
    while stack:
        key = stack.pop()
        if key not in seen:
            seen.add(key)
            stack.extend(edges[key])
    external = {key for key in seen if not key[0].startswith('touchHLE')}
    fingerprint = sha256(json.dumps(sorted(projection), separators=(',', ':')).encode()).hexdigest()
    return rows, external, fingerprint


def inputs(source, assets):
    files = {}
    for line in INPUTS.read_text().splitlines():
        digest, name = line.split()
        prefix, path = name.split('/', 1)
        root = {'source': source, 'assets': assets}[prefix]
        if not (root / path).resolve().is_relative_to(root.resolve()):
            raise ValueError(f'Unexpected input path: {name}')
        files[name] = checked((root / path).read_bytes(), digest, name)
    staged = {p.name for p in (assets / 'licenses/iphone').iterdir()}
    if staged != {'COPYING.txt', 'MPL-2.0.txt', 'SDL.txt'}:
        raise ValueError('Unexpected iPhone notice directory')
    return files


def archive_inputs(cache, locked, rows, files):
    """Read only pinned archives. Keep the Git root separate from its sdl2-sys subdirectory."""
    manifests = {}
    references = {}
    for filename, digest, _ in archives(locked):
        data = checked((cache / filename).read_bytes(), digest, filename)
        root = f'rust-sdl2-{REV}' if filename == SDL else filename.removesuffix('.crate')
        expected = {f'{root}/Cargo.toml'}
        if filename == SDL:
            expected.add(f'{root}/sdl2-sys/Cargo.toml')
        with tarfile.open(fileobj=BytesIO(data), mode='r:gz') as archive:
            for member in archive:
                if not member.isfile():
                    continue
                path = PurePosixPath(member.name)
                if not path.is_relative_to(root) or '..' in path.parts:
                    raise ValueError(f'Unexpected archive member: {path}')
                name = str(path)
                if name in expected:
                    pkg = tomllib.loads(archive.extractfile(member).read().decode())['package']
                    key = pkg['name'], pkg['version']
                    if (pkg.get('license') != rows[key]['license']
                            or pkg.get('authors', []) != rows[key]['authors']):
                        raise ValueError(f'Manifest and metadata attribution differ for {key}')
                    manifests[key] = name
                    expected.remove(name)
                elif name in REFERENCES:
                    references[name] = sha256(archive.extractfile(member).read()).hexdigest()
                elif NOTICE.fullmatch(path.name):
                    files['cargo/' + name] = archive.extractfile(member).read()
        if expected:
            raise ValueError(f'Missing manifest in {filename}')
    if references.keys() != REFERENCES or manifests.keys() != {k for k in rows if rows[k]['source']}:
        raise ValueError('Missing Cargo source or generator reference')
    return manifests, references


def declaration(package):
    # cargo-license 0.5.1 src/lib.rs:9-18. Keep the manifest string separately.
    choices = re.split(r'/| OR ', package['license'])
    return ' OR '.join(sorted({choice.strip() for choice in choices}))


def inventory(source, assets, cache, default_metadata, arm64_metadata):
    locked = packages(source)
    rows, generated, default_hash = graph(json.loads(default_metadata.read_bytes()), locked)
    target, normal, arm_hash = graph(json.loads(arm64_metadata.read_bytes()), locked)
    if (default_hash, arm_hash) != (DEFAULT, ARM64) or rows.keys() != locked.keys():
        raise ValueError('Expected the pinned default and ARM64 graphs, in that order')
    files = inputs(source, assets)
    manifests, references = archive_inputs(cache, locked, rows, files)
    notices = {}
    for path in files:
        if path.startswith('cargo/'):
            manifest = str(PurePosixPath(path[6:]).parent / 'Cargo.toml')
            notices.setdefault(manifest, []).append(path)
    entries = []
    for key, p in sorted(rows.items()):
        if not p['source']:
            continue
        name, version = key
        entries.append({
            'name': name, 'version': version,
            'archive': f'{name}-{version}.crate' if p['source'] == REGISTRY else SDL,
            'manifest': manifests[key], 'direct_files': sorted(notices.get(manifests[key], [])),
            'license': p['license'], 'authors': p['authors'],
            'generator': declaration(p) if key in generated else None,
            'arm64': 'normal' if key in normal else 'other' if key in target else 'absent',
        })
    report = {
        'default_graph': default_hash, 'arm64_graph': arm_hash,
        'packages': entries, 'references': references,
        'files': {path: sha256(data).hexdigest() for path, data in files.items()},
    }
    return report, files


def run(args):
    output = args.output.resolve()
    if output == BUILD or not output.is_relative_to(BUILD) or args.output.is_symlink():
        raise ValueError('Use a fresh private directory under the ignored project build/ tree')
    if output.exists() or any(output.is_relative_to(p.resolve())
                              for p in (args.source, args.assets, args.cache)):
        raise ValueError('Keep evidence separate from the input directories and previous runs')
    report, files = inventory(args.source, args.assets, args.cache, args.default_metadata,
                              args.arm64_metadata)
    output.mkdir(mode=0o700, parents=True)
    for name, data in files.items():
        path = output / name
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open('xb') as out:
            out.write(data)
    encoded = (json.dumps(report, sort_keys=True, indent=2) + '\n').encode()
    (output / 'inventory.json').write_bytes(encoded)
    rows = report['packages']
    normal = [r for r in rows if r['arm64'] == 'normal']
    print(f'{len(rows)} external packages, {sum(bool(r["generator"]) for r in rows)} generator '
          f'entries, {len(normal)} ARM64 normal, {sum(not r["generator"] for r in normal)} omitted')
    for row in rows:
        if not row['direct_files']:
            print(f'No adjacent notice filename ({row["arm64"]}): {row["manifest"]}')
    print(f'{len(files)} retained inputs. inventory.json SHA-256 {sha256(encoded).hexdigest()}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path, help='Restored touchHLE checkout after OpenAL repair')
    parser.add_argument('assets', type=Path, help='Restored build/iphone/assets directory')
    parser.add_argument('cache', type=Path, help='Pinned archives directory')
    parser.add_argument('default_metadata', type=Path, help='Saved unfiltered cargo metadata JSON')
    parser.add_argument('arm64_metadata', type=Path, help='Saved cargo_graph.py metadata.json')
    parser.add_argument('output', type=Path, help='Unused private directory inside build/')
    try:
        run(parser.parse_args())
    except (OSError, ValueError, KeyError, tarfile.TarError) as error:
        parser.error(str(error))
