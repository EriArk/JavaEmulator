# SPDX-License-Identifier: GPL-3.0-only
"""Small original machine-code fixtures for the desktop test. Never stage as system files."""
from pathlib import Path
import sys


def jump_bank():
    # Use the public calling convention of Inufuto's example cartridges.
    # The program window starts at $4000, the data window at $8000. A
    # short trampoline in RAM continues execution while switching banks.
    rom = bytearray(512 * 1024)
    init = bytearray.fromhex('78 d8 a2 ff 9a a9 02 85 41 85 30 a9 80 85 34 a9 0d 85 81')
    def ram(start, code):
        for i, byte in enumerate(bytes.fromhex(code)):
            init.extend([0xa9, byte, 0x8d, (start+i) & 255, (start+i) >> 8])
    # Timer 1 service. Run the program's own callback through ($92).
    ram(0xf00, '48 64 30 20 10 0f a9 02 85 30 68 40')
    ram(0xf10, '6c 92 00')
    ram(0xf20, 'a9 01 85 33 58 4c 00 40')
    # No firmware mixer in this test. Sound commands return immediately.
    ram(0xf80, '60')
    init.extend(bytes.fromhex('4c 20 0f'))
    rom[0x4000:0x4000+len(init)] = init
    rom[0x7ff2:0x7ff4] = bytes.fromhex('00 0f')
    rom[0x7ffc:0x7ffe] = bytes.fromhex('00 40')
    return rom


def hartung():
    # BIOS jumps to a test cartridge. Configure port C as LCD + speaker
    # output, select both chips and mirror keys to the first LCD row.
    boot = bytes.fromhex('54 00 80').ljust(4096, b'\0')
    cart = bytearray.fromhex('69 00 4d d4 69 06 4d c2 24 00 40 34 01 40')
    cart.extend(bytes.fromhex('69 af 3a 69 b8 3a'))
    loop = len(cart)
    cart.extend(bytes.fromhex('69 00 3a 4c c0 3b 69 16 4d c2'))
    cart.extend(bytes(104))
    cart.extend(bytes.fromhex('69 06 4d c2'))
    cart.extend(bytes(104))
    cart.extend([0x54, loop, 0x80])
    return boot, cart.ljust(0x8000, b'\0')


def epoch():
    # Jump to a 78C06 program, start the speaker timer, then sample row 2
    # on port C and latch that byte on all three LCDs via ports A and B.
    boot = bytes.fromhex('54 00 40').ljust(4096, b'\0')
    cart = bytearray.fromhex('69 00 4d c4 69 00 4d c9 69 20 4d c6 19')
    cart.extend(bytes.fromhex('69 39 4d c1 69 7a 4d c0 69 78 4d c0'))
    loop = len(cart)
    cart.extend(bytes.fromhex('69 00 4d c1 69 7a 4d c0 69 78 4d c0'))
    cart.extend(bytes.fromhex('4c c2 4d c1 69 7e 4d c0 69 7c 4d c0'))
    cart.extend([0x54, loop, 0x40])
    return boot, cart


def timetop(color):
    # A short ST2204 program selects LCD memory, tests the GM-220 expansion
    # bank, copies a cartridge page by DMA and mirrors the D-pad to the LCD.
    rom = bytearray(512 * 1024)
    code = bytearray.fromhex('78 d8 a9 02 85 41')
    if color:
        code.extend(bytes.fromhex('a9 01 85 35 a9 e4 8d 00 80 ad 00 80 8d 00 02'))
    code.extend(bytes.fromhex('a9 80 85 36 85 29 a9 01 85 2a a9 02 85 2b a9 ff 85 2c'))
    loop = len(code)
    code.extend(bytes.fromhex('a5 01 8d 08 02 e6 14'))
    code.extend([0x4c, loop, 0x40])
    rom[0x4000:0x4000+len(code)] = code
    rom[0x7ffc:0x7ffe] = bytes.fromhex('00 40')
    return rom, (bytes(range(256)) * 128)


def write(dest):
    dest.mkdir(parents=True, exist_ok=True)
    (dest / 'jump.bin').write_bytes(jump_bank())
    for name, (bios, image) in [('gmaster', hartung()), ('gamepock', epoch()),
                                 ('gameking', timetop(False)), ('gamekin3', timetop(True))]:
        (dest / (name + '.bios')).write_bytes(bios)
        (dest / (name + '.cart')).write_bytes(image)


if __name__ == '__main__':
    write(Path(sys.argv[1]))


def sharp(model, width):
    """Drive A0 from Start (Tiger) or serial D0 (R-Zone) and play a tone."""
    tiger = model == 'tbatmana'
    music = tiger or model == 'rzbatfor'
    rom = bytearray(4096)
    pos = 0xdc0
    code = []
    if music:
        code += [0x61, 0, 0x60, 0x31]  # PRE, SME
        if not tiger:
            code += [0x63, 0x62, 0x62, 0x62, 0x6d]  # S4 = light, S1 = load
    else:
        code += [0x63]  # SM510 S1 = light
    code += [0x5f, 0x60]
    for op in code:
        rom[pos] = op
        pos = (pos & ~63) | ((pos & 63) >> 1) | (32 if pos & 3 in (0, 3) else 0)
    loop = [0x50 if music else 0x6a, 0x10]  # KTA, EXC
    if not music:
        loop += [0x21, 0x61, 0x20, 0x61]  # R1 buzzer, R2 low
    for op in loop + [0x80 | (pos & 63)]:
        rom[pos] = op
        pos = (pos & ~63) | ((pos & 63) >> 1) | (32 if pos & 3 in (0, 3) else 0)
    svg = (f"<svg width='{width}' height='360'>"
           f"<g><title>0.0.{3 if tiger else 0}</title>"
           "<rect width='8' height='8'/></g></svg>").encode()
    return bytes(rom) + (bytes([0x12])*256 if music else b'') + svg
