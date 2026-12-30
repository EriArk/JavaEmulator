# SPDX-License-Identifier: GPL-3.0-only
"""Small original machine-code fixtures for the desktop test. Never stage as system files."""
from pathlib import Path
import sys


def jump_bank(count_effects=False, *, trace_sound=False):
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
    # No firmware mixer. Either log the call arguments or use the older
    # counter for A = $4b at $0ffb. Both return without producing sound.
    if trace_sound:
        # $0f3f counts bytes in a 16-entry log at $0f40. Read the script
        # through the pointer in ($80) before the next call can change it.
        ram(0xf80,
            '08 78 48 da 5a ae 3f 0f e0 40 b0 43 '  # save flags/A/X/Y, skip if full
            '9d 40 0f c9 44 f0 30 '                 # command, branch to rate
            'c9 4a f0 04 c9 4b d0 2d '             # only play A/B have scripts
            'a5 82 48 a5 83 48 '                    # save scratch pointer
            'b2 80 85 82 a0 01 b1 80 85 83 '        # $82/$83 = script
            'b2 82 9d 41 0f b1 82 9d 42 0f '        # ID and terminator
            'c8 b1 80 9d 43 0f '                    # repeat count
            '68 85 83 68 85 82 80 05 '              # restore scratch pointer
            'b2 80 9d 41 0f '                       # $44 rate index
            'e8 e8 e8 e8 8e 3f 0f '                 # advance by four bytes
            '7a fa 68 28 60')
    else:
        ram(0xf80, '08 c9 4b d0 03 ee fb 0f 28 60' if count_effects else '60')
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


def hartung_windows():
    # Select both displays and copy one byte from each 8 KiB cartridge
    # window to consecutive columns. Run from the MCU so even a bad read
    # reports its value instead of executing padding as code.
    code = bytearray.fromhex('69 00 4d d4 69 06 4d c2 24 00 40 34 01 40 69 af 3a 69 b8 3a 69 00 3a')
    for high in (0x80, 0xa0, 0xc0, 0xe0):
        code.extend([0x24, 0x10, high, 0x2a, 0x3b])
    code.extend([0x54, len(code), 0])
    return code.ljust(4096, b'\0')


def epoch(first_row=False):
    # Jump to a 78C06 program, start the speaker timer, then sample a row
    # on port C and latch that byte on all three LCDs via ports A and B.
    boot = bytes.fromhex('54 00 40').ljust(4096, b'\0')
    cart = bytearray.fromhex('69 00 4d c4 69 00 4d c9 69 20 4d c6 19')
    cart.extend(bytes.fromhex('69 39 4d c1 69 7a 4d c0 69 78 4d c0'))
    loop = len(cart)
    pins = 0xb8 if first_row else 0x78
    cart.extend([0x69, 0, 0x4d, 0xc1, 0x69, pins + 2, 0x4d, 0xc0, 0x69, pins, 0x4d, 0xc0])
    cart.extend([0x4c, 0xc2, 0x4d, 0xc1, 0x69, pins + 6, 0x4d, 0xc0, 0x69, pins + 4, 0x4d, 0xc0])
    cart.extend([0x54, loop, 0x40])
    return boot, cart


def epoch_pages(starts):
    # Write distinct rows on all three controllers, then select independent
    # start pages between data writes. The next write must still use page 3.
    code = bytearray.fromhex('69 00 4d c4')

    def strobe(value, chips=7, data=False):
        pins = (chips << 3) | (4 if data else 0)
        code.extend([0x69, value, 0x4d, 0xc1, 0x69, pins + 2, 0x4d, 0xc0, 0x69, pins, 0x4d, 0xc0])

    strobe(0x39)
    for page in range(4):
        strobe(page << 6)
        strobe(1 << page, data=True)
    for index, start in enumerate(starts):
        strobe(0x3e | (start << 6), 1 << index)
    strobe(0x7e, data=True)
    strobe(0xc0 | 25, 4)
    strobe(0x81, 4, data=True)
    code.extend([0x54, len(code), 0])
    return code.ljust(4096, b'\0')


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
