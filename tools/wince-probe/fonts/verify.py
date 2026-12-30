#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Read-only checks for the Reborn font inputs, with optional upstream comparisons."""
import argparse
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import re
import sys
import tarfile

import sfnt


ENGINE = Path(__file__).resolve().parents[3] / 'engines/wince-portable'
KERNEL = 'giz/crates/pocket-kernel/'
FONTS = KERNEL + 'assets/fonts/'
NOTICE = 'gizmondo-portable.txt'

# Freeze the reviewed subset independently of future source kit updates.
# Hash of "sha256  basename\n" lines ordered by basename, with LF endings.
REVIEWED = '4678e5288d42eeee0606f6f9e0e0177f40894e7881b013f06b155453351f1411'
DEB = '3d5c47480067b9615f6bf9b0eda6eefcab9d837af609827015445e8e759b5b8c'
VERA = '3a84126ce11ef404d1453438e35450b9e0838220d262059e56cd8496ac6f5d15'
GENTTF = '9c5b09bf5d92f3e5b36d82707fd127125ab441901cd858f9518753e75067a2da'
WINE_SOURCE = {
    'wine/LICENSE': 'ae025f125a5d639f0f7abe5146efa1e3d7453cc10b744b2910806fa3f46626ef',
    'wine/fonts/genttf.ff': GENTTF,
}
WINE = {
    'tahoma.ttf': 'WineTahoma.ttf',
    'tahomabd.ttf': 'WineTahoma-Bold.ttf',
    'tahoma.sfd': 'WineTahoma-Regular.sfd',
    'tahomabd.sfd': 'WineTahoma-Bold.sfd',
}
LIBERATION = {f'Liberation{family}-{style}.ttf'
              for family in ('Mono', 'Sans', 'Serif')
              for style in ('Regular', 'Bold', 'Italic', 'BoldItalic')}


def pins(path):
    result = {}
    for line in path.read_text(encoding='utf-8').splitlines():
        digest, name = line.split()
        if name in result:
            raise ValueError(f'Duplicate pin for {name}')
        result[name] = digest
    return result


def read(path, digest=None):
    if path.is_symlink() or not path.is_file():
        raise ValueError(f'Expected a regular file at {path}')
    if path.stat().st_size > 2 << 20:
        raise ValueError(f'Oversized input at {path}')
    data = path.read_bytes()
    if digest and sha256(data).hexdigest() != digest:
        raise ValueError(f'SHA-256 mismatch for {path}')
    return data


def kit_fonts(root):
    sources = pins(ENGINE / 'sources.sha256')
    for name, digest in WINE_SOURCE.items():
        if sources.get(name) != digest:
            raise ValueError(f'Unexpected Wine source pin: {name}')
        read(root / name, digest)
    subset = {key[len(FONTS):]: digest for key, digest in sources.items()
              if key.startswith(FONTS)}
    inventory = ''.join(f'{subset[name]}  {name}\n' for name in sorted(subset))
    if sha256(inventory.encode()).hexdigest() != REVIEWED:
        raise ValueError('Font inventory changed since review')
    folder = root / FONTS
    if folder.is_symlink() or {p.name for p in folder.iterdir()} != subset.keys():
        raise ValueError(f'Unexpected font inventory at {folder}')
    fonts = {name: read(folder / name, subset[name]) for name in sorted(subset)}
    source = KERNEL + 'src/text.rs'
    renderer = read(root / source, sources[source]).decode('utf-8')
    embedded = re.findall(r'include_bytes!\("\.\./assets/fonts/([^"]+)"\)', renderer)
    if sorted(embedded) != sorted(name for name in fonts if name.endswith('.ttf')):
        raise ValueError('Reborn font includes differ from the TTF inventory')
    return fonts


def compare(label, actual, expected):
    if actual != expected:
        raise ValueError(f'Content mismatch for {label}')


def check_metadata(fonts):
    for name in sorted(LIBERATION):
        sfnt.check_liberation(fonts[name], name)
    regular = sfnt.check_wine(fonts['WineTahoma.ttf'], fonts['WineTahoma-Regular.sfd'],
                              'WineTahoma')
    bold = sfnt.check_wine(fonts['WineTahoma-Bold.ttf'], fonts['WineTahoma-Bold.sfd'],
                           'WineTahomaBold')
    return regular, bold


def check_debian(package, fonts):
    # Only this exact Debian ar archive is accepted. Check before decompressing.
    deb = read(package, DEB)
    offset = 8
    while offset < len(deb):
        header = deb[offset:offset + 60]
        size = int(header[48:58])
        offset += 60
        if header[:16].rstrip() == b'data.tar.xz':
            break
        offset += size + size % 2
    else:
        raise ValueError('Missing Debian data archive')

    seen = set()
    prefix = './usr/share/fonts/truetype/liberation/'
    with tarfile.open(fileobj=BytesIO(deb[offset:offset + size]), mode='r|xz') as archive:
        for member in archive:
            if not member.name.endswith('.ttf'):
                continue
            name = Path(member.name).name
            if (not member.isfile() or member.name != prefix + name or
                    name not in LIBERATION or name in seen):
                raise ValueError(f'Unexpected Debian font member {member.name}')
            compare(name, archive.extractfile(member).read(), fonts[name])
            seen.add(name)
    if seen != LIBERATION:
        raise ValueError('Incomplete Debian font set')


def check_references(folder, fonts):
    check_debian(folder / 'liberation.deb', fonts)
    for name, local in WINE.items():
        compare(name, read(folder / ('wine-11.0-' + name)), fonts[local])


def check_materials(folder, fonts):
    read(folder / 'genttf.ff', GENTTF)
    compare('Wine LGPL', read(folder / 'COPYING.LIB'), fonts['LICENSE-Wine-LGPL-2.1.txt'])
    compare('Liberation OFL', read(folder / 'liberation-LICENSE'), fonts['LICENSE-Liberation.txt'])
    vera = read(folder / 'vera.tar.gz', VERA)
    with tarfile.open(fileobj=BytesIO(vera), mode='r:gz') as archive:
        copyright_text = archive.extractfile('ttf-bitstream-vera-1.10/COPYRIGHT.TXT').read()
    # The grant is rewrapped in Reborn. Exclude the introduction and FAQ only.
    grant = copyright_text.split(b'Copyright\n=========\n', 1)[1].split(b'\nCopyright FAQ\n', 1)[0]
    compare('Bitstream Vera grant', grant.split(), fonts['LICENSE-Bitstream-Vera.txt'].split())


def check_notice(path, fonts):
    data = read(path, pins(ENGINE / 'notices.sha256')[NOTICE])
    for credit in (b'Wine Tahoma Regular and Bold, Wine 11.0, LGPL-2.1-or-later',
                   b'Copyright (c) 2004 Larry Snyder. Based on Bitstream Vera Sans',
                   b'wine/fonts/genttf.ff', b'Unmodified Debian fonts-liberation 1:2.1.5-3',
                   b'https://github.com/wine-mirror/wine/tree/db11d0fe6a169c457e23d007e20404643d067aa8/fonts'):
        if data.count(credit) != 1:
            raise ValueError(f'Expected a unique font attribution: {credit!r}')
    for name, body in fonts.items():
        if name.endswith('.txt'):
            block = f'Reborn font data {name}\n\n'.encode() + body.strip() + b'\n'
            if data.count(block) != 1:
                raise ValueError(f'Expected one complete notice for {name}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('kit', type=Path, help='portable/gizmondo source kit directory')
    parser.add_argument('--references', type=Path, help='directory with liberation.deb and wine-11.0-*')
    parser.add_argument('--materials', type=Path, help='directory with upstream licenses and genttf.ff')
    parser.add_argument('--notice', type=Path, help='generated gizmondo-portable.txt')
    args = parser.parse_args()
    try:
        fonts = kit_fonts(args.kit)
        print('Reborn kit verified (14 TTF includes, 2 SFD sources, 4 texts)')
        regular, bold = check_metadata(fonts)
        print(f'Font credits and licenses verified, Wine Unicode advances match ({regular} regular, {bold} bold)')
        if args.references:
            check_references(args.references, fonts)
            print('Debian 1:2.1.5-3 and Wine 11.0 verified (12 TTF and 2 TTF/SFD pairs)')
        if args.materials:
            check_materials(args.materials, fonts)
            print('Wine generator, LGPL, OFL and Bitstream Vera grant verified')
        if args.notice:
            check_notice(args.notice, fonts)
            print('Pinned Gizmondo notice verified (4 font texts)')
    except (OSError, ValueError, KeyError, tarfile.TarError) as exc:
        sys.exit(f'Font verification failed: {exc}')


if __name__ == '__main__':
    main()
