#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Fetch only SkyEmu's ARM interpreter header and MIT license."""
import hashlib
import os
from pathlib import Path
import sys
from urllib.request import urlopen

REVISION = 'c40cef7797143a37ae57dc771cd32899e02191f9'
FILES = {'LICENSE': '1f91405749a4baea5d57b812f4c995949c5008d77a6804d956be82c40b5c5e00',
         'src/arm7.h': 'ca91de27c5d84e2c6804a2ae33534fc2a9a2bf29f359073d533576f0b1050b86'}


def prepare(dest):
    root = os.environ.get('ABYSSME_SKYEMU_SOURCES')
    for name, expected in FILES.items():
        if root:
            data = (Path(root) / name).read_bytes()
        else:
            url = f'https://raw.githubusercontent.com/skylersaleh/SkyEmu/{REVISION}/{name}'
            with urlopen(url, timeout=45) as response:
                data = response.read(1 << 20)
        if hashlib.sha256(data).hexdigest() != expected:
            raise ValueError(f'Unexpected SkyEmu input {name}')
        path = dest / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    if {p.relative_to(dest).as_posix() for p in dest.rglob('*') if p.is_file()} != FILES.keys():
        raise ValueError(f'Unexpected SkyEmu source inventory in {dest}')
    print('Verified SkyEmu ARM interpreter and license')


if __name__ == '__main__':
    prepare(Path(sys.argv[1]))
