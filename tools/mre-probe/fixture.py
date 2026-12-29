#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Assemble an original MRE test phone program. No SDK, runtime or guest data."""
from pathlib import Path
import struct
import sys
import zlib

BASE = 0x100000


def program(compressed=False):
    # The application resolves symbols via R0 at entry. PAINT fills the first
    # pixel red. A key makes it green. A pen tap makes it blue.
    words, fixups, labels, data = [], [], {}, {}

    def anchor(name):
        labels[name] = BASE + 4 * len(words)

    def load(reg, value):
        fixups.append((len(words), value))
        words.append(0xe59f0000 | reg << 12)  # ldr reg,[pc,#imm]

    def call(name, *args):
        # R4 holds our return address and R5 the symbol lookup service.
        data[name] = ('vm_' + name).encode('ascii') + b'\0'
        load(0, name)
        words.append(0xe12fff35)  # blx r5
        words.append(0xe1a0c000)  # mov ip,r0
        for i, arg in enumerate(args):
            if i < 4:
                load(i, arg)
            else:
                load(6, arg)
                words.append(0xe58d6000 | (4 * (i - 4)))
        words.append(0xe12fff3c)  # blx ip

    def begin(name, event, color):
        anchor(name)
        words.extend([0xe3500000 | event, 0x112fff1e, 0xe1a0400e])  # cmp, bxne lr, mov r4,lr
        if name == 'paint':
            call('graphic_create_layer', 0, 0, 240, 320, 0xffffffff)
            load(1, 'layer')
            words.append(0xe5810000)
            # The first handle is 1. Store the returned buffer address.
            call('graphic_get_layer_buffer', 1)
            load(1, 'pixels')
            words.append(0xe5810000)
        load(1, 'pixels')
        words.append(0xe5911000)
        load(2, color)
        words.append(0xe5812000)
        call('graphic_flush_layer', 'layer', 1)
        words.append(0xe12fff14)  # bx r4

    words.extend([0xe1a0400e, 0xe1a05000])
    call('reg_sysevt_callback', 'paint')
    call('reg_keyboard_callback', 'key')
    call('reg_pen_callback', 'pen')
    words.append(0xe12fff14)
    begin('paint', 1, 0xf800)
    begin('key', 2, 0x07e0)
    begin('pen', 1, 0x001f)
    data.update(layer=bytes(4), pixels=bytes(4))
    pool = bytearray()
    head_size = (len(words) + len(fixups)) * 4
    for name, blob in data.items():
        labels[name] = BASE + head_size + len(pool)
        pool += blob + bytes(-len(blob) % 4)
    for pos, label in fixups:
        delta = (len(words) - pos - 2) * 4
        assert 0 <= delta < 4096
        words[pos] |= delta
        words.append(labels[label] if isinstance(label, str) else label)
    payload = struct.pack('<%dI' % len(words), *words) + pool
    header = struct.pack('<16sHH5I6H', b'\x7fELF\1\1\1', 2, 40, 1, BASE, 52, 0, 0x5000000,
                         52, 32, 1, 40, 0, 0)
    ph = struct.pack('<8I', 1, 84, BASE, BASE, len(payload), len(payload), 7, 4)
    image = header + ph + payload
    if compressed:
        image = zlib.compress(image)
    tags = struct.pack('<11I', 0x21, 4, 6, 0x22, 4, int(compressed), 0, 0, len(image), 0, 0)
    return image + tags


if __name__ == '__main__':
    Path(sys.argv[1]).write_bytes(program())
