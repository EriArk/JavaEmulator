#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Stage the fixed MRE decoder and font subset alongside the SkyEmu header."""
import hashlib
import os
from pathlib import Path
import sys
from urllib.request import urlopen

MINIMP3 = '142823796ab8efa55e1bf11406028f3be77ecceb'
FONT = 'unifont-16.0.04.hex.gz'
FILES = {
    'minimp3/minimp3.h': 'f9592be69e8b94044e9da6f45f993c9708000abae38cf6f44b70c699de55b509',
    'minimp3/LICENSE': '6a1ee543e5282cd9061881edf462e6fdab181f328da71fc2c9a6950a80e94d01',
    FONT: 'f9c8c7802453f47be02677176aeac2342ee96d354fad7a26cedcce48e68e1d9f',
}


def prepare(dest):
    source = os.environ.get('ABYSSME_MRE_SOURCES')
    for name, digest in FILES.items():
        if source:
            data = (Path(source) / name).read_bytes()
        elif name == FONT and 'MRE_UNIFONT' in os.environ:
            data = Path(os.environ['MRE_UNIFONT']).read_bytes()
        else:
            url = (f'https://unifoundry.com/pub/unifont/unifont-16.0.04/font-builds/{FONT}'
                   if name == FONT else
                   f'https://raw.githubusercontent.com/lieff/minimp3/{MINIMP3}/{Path(name).name}')
            with urlopen(url, timeout=45) as f:
                data = f.read(2 << 20)
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError(f'Unexpected MRE input {name}')
        path = dest / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    files = {p.relative_to(dest).as_posix() for p in dest.rglob('*') if p.is_file()}
    if files != FILES.keys() | {'sky/LICENSE', 'sky/src/arm7.h'}:
        raise ValueError(f'Unexpected MRE source inventory in {dest}')
    print('Verified MRE source inventory, font and decoder')


if __name__ == '__main__':
    prepare(Path(sys.argv[1]))
