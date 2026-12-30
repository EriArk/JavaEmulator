#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Edit, save and reopen a MOD in a local yAnl GXB on generated SmartMedia."""
import argparse
from hashlib import sha256
from pathlib import Path
import struct
from tempfile import TemporaryDirectory
from zlib import crc32

from yanl import A, DOWN, GAME, L, R, RIGHT, SELECT, START, UP, core, require


PAGE = core.PAGE
BLOCK = PAGE * 16
MARKER = b'Test marker\n'
SIZE = 34236
CELL = 1084 + 8 * 1024 + 6 * 16  # MOD header, pattern 8, row 6, first channel
ORIGINAL = '786d1d3d2eebc399a7bed057440363b36209928a20afb2598a2330734994708f'
BROWSER = '58246ca0fae252bf15d584c1e5211e7605de6d3e64919b3e44a748fd7a1f681b'
EDIT = '7b9d3d66d4abbf93f083976f0d8b4f3968b207eac6c9c2a73fcbb8eb3de042fa'


def ecc(data):
    """Inverted parity pairs for the byte and bit addresses in a 256-byte half."""
    parity = 0xffffff
    columns = 0
    for row, byte in enumerate(data):
        columns ^= byte
        if bin(byte).count('1') & 1:
            for bit in range(8):
                parity ^= 1 << (2 * bit + ((row >> bit) & 1))
    for index in range(8):
        if columns & (1 << index):
            for bit in range(3):
                parity ^= 1 << (18 + 2 * bit + ((index >> bit) & 1))
    return parity.to_bytes(3, 'little')


def page(data, block=None):
    address = b'\xff\xff'
    if block is not None:
        tag = 0x1000 | (block << 1)
        address = (tag | bin(tag).count('1') % 2).to_bytes(2, 'big')
    return data + b'\xff' * 6 + address + ecc(data[256:]) + address + ecc(data[:256])


def entry(name, attr, cluster, size=0):
    return struct.pack('<11sB14xHI', name.ljust(11), attr, cluster, size)


def blank_card():
    """4 MiB NAND with a synthetic CIS and a FAT12 partition at sector 27."""
    image = bytearray(b'\xff' * (512 * BLOCK))
    for row in range(16):
        image[row * PAGE + 517] = 0  # Reserve the first block.
    cis = bytes.fromhex('0103d901ff1802df01200400000000ff').ljust(256, b'\xff')
    image[BLOCK:BLOCK + PAGE] = page(cis * 2)

    # Only the first five logical blocks need backing pages. The root starts
    # at sector 32, followed by a 16-sector cluster for each existing entry.
    data = bytearray(80 * 512)
    struct.pack_into('<8BII', data, 446, 0, 1, 12, 0, 1, 3, 16, 124, 27, 7973)
    struct.pack_into('<3s8sHBHBHHBHHHII3BI11s8s', data, 27 * 512,
                     b'\xeb\x3c\x90', b'ABYSSME ', 512, 16, 1, 2, 256, 7973, 248,
                     2, 16, 4, 27, 0, 128, 0, 41, 0x12345678, b'ABYSSME    ', b'FAT12   ')
    for sector in (0, 27):
        data[sector * 512 + 510:(sector + 1) * 512] = b'\x55\xaa'
    for sector in (28, 30):
        data[sector * 512:sector * 512 + 6] = b'\xf8' + b'\xff' * 5
    data[32 * 512:32 * 512 + 64] = entry(b'GPETC', 16, 2) + entry(b'CONTROL TXT', 32, 3, len(MARKER))
    data[48 * 512:48 * 512 + 64] = entry(b'.', 16, 2) + entry(b'..', 16, 0)
    data[64 * 512:64 * 512 + len(MARKER)] = MARKER
    for sector in range(80):
        pos = 2 * BLOCK + sector * PAGE
        image[pos:pos + PAGE] = page(data[sector * 512:(sector + 1) * 512], sector // 16)
    return image


def read_song(image):
    """Inspect the generated volume independently of the guest's file routines."""
    require(len(image) == 512 * BLOCK, 'wrong card geometry')
    blocks = {}
    for pos in range(2 * BLOCK, len(image), BLOCK):
        tag = int.from_bytes(image[pos + 518:pos + 520], 'big')
        if tag == 0xffff:
            continue
        number = (tag & 0x7ff) >> 1
        require(number < 500 and number not in blocks, 'bad logical block mapping')
        data = bytearray()
        for offset in range(pos, pos + BLOCK, PAGE):
            sector = image[offset:offset + 512]
            require(image[offset:offset + PAGE] == page(sector, number), 'bad page or spare bytes')
            data.extend(sector)
        blocks[number] = data

    fat = blocks[1][12 * 512:14 * 512]
    require(fat == blocks[1][14 * 512:], 'FAT copies disagree')

    def lookup(directory, name, attr):
        for offset in range(0, len(directory), 32):
            if directory[offset:offset + 11] == name.ljust(11):
                require(directory[offset + 11] == attr, f'wrong attributes for {name!r}')
                return struct.unpack_from('<HI', directory, offset + 26)
        raise AssertionError(f'missing entry {name!r}')

    # For this BPB, cluster 2 begins at logical block 3.
    control, length = lookup(blocks[2], b'CONTROL TXT', 32)
    require(blocks[control + 1][:length] == MARKER, 'existing file changed')
    etc, _ = lookup(blocks[2], b'GPETC', 16)
    folder, _ = lookup(blocks[etc + 1], b'MYMOD', 16)
    cluster, size = lookup(blocks[folder + 1], b'RADIX2__MOD', 32)
    require(size == SIZE, 'wrong MOD size')
    song = bytearray()
    while len(song) < size:
        require(2 <= cluster < 499, 'invalid song cluster')
        song.extend(blocks[cluster + 1])
        pair = struct.unpack_from('<H', fat, cluster * 3 // 2)[0]
        cluster = (pair >> (4 if cluster & 1 else 0)) & 0xfff
    require(cluster >= 0xff8, 'unterminated song chain')
    return song[:size]


def module(state):
    # Read the live MOD player's modraw and patterndata pointers for this
    # GXB and version-1 slot. A matching file in an inactive buffer is insufficient.
    base, = struct.unpack_from('<I', state, 0x193264)
    patterns, = struct.unpack_from('<I', state, 0x192d50)
    require(patterns == base + 1084, 'unexpected active pattern address')
    start = 0xe34 + base - core.GP_RAM
    require(start >= 0xe34 and start + SIZE <= len(state) - 4, 'invalid module address')
    return state[start:start + SIZE]


def edited(original):
    require(sha256(original).hexdigest() == ORIGINAL, 'unexpected default MOD')
    result = bytearray(original)
    require(result[CELL:CELL + 4] == bytes.fromhex('01fc1c10'), 'wrong original note')
    result[CELL:CELL + 2] = bytes.fromhex('021a')
    return result


def frames(buttons, count, screen=None):
    for _ in range(count):
        core.lib.gp_frame(buttons, core.pixels, core.stereo)
    if screen is not None:
        require(crc32(core.pixels) == screen, f'expected XRGB {screen:08x}, got {crc32(core.pixels):08x}')


def edit(browser):
    if browser:
        previous = browser.read_bytes()
        require(sha256(previous).hexdigest() == BROWSER and core.restore(previous), 'wrong browser slot')
    else:
        frames(0, 46, 0x0ebde805)
    expected = edited(module(core.checkpoint()))
    for buttons in (SELECT, R, START | L, RIGHT, RIGHT, SELECT | UP):
        frames(buttons, 3)
        frames(0, 4)
    state = core.checkpoint()
    require(module(state) == expected, 'period change failed')
    require(sha256(state).hexdigest() == EDIT, 'unexpected pre-save state')
    return state


def save(state, card):
    require(sha256(state).hexdigest() == EDIT and core.restore(state), 'wrong edit slot')
    frames(SELECT | START, 2)
    frames(0, 22, 0xf9d01537)
    # yAnl shows the same message even when file creation fails.
    require(core.lib.card_flush(), 'card flush failed')
    image = card.read_bytes()
    require(read_song(image) == module(state), 'saved MOD differs from the edit')
    require(not core.restore(state), 'stale state accepted after a card change')
    return image


def reopen(image):
    # Start with the card alone. Never load a state in this process.
    frames(0, 46, 0x0ebde805)
    expected = edited(module(core.checkpoint()))
    require(read_song(image) == expected, 'wrong song on the restarted card')
    frames(A, 3)
    frames(0, 9, 0x38ee5d9d)    # GPETC
    frames(DOWN, 3)
    frames(0, 4, 0x4895cccc)    # MYMOD
    frames(START, 3)
    frames(0, 9, 0x2ec48a2b)    # RADIX2__.MOD
    frames(START, 3)
    frames(0, 18)
    frames(SELECT, 3)
    frames(0, 4, 0x47b35c2f)
    require(module(core.checkpoint()) == expected, 'tracker did not open the saved MOD')
    require(min(core.stereo) < max(core.stereo) and crc32(core.stereo) == 0x095005e3, 'unexpected PCM')
    print('Active MOD', sha256(expected).hexdigest(), 'period 538')


def run(args, saves):
    slot = args.run / 'frame-88.slot'
    output = args.run / 'saved.smc'
    if args.mode == 'edit':
        args.run.mkdir()
    image = output.read_bytes() if args.mode == 'reopen' else blank_card()
    card = saves / 'homebrew.portable.smc'
    card.write_bytes(image)
    require(core.lib.gp_open(bytes(args.game), bytes(saves)), 'cannot open yAnl')
    try:
        if args.mode == 'edit':
            with slot.open('xb') as out:
                out.write(edit(args.browser_slot))
        elif args.mode == 'save':
            image = save(slot.read_bytes(), card)
            with output.open('xb') as out:
                out.write(image)
        else:
            reopen(image)
        require(core.lib.card_flush() and card.read_bytes() == image, 'additional card write')
        print(args.mode, 'card', sha256(image).hexdigest())
    finally:
        core.lib.gp_close()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path)
    parser.add_argument('run', type=Path, help='New private output directory for edit, then reuse it')
    parser.add_argument('mode', choices=('edit', 'save', 'reopen'))
    parser.add_argument('--browser-slot', type=Path, help='Resume edit from the pre-46 browser state')
    args = parser.parse_args()
    if args.browser_slot and args.mode != 'edit':
        parser.error('--browser-slot is only valid for edit')
    require(sha256(args.game.read_bytes()).hexdigest() == GAME, 'wrong yAnl release')
    with TemporaryDirectory() as temp:
        run(args, Path(temp))
