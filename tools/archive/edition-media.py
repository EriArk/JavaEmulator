#!/usr/bin/env python3
"""Emit signed-catalogue input for a reviewed edition's PNG captures at a pinned Git revision."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import re
import struct
import subprocess

ROOT = Path(__file__).resolve().parents[2]


def media(slug, revision):
    if not re.fullmatch(r'[a-z0-9-]+', slug) or not re.fullmatch(r'[0-9a-f]{40}', revision):
        raise ValueError('Expected an edition directory and full commit ID')
    folder = f'archive/games/{slug}/frames'
    files = sorted((ROOT / folder).glob('[0-9]*.png'))
    if not 2 <= len(files) <= 8:
        raise ValueError('Provide two to eight numbered PNG captures')
    frames = []
    for file in files:
        path = file.relative_to(ROOT).as_posix()
        raw = file.read_bytes()
        if raw != subprocess.check_output(['git', 'show', f'{revision}:{path}'], cwd=ROOT):
            raise ValueError(f'Unpublished changes in {path}')
        if (len(raw) > 1048576 or not raw.startswith(b'\x89PNG\r\n\x1a\n')
                or not all(0 < x <= 2048 for x in struct.unpack('>II', raw[16:24]))):
            raise ValueError(f'Invalid frame {path}')
        frames.append(dict(url=f'https://raw.githubusercontent.com/EriArk/JavaEmulator/{revision}/{path}',
                           size=len(raw), sha256=hashlib.sha256(raw).hexdigest()))
    icon = subprocess.check_output(['magick', str(files[0]), '-sample', '128x128>', '-strip', 'png:-'])
    if len(icon) > 12288:
        raise ValueError('Reduce the thumbnail colour count or dimensions')
    return dict(thumbnail=base64.b64encode(icon).decode('ascii'), frames=frames)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('slug')
    parser.add_argument('revision')
    args = parser.parse_args()
    print(json.dumps(media(args.slug, args.revision), indent=2))
