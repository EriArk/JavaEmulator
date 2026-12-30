#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""An original ARM VXP. Its timer moves a green key marker and a blue pen marker."""
from pathlib import Path
import struct
import sys

BASE = 0x100000
STATE = BASE + 0x400  # key, pen, green cell, blue cell, event history, pen X/Y, layer, buffer, flush


def program():
    code, literals, labels, names = [], [], {}, {}

    def label(name):
        labels[name] = BASE + len(code) * 4

    def load(reg, value):
        literals.append((len(code), value))
        code.append(0xe59f0000 | reg << 12)  # ldr reg, [pc, #offset]

    def resolve(name):
        names[name] = ('vm_' + name).encode('ascii') + b'\0'
        load(0, name)
        code.append(0xe12fff35)  # blx r5

    def call(name, *args):
        resolve(name)
        code.append(0xe1a0c000)  # mov ip, r0
        for i, value in enumerate(args):
            load(i, value)
        code.append(0xe12fff3c)  # blx ip

    code.extend([0xe1a0400e, 0xe1a05000])  # Save entry LR and resolver in r4 and r5.
    call('reg_sysevt_callback', 'system')
    call('reg_keyboard_callback', 'key')
    call('reg_pen_callback', 'pen')
    load(6, STATE)
    code.extend([0xe3e00000, 0xe58d0000])  # Fifth argument, transparency = -1.
    call('graphic_create_layer', 0, 0, 32, 2)
    code.append(0xe586001c)                # layer handle
    call('graphic_get_layer_buffer', 1)
    code.append(0xe5860020)                # RGB565 buffer
    resolve('graphic_flush_layer')
    code.append(0xe5860024)
    call('create_timer', 30, 'tick')
    code.append(0xe12fff14)                # bx r4
    label('system')
    code.append(0xe12fff1e)                # bx lr

    for source in ('key', 'pen'):
        label(source)
        load(3, STATE)
        if source == 'key':
            code.extend([0xe2402001, 0xe5832000])  # key = event - 1
        else:
            code.extend([0xe5831014, 0xe5832018,   # last x and y
                         0xe2002001, 0xe5832004,   # pen = event & 1
                         0xe2800004])              # distinguish pen events in history
        code.extend([0xe5931010, 0xe1801201,       # history = event | (history << 4)
                     0xe5831010, 0xe12fff1e])

    label('tick')
    code.append(0xe1a0400e)
    load(3, STATE)
    code.extend([0xe5932020, 0xe3a06000])  # r2 = first row, r6 = black
    for offset, color in [(0, 0x07e007e0), (4, 0x001f001f)]:
        load(7, color)
        code.extend([0xe5930008 + offset, 0xe7826100,  # erase the old two-pixel marker
                     0xe5931000 + offset, 0xe0800001,  # cell += held
                     0xe200000f, 0xe5830008 + offset,  # wrap at 16 and store
                     0xe7827100, 0xe2822040])          # paint and advance one row
    code.extend([0xe283001c, 0xe3a01001, 0xe593c024, 0xe12fff3c, 0xe12fff14])  # flush

    pool = bytearray()
    for name, raw in names.items():
        labels[name] = BASE + (len(code) + len(literals)) * 4 + len(pool)
        pool += raw + bytes(-len(raw) % 4)
    for index, value in literals:
        offset = (len(code) - index - 2) * 4
        assert 0 <= offset < 4096
        code[index] |= offset
        code.append(labels[value] if isinstance(value, str) else value)

    payload = struct.pack(f'<{len(code)}I', *code) + pool
    assert len(payload) <= STATE - BASE
    header = struct.pack('<16sHH5I6H', b'\x7fELF\1\1\1', 2, 40, 1, BASE, 52, 0,
                         0x5000000, 52, 32, 1, 40, 0, 0)
    segment = struct.pack('<8I', 1, 84, BASE, BASE, len(payload), STATE - BASE + 40, 7, 4)
    image = header + segment + payload
    return image + struct.pack('<11I', 0x21, 4, 6, 0x22, 4, 0, 0, 0, len(image), 0, 0)


if __name__ == '__main__':
    with Path(sys.argv[1]).open('xb') as out:
        out.write(program())
