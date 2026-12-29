#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Materialize only the reviewed Zaurus or Didj sources and notices."""
import argparse
import hashlib
from pathlib import Path
import re
import subprocess
import tempfile
from urllib.request import urlopen

ROOT = Path(__file__).resolve().parents[2]
NOTICES = {
    'zaurus': ('frond/LICENSE', 'frond/licences/zip-UNLICENSE', 'frond/licences/ymfm-LICENSE'),
    'didj': ('didjemu/LICENSE', 'sky/LICENSE', 'gl4es/LICENSE', 'spdx/text/SGI-B-2.0.txt',
             'ogg/COPYING', 'vorbis/COPYING', 'theora/COPYING', 'theora/LICENSE'),
}
PATCHES = {
    'zaurus': ('portable/spitz.patch',),
    'didj': ('native/android.patch', 'portable/sky.patch'),
}


def digest(data):
    return hashlib.sha256(data).hexdigest()


def manifest(engine):
    origins, pins = {}, {}
    for line in (engine / 'portable/sources.sha256').read_text().splitlines():
        if line.startswith('# '):
            _, key, repo, rev = line.split()
            if (key in origins or not re.fullmatch(r'[\w-]+', key)
                    or not re.fullmatch(r'[\w.-]+/[\w.-]+', repo)
                    or not re.fullmatch('[0-9a-f]{40}', rev)):
                raise ValueError(f'Bad source revision {line}')
            origins[key] = f'https://raw.githubusercontent.com/{repo}/{rev}/'
            continue
        sha, name = line.split('  ')
        path = Path(name)
        if (not re.fullmatch('[0-9a-f]{64}', sha) or name in pins or path.is_absolute()
                or name != path.as_posix() or len(path.parts) < 2
                or '..' in path.parts or '\\' in name or path.parts[0] not in origins):
            raise ValueError(f'Bad source record {line}')
        pins[name] = sha
    return origins, pins


def read_local(root, name):
    path = root
    for item in Path(name).parts:
        path = path / item
        if path.is_symlink():
            raise ValueError(f'Source link refused {name}')
    if not path.is_file() or path.stat().st_size > 4 << 20:
        raise ValueError(f'Missing or oversized input {name}')
    return path.read_bytes()


def copy_sources(engine, inputs, output):
    origins, pins = manifest(engine)
    if inputs is not None and (inputs.is_symlink() or not inputs.is_dir()):
        raise ValueError(f'Missing or linked input root {inputs}')
    for name, sha in pins.items():
        if inputs is None:
            key, path = name.split('/', 1)
            with urlopen(origins[key] + path, timeout=30) as stream:
                data = stream.read((4 << 20) + 1)
        else:
            data = read_local(inputs, name)
        if digest(data) != sha:
            raise ValueError(f'SHA-256 mismatch for {name}')
        dst = output / name
        dst.parent.mkdir(parents=True, exist_ok=True)
        dst.write_bytes(data)
    return origins, pins


def component_notices(src):
    # Keep the additional notices, including the two DXT grants and the LPC credit.
    yield 'vorbis/lib/lpc.c', (src / 'vorbis/lib/lpc.c').read_bytes().split(b'#include', 1)[0]
    for path in sorted((src / 'gl4es').rglob('*')):
        if path.suffix not in ('.h', '.c'):
            continue
        for comment in re.findall(rb'/\*.*?\*/', path.read_bytes(), re.S):
            if re.search(rb'copyright|SGI Free Software B License', comment, re.I):
                try:
                    comment.decode()
                except UnicodeDecodeError:
                    comment = comment.decode('latin1').encode()
                yield path.relative_to(src).as_posix(), comment


def notices(engine, src, origins):
    text = (engine / 'portable/NOTICE.txt').read_bytes()
    for name, url in origins.items():
        text += f'\n{name} {url}'.encode()
    records = [(s, (src / s).read_bytes()) for s in NOTICES[engine.name]]
    if engine.name == 'didj':
        records.extend(component_notices(src))
    for label, data in records:
        text += f'\n\n--- {label} ---\n'.encode() + data
    return text.rstrip() + b'\n'


def prepare(engine, inputs, out):
    src = out / 'sources'
    origins, pins = copy_sources(engine, inputs, src)
    name = engine.name
    target = src / ('didjemu' if name == 'didj' else 'frond')
    for patch in PATCHES[name]:
        subprocess.run(['patch', '--batch', '--forward', '--fuzz=0', '-p1'],
                       input=(engine / patch).read_bytes(), check=True, cwd=target)
    if name == 'didj':
        # Exact-width C99 typedefs replace configure's platform detection.
        template = src / 'ogg/include/ogg/config_types.h.in'
        config = re.sub(r'@INCLUDE_\w+@', '1', template.read_text())
        config = re.sub(r'@(U?)SIZE(16|32|64)@',
                        lambda m: m[1].lower() + 'int' + m[2] + '_t', config)
        if '@' in config:
            raise ValueError('Unresolved Ogg type')
        template.with_suffix('').write_text(config)
        pins['ogg/include/ogg/config_types.h'] = None
        for path in (target / 'src').iterdir():
            if re.search(rb'\b(?:uc_|UC_|unicorn\b)', path.read_bytes()):
                raise ValueError(f'Unexpected CPU dependency in {path.name}')
    actual = {p.relative_to(src).as_posix() for p in src.rglob('*') if p.is_file()}
    if actual != pins.keys():
        raise ValueError(f'Unexpected prepared inventory {sorted(actual ^ pins.keys())}')
    notice = out / f'assets/licenses/{name}-portable.txt'
    notice.parent.mkdir(parents=True)
    notice.write_bytes(notices(engine, src, origins))
    print(f'{name} checked {len(actual)} prepared files, notice SHA-256 {digest(notice.read_bytes())}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('fetch', 'prepare'))
    parser.add_argument('platform', choices=NOTICES)
    parser.add_argument('output', type=Path)
    parser.add_argument('--inputs', type=Path, help='Directory with local component trees')
    args = parser.parse_args()
    if args.action == 'prepare' and not args.inputs:
        parser.error('Offline preparation requires --inputs')
    engine = ROOT / 'engines' / args.platform
    if args.output.exists() or args.output.is_symlink():
        parser.error('Use a fresh output directory')
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.output.parent) as work:
        stage = Path(work) / 'stage'
        if args.action == 'fetch':
            _, pins = copy_sources(engine, args.inputs, stage)
            print(f'{args.platform} verified {len(pins)} upstream files')
        else:
            prepare(engine, args.inputs, stage)
        stage.rename(args.output)


if __name__ == '__main__':
    main()
