#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Generate deterministic ARM and Thumb-entry WinCE PE32 images with real imports."""
from hashlib import sha256
from pathlib import Path
import struct
import sys
from zipfile import ZipFile, ZipInfo

IMPORTS = ('__rt_udiv', '__muls', 'memset', 'InterlockedExchangeAdd')
BASE = 0x10000
DATA = BASE + 0x2000
IAT = DATA + 0x60
RESULT = DATA + 0x100
DEST = DATA + 0x140


def image(thumb):
    pe = bytearray(0x600)

    def put(offset, fmt, *values):
        struct.pack_into('<' + fmt, pe, offset, *values)

    put(0, '2s', b'MZ')
    put(0x3c, 'I', 0x80)
    put(0x80, '4sHHIIIHH', b'PE\0\0', 0x1c2 if thumb else 0x1c0, 2, 0, 0, 0, 224, 0x103)
    put(0x98, 'HBB6I', 0x10b, 1, 0, 512, 512, 0, 0x1000, 0x1000, 0x2000)
    put(0x98 + 28, '3I6H4IHH6I', BASE, 4096, 512, 4, 0, 1, 0, 4, 0, 0, 0x3000, 512, 0,
        9, 0, 65536, 4096, 65536, 4096, 0, 16)
    put(0x98 + 96 + 8, 'II', 0x2000, 40)
    put(0x98 + 96 + 12 * 8, 'II', IAT - BASE, 20)
    for i, (name, flags) in enumerate([(b'.text', 0x60000020), (b'.data', 0xc0000040)]):
        put(0x178 + i * 40, '8s6I2HI', name, 512, (i + 1) * 4096, 512, (i + 1) * 512,
            0, 0, 0, 0, flags)
    put(0x400, '5I', 0x2040, 0, 0, 0x2030, IAT - BASE)
    put(0x430, '12s', b'coredll.dll')
    for i, name in enumerate(IMPORTS):
        rva = 0x2080 + i * 32
        put(0x440 + i * 4, 'I', rva)
        put(0x460 + i * 4, 'I', rva)
        put(0x480 + i * 32, 'H30s', 0, name.encode())

    # Thumb starts with two instructions before BX PC. This exercises slice
    # resumption and ARM interworking when the kernel uses a one-op budget.
    if thumb:
        put(0x200, '4H', 0x2001, 0x3001, 0x4778, 0x46c0)
    entry = 0x208 if thumb else 0x200
    ops = [0xe92d47f0]  # push {r4-r10,lr}
    for i, value in enumerate([IAT, RESULT, DEST, 0x40600000, 0x41400000]):
        literal = 0x300 + 4 * i
        ops.append(0xe59f0000 | ((5 + i) << 12) | (literal - entry - len(ops) * 4 - 8))
        put(literal, 'I', value)
    ops += [
        0xe3a00005, 0xe3a01025, 0xe595c000, 0xe12fff3c,  # __rt_udiv(5, 37)
        0xe4860004, 0xe4861004,                          # quotient and remainder
        0xe1a00008, 0xe1a01009, 0xe595c004, 0xe12fff3c,  # __muls(3.5, 12)
        0xe4860004, 0xe1a00007, 0xe3a010a5, 0xe3a02010,
        0xe595c008, 0xe12fff3c, 0xe4860004,              # memset(dst, 0xa5, 16)
        0xe1a00007, 0xe3a01001, 0xe595c00c, 0xe12fff3c,  # InterlockedExchangeAdd(dst, 1)
        0xe4860004, 0xe3a00000, 0xe8bd87f0,              # store old word, return 0
    ]
    put(entry, f'{len(ops)}I', *ops)
    return bytes(pe)


def generate(directory):
    directory.mkdir(parents=True, exist_ok=False)
    for mode in ('arm', 'thumb'):
        data = image(mode == 'thumb')
        (directory / (mode + '.exe')).write_bytes(data)
        with ZipFile(directory / (mode + '.zip'), 'x') as archive:
            member = ZipInfo('Probe.exe', date_time=(2000, 1, 1, 0, 0, 0))
            member.create_system = 3
            member.external_attr = 0o100644 << 16
            archive.writestr(member, data)
        print(mode, sha256(data).hexdigest(), flush=True)


if __name__ == '__main__':
    generate(Path(sys.argv[1]))
