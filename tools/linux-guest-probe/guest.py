#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Generate tiny ARM EABI shared objects without any game, SDK or firmware input."""
from pathlib import Path
from struct import pack_into
import sys


def make(folder):
    folder.mkdir()
    guest = bytearray(0x200)
    pack_into('<16sHH5I6H', guest, 0, b'\x7fELF\x01\x01\x01', 3, 40, 1, 0, 52, 0, 0x05000000,
              52, 32, 2, 0, 0, 0)
    pack_into('<8I', guest, 52, 1, 0, 0, 0, len(guest), len(guest), 5, 4096)
    pack_into('<8I', guest, 84, 2, 128, 128, 128, 24, 24, 4, 4)
    pack_into('<6I', guest, 128, 17, 0xb0, 18, 8, 0, 0)  # DT_REL, DT_RELSZ, DT_NULL
    pack_into('<2I', guest, 0xb0, 0x170, 23)  # R_ARM_RELATIVE
    pack_into('<I', guest, 0x170, 0x100)
    pack_into('<2I', guest, 0x100, 0xe0800001, 0xe12fff1e)  # add r0,r0,r1 / bx lr
    pack_into('<3H', guest, 0x108, 0x27e0, 0xdf00, 0x4770)  # gettid in Thumb
    # clone, return on the parent, write the child TID via r3, then exit the child.
    pack_into('<9I', guest, 0x110, 0xe3a07078, 0xef000000, 0xe3500000, 0x112fff1e,
              0xe3a070e0, 0xef000000, 0xe5830000, 0xe3a07001, 0xef000000)
    pack_into('<3I', guest, 0x140, 0xe1a07003, 0xef000000, 0xe12fff1e)  # syscall in r3
    (folder / 'App.so').write_bytes(guest)
    (folder / 'truncated.so').write_bytes(guest[:56])
    guest[4] = 2
    (folder / 'wrong-abi.so').write_bytes(guest)
    guest[4] = 1
    guest[144] = 4
    (folder / 'missing-null.so').write_bytes(guest)
    pack_into('<6I', guest, 128, 5, 0x180, 1, 0, 0, 0)
    guest[0x180:0x18a] = b'../App.so\0'
    (folder / 'bad-path.so').write_bytes(guest)
    (folder / 'symlink.so').symlink_to('App.so')


if __name__ == '__main__':
    make(Path(sys.argv[1]))
