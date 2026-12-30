#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build a private ARM WinCE edition of the existing MIT Dock Push cartridge."""
import argparse
from hashlib import sha256
from pathlib import Path
import struct
import subprocess

HERE = Path(__file__).resolve().parent
GAMES = HERE.parents[2] / 'archive/games'
FILES = {
    'dock-push/game.c': 'e75436efb86a0545ee973ef5c3b7f9a7463b0656da1cdf4abed1dae25309de55',
    'dock-push/LICENSE': '83712231c1b2457751bbfedda0507430f28222525ced94e34664379a6f2edb88',
    'microkit/LICENSE': '83712231c1b2457751bbfedda0507430f28222525ced94e34664379a6f2edb88',
    'microkit/colour.h': 'ba54ae798d63e8ad32f23805168a45660971906b4769c88e5ad3df4b8f12a5e0',
    'microkit/draw.h': '6af70826cfa817e8b7221fb86e66a2ee46662daa5d2c5f1db983b084f0c6f40e',
}
IMPORTS = (
    ('gx.dll', ('?GXOpenDisplay@@YAHPAUHWND__@@K@Z', '?GXOpenInput@@YAHXZ',
                '?GXGetDefaultKeys@@YA?AUGXKeyList@@H@Z',
                '?GXGetDisplayProperties@@YA?AUGXDisplayProperties@@XZ',
                '?GXBeginDraw@@YAPAXXZ', '?GXEndDraw@@YAHXZ')),
    ('coredll.dll', ('GetAsyncKeyState',)),
)


def image(text):
    """Fixed-base PE32. game.ld places the IAT at 0x13080 and BSS at 0x14000."""
    if not 0 < len(text) <= 0x2000:
        raise ValueError('Unexpected linked game size')
    code = text.ljust((len(text) + 511) & ~511, b'\0')
    header, data = bytearray(512), bytearray(512)
    struct.pack_into('<2s58xI', header, 0, b'MZ', 0x80)
    struct.pack_into('<4sHHIIIHH', header, 0x80, b'PE\0\0', 0x1c0, 2, 0, 0, 0, 224, 0x103)
    struct.pack_into('<HBB6I', header, 0x98, 0x10b, 1, 0, len(code), 512, 0x2000,
                     0x1000, 0x1000, 0x3000)
    struct.pack_into('<3I6H4IHH6I', header, 0x98 + 28, 0x10000, 4096, 512, 4, 0, 1, 0, 4, 0,
                     0, 0x6000, 512, 0, 9, 0, 65536, 4096, 65536, 4096, 0, 16)
    struct.pack_into('<II', header, 0x98 + 96 + 8, 0x3000, 60)
    struct.pack_into('<II', header, 0x98 + 96 + 12 * 8, 0x3080, 36)
    struct.pack_into('<8s6I2HI', header, 0x178, b'.text', len(text), 0x1000, len(code),
                     512, 0, 0, 0, 0, 0x60000020)
    struct.pack_into('<8s6I2HI', header, 0x178 + 40, b'.data', 0x3000, 0x3000, 512,
                     512 + len(code), 0, 0, 0, 0, 0xc0000040)
    entry, name = 0, 0xd0
    for i, (dll, symbols) in enumerate(IMPORTS):
        offset = 0xb0 + i * 16
        struct.pack_into('<16s', data, offset, dll.encode())
        struct.pack_into('<5I', data, i * 20, 0x3040 + entry, 0, 0, 0x3000 + offset, 0x3080 + entry)
        for symbol in symbols:
            for table in (0x40, 0x80):
                struct.pack_into('<I', data, table + entry, 0x3000 + name)
            struct.pack_into(f'<H{len(symbol)+1}s', data, name, 0, symbol.encode())
            name += (len(symbol) + 4) & ~1
            entry += 4
        entry += 4
    return header + code + data


def build(out, clang, lld):
    out.mkdir()
    (out / 'dock-push').mkdir()
    (out / 'microkit').mkdir()
    for name, digest in FILES.items():
        data = (GAMES / name).read_bytes()
        if sha256(data).hexdigest() != digest:
            raise ValueError(f'Check the edition of {name}')
        if name == 'microkit/colour.h':
            edge = data[data.index(b'static int edge(void)'):]
            data = (HERE / 'gapi.h').read_bytes() + b'\n' + edge
        (out / name).write_bytes(data)
    subprocess.run([clang, '--target=armv5te-none-eabi', '-marm', '-mfloat-abi=soft',
                    '-Os', '-ffreestanding', '-fno-builtin', '-ffunction-sections',
                    '-Wall', '-Wextra', '-Werror', '-c', 'dock-push/game.c', '-o', 'game.o'],
                   cwd=out, check=True)
    subprocess.run([lld, '--threads=1', '--oformat=binary', '-T', HERE / 'game.ld',
                    'game.o', '-o', 'game.bin'], cwd=out, check=True)
    pe = image((out / 'game.bin').read_bytes())
    (out / 'DockPush.exe').write_bytes(pe)
    print('DockPush.exe', len(pe), sha256(pe).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('out', type=Path)
    parser.add_argument('--clang', default='clang')
    parser.add_argument('--lld', default='ld.lld')
    args = parser.parse_args()
    build(args.out, args.clang, args.lld)
