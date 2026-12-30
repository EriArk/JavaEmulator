#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check digital Tiny Arcade inputs through a generated Thumb program and its OLED output."""
import struct
from pathlib import Path
from tempfile import TemporaryDirectory

from verify import BOARDS, BUILD, Core


def cartridge(port):
    # r0 = OUT, r1 = SERCOM4.DATA, r2/r3 = IN for groups A/B.
    literals = (port + 0x10, 0x42001828, port + 0x20, port + 0xa0)
    code = [0] * len(literals)
    # SSD1331 RGB565, one 28-pixel row. Repeated writes wrap to its start.
    for value in (0xa0, 0x40, 0x15, 0, 27, 0x75, 0, 0):
        code.extend((0x2400 | value, 0x700c))  # MOVS r4, #value / STRB r4, [r1]
    code.extend((0x2401, 0x0324, 0x6004))  # Set PA12 for display data.
    loop = len(code)
    for reg in (2, 3):
        for op, count in ((0x6800, 1), (0x8800, 2), (0x7800, 4)):  # LDR, LDRH, LDRB
            for index in range(count):
                code.append(op | (index << 6) | (reg << 3) | 4)
                # Send all 32 bits of r4 including the zero extension, low byte first.
                code.append(0x700c)
                for _ in range(3):
                    code.extend((0x0a24, 0x700c))  # LSRS r4, r4, #8 / STRB r4, [r1]
    code.append(0xe000 | ((loop - len(code) - 2) & 0x7ff))
    if len(code) & 1:
        code.append(0xbf00)
    for reg in range(len(literals)):
        offset = len(code) // 2 + reg - (reg // 2 + 1)
        code[reg] = 0x4800 | (reg << 8) | offset
    image = bytearray(192)
    struct.pack_into('<II', image, 0, 0x20008000, BOARDS['tinyarcade'][0] + len(image) + 1)
    image.extend(struct.pack(f'<{len(code)}H4I', *code, *literals))
    return image


def check(vm, mask, pa, pb):
    screen = vm.step(mask)
    assert screen, 'guest did not draw'
    # The display receives the high byte of each RGB565 pixel first.
    raw = struct.pack('>28H', *struct.unpack_from('<28H', screen))
    for group, start, pins in (('A', 0, pa), ('B', 28, pb)):
        values = struct.unpack_from('<7I', raw, start)
        expected = (pins, pins & 0xffff, pins >> 16, *pins.to_bytes(4, 'little'))
        assert values == expected, (f'held={mask:#04x} P{group} word/halves/bytes '
                                    f'got {list(map(hex, values))} expected {list(map(hex, expected))}')


def run(port):
    with TemporaryDirectory(dir=BUILD) as tmp:
        folder = Path(tmp)
        game = folder / 'game.bin'
        game.write_bytes(cartridge(port))
        (folder / 'sd.img').write_bytes(bytes(512))
        vm = Core('tinyarcade')
        assert vm.start(game, folder)
        try:
            # PA08 is grounded. All six controls are active low.
            check(vm, 0, 0xfffffeff, 0xffffffff)
            check(vm, 0x14, 0xbffffeff, 0xfffffeff)  # Right + A
            check(vm, 0x14, 0xbffffeff, 0xfffffeff)  # held
            check(vm, 0x04, 0xfffffeff, 0xfffffeff)  # release A
            check(vm, 0x22, 0x7ffffeff, 0xfffffff7)  # Left + B
            check(vm, 0x08, 0xfffffef7, 0xffffffff)  # Up
            check(vm, 0x01, 0xfffffeff, 0xfffffffb)  # Down
            check(vm, 0, 0xfffffeff, 0xffffffff)
        finally:
            vm.stop()
        print(f'PASS {port:#x} Tiny Arcade digital controls, word, halfword and byte reads')


if __name__ == '__main__':
    if not __debug__:
        raise RuntimeError('Enable assertions')
    run(0x41004400)
    run(0x60000000)  # IOBUS alias
