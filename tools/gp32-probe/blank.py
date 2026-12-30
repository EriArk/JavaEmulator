#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise a Java-generated blank card with the existing local yAnl probe."""
import argparse
from hashlib import sha256
from pathlib import Path
import struct
from tempfile import TemporaryDirectory

from song import (A, BLOCK, DOWN, GAME, L, PAGE, R, RIGHT, SELECT, START, UP,
                  core, edited, entry, frames, module, page, require)


def check_blank(image):
    require(len(image) == 512 * BLOCK, 'wrong geometry')
    reserved = bytearray(b'\xff' * BLOCK)
    reserved[517::PAGE] = bytes(16)
    cis = bytes.fromhex('0103d901ff1802df01200400000000ff').ljust(256, b'\xff')
    require(image[:BLOCK] == reserved and image[BLOCK:BLOCK + PAGE] == page(cis * 2), 'bad CIS')
    require(image[BLOCK + PAGE:2 * BLOCK] == b'\xff' * (BLOCK - PAGE), 'extra CIS data')
    require(image[6 * BLOCK:] == b'\xff' * (506 * BLOCK), 'unexpected allocated block')

    data = bytearray()
    for n in range(64):
        pos = 2 * BLOCK + n * PAGE
        sector = image[pos:pos + 512]
        require(image[pos:pos + PAGE] == page(sector, n // 16), f'bad tags or ECC at {n}')
        data.extend(sector)
    require(struct.unpack_from('<B3xII', data, 450) == (1, 27, 7973), 'wrong partition')
    require(all(data[n * 512 + 510:(n + 1) * 512] == b'\x55\xaa' for n in (0, 27)), 'signature')
    bpb = struct.unpack_from('<HBHBHHBHHHII', data, 27 * 512 + 11)
    require(bpb == (512, 16, 1, 2, 256, 7973, 248, 2, 16, 4, 27, 0), 'wrong FAT12 layout')
    fat = bytes.fromhex('f8ffffff0f').ljust(1024, b'\0')
    require(data[28 * 512:32 * 512] == fat * 2, 'expected cluster 2 only')
    root = entry(b'GPETC', 16, 2)
    etc = entry(b'.', 16, 2) + entry(b'..', 16, 0)
    require(data[32 * 512:] == root.ljust(8192, b'\0') + etc.ljust(8192, b'\0'), 'extra entries')
    print('Verified blank FAT12, GPETC, tags and ECC', sha256(image).hexdigest())


def save(card, expected):
    for buttons in (SELECT, R, START | L, RIGHT, RIGHT, SELECT | UP):
        frames(buttons, 3)
        frames(0, 4)
    before = core.checkpoint()
    require(module(before) == expected, 'edit failed')
    frames(SELECT | START, 2)
    frames(0, 22)
    require(core.lib.card_flush() and not core.restore(before), 'card did not change')
    print('Saved card', sha256(card.read_bytes()).hexdigest())


def reopen(expected):
    for buttons, release in ((A, 9), (DOWN, 4), (START, 9), (START, 18), (SELECT, 4)):
        frames(buttons, 3)
        frames(0, release)
    require(module(core.checkpoint()) == expected, 'active module differs from the saved edit')
    print('Reopened MOD', len(expected), sha256(expected).hexdigest())


def run(args, saves):
    card = saves / 'homebrew.portable.smc'
    if args.blank:
        image, partial = (path.read_bytes() for path in args.blank)
        check_blank(image)
        require(0 < len(partial) < len(image) and image.startswith(partial), 'wrong short write')
        short = saves / 'interrupted'
        short.mkdir()
        (short / card.name).write_bytes(partial)
        require(not core.lib.gp_open(bytes(args.game), bytes(short)), 'accepted partial card')
        require((short / card.name).read_bytes() == partial, 'modified partial card')
    else:
        image = args.saved.read_bytes()
    # The native core sees only a disposable copy, never the source path.
    card.write_bytes(image)
    require(core.lib.gp_open(bytes(args.game), bytes(saves)), 'cannot open yAnl')
    try:
        frames(0, 46)
        expected = edited(module(core.checkpoint()))
        if args.blank:
            save(card, expected)
            with args.saved.open('xb') as output:
                output.write(card.read_bytes())
        else:
            reopen(expected)
            require(core.lib.card_flush() and card.read_bytes() == image, 'reload changed card')
    finally:
        core.lib.gp_close()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game', type=Path)
    parser.add_argument('saved', type=Path, help='New test output for save, then input for reopen')
    parser.add_argument('--blank', type=Path, nargs=2, metavar=('IMAGE', 'SHORT_WRITE'))
    args = parser.parse_args()
    require(sha256(args.game.read_bytes()).hexdigest() == GAME, 'wrong yAnl release')
    with TemporaryDirectory() as folder:
        run(args, Path(folder))
