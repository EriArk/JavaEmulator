#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Use the pinned GPLv3 ELF definitions and symbol helpers, with a new checked reader."""
from hashlib import sha256
import os
from pathlib import Path
import sys
from urllib.request import urlopen

REVISION = '0b3fafa406720012b81c64bae13695d4356607c1'
FILES = {
    'src/elf_loader.cpp': '6ed65ba58aa29df9226ed1e49db16693875f60c512315fe9a4e8a1ec1aaf9467',
    'src/elf_loader.h': 'd7904ee7a9cce6d9bfd27f8a2e6f2d3da2b40b3517b212d739943721809f7ce2',
    'LICENSE': '3972dc9744f6499f0f9b2dbf76696f2ae7ad8af9b23dde66d6af86c9dfb36986',
}


def prepare(dest, generated):
    directory = os.environ.get('OSP_HLE_SOURCES')
    for name, digest in FILES.items():
        if directory:
            data = (Path(directory) / name).read_bytes()
        else:
            url = f'https://raw.githubusercontent.com/mariotaku/bada-hle/{REVISION}/{name}'
            with urlopen(url, timeout=45) as response:
                data = response.read(128 * 1024)
        if sha256(data).hexdigest() != digest:
            raise ValueError(f'Unexpected bada-hle file {name}')
        path = dest / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    if {p.relative_to(dest).as_posix() for p in dest.rglob('*') if p.is_file()} != FILES.keys():
        raise ValueError(f'Unexpected bada-hle inventory in {dest}')
    helpers = (dest / 'src/elf_loader.cpp').read_text().split('bool ElfImage::load(', 1)[0]
    generated.mkdir(parents=True, exist_ok=True)
    (generated / 'symbols.inc').write_text(
        '// mariotaku/bada-hle GPLv3. AbyssME, 2026-12-26. Use system ELF definitions\n'
        '// and a separate bounded loader. Retain the symbol helpers.\n' +
        helpers.replace('#include "compat/elf.h"', '#include <elf.h>'))
    print('Verified bada-hle symbols and license')


if __name__ == '__main__':
    prepare(Path(sys.argv[1]), Path(sys.argv[2]))
