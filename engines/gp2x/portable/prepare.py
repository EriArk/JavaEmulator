#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Verify the complete, source-only standalone GamePark input tree."""
import argparse
from hashlib import sha256
from pathlib import Path
import os
from urllib.request import urlopen

HERE = Path(__file__).resolve().parent
STB = '21866938dc8288aec83f31bb02e655a0d3847cd7'
SKY = 'c40cef7797143a37ae57dc771cd32899e02191f9'
UPSTREAM = {'sky': 'skylersaleh/SkyEmu/' + SKY, 'stb': 'nothings/stb/' + STB}
FILES = {
    'sky/LICENSE': '1f91405749a4baea5d57b812f4c995949c5008d77a6804d956be82c40b5c5e00',
    'sky/src/arm7.h': 'ca91de27c5d84e2c6804a2ae33534fc2a9a2bf29f359073d533576f0b1050b86',
    'stb/LICENSE': 'eb36e45c704dd0b59730115523e089b051852625b4db0a6fe76c991900af20e7',
    'stb/stb_image.h': 'dfc2aadda6295f67f677587773f25e5bf8c8ad427ed0db7c518525c91e72e020',
    'stb/stb_vorbis.c': '97a8febc738e6a29fafc8d8bc557c7f17ad3db7ba6544485f59395cc6008b764',
}


def prepare(dest, notice):
    local = os.environ.get('ABYSSME_GP2X_SOURCES')
    if local:
        root = Path(local)
        if root.is_symlink() or any(p.is_symlink() for p in root.rglob('*')):
            raise ValueError('Unexpected link among GP2X sources')
        if {p.relative_to(root).as_posix() for p in root.rglob('*') if p.is_file()} != FILES.keys():
            raise ValueError('Unexpected standalone GP2X input inventory')
    if dest.is_symlink() or notice.is_symlink():
        raise ValueError('Refusing to stage through a link')
    for name, digest in FILES.items():
        if local:
            path = Path(local) / name
            if path.is_symlink() or not path.is_file():
                raise ValueError(f'Require a regular source file at {path}')
            data = path.read_bytes()
        else:
            project, path = name.split('/', 1)
            url = f'https://raw.githubusercontent.com/{UPSTREAM[project]}/{path}'
            with urlopen(url, timeout=40) as response:
                data = response.read(1 << 20)
        if sha256(data).hexdigest() != digest:
            raise ValueError(f'Unexpected GP2X source {name}')
        target = dest / name
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.is_symlink() or target.resolve() != dest.resolve() / name:
            raise ValueError(f'Unexpected source link at {target}')
        if not target.is_file() or target.read_bytes() != data:
            target.write_bytes(data)
    if {p.relative_to(dest).as_posix() for p in dest.rglob('*') if p.is_file() or p.is_symlink()} != FILES.keys():
        raise ValueError('Unexpected standalone GP2X source inventory')
    art = HERE.parent / 'bridge/src/main/assets/licenses'
    files = [HERE / 'NOTICE.txt', dest / 'sky/LICENSE', dest / 'stb/LICENSE']
    files += [art / (name + '-device-art.txt') for name in ('GP2X', 'Wiz', 'Caanoo')]
    notice.parent.mkdir(parents=True, exist_ok=True)
    notice.write_bytes(b'\n'.join(p.read_bytes() for p in files))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('dest', type=Path)
    parser.add_argument('notice', type=Path)
    args = parser.parse_args()
    prepare(args.dest, args.notice)
