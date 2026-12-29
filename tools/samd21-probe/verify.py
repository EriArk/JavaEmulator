#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run a generated Thumb cartridge, optionally followed by local homebrew replays."""
import argparse
import ctypes as ct
import filecmp
import hashlib
import os
from pathlib import Path
import shutil
import struct
from tempfile import TemporaryDirectory
import time
import zlib

ROOT = Path(__file__).resolve().parents[2]
BUILD = Path(os.environ.get('SAMD21_HOST_DIR') or ROOT / 'build')
BOARDS = {'gamebuinometa': (0x4000, 160, 128), 'tinyarcade': (0x10000, 96, 64)}


def diagnostic(board):
    """Write a flash page and a red pixel, wait for A, write green, sleep."""
    tiny = board == 'tinyarcade'
    base, _, _ = BOARDS[board]
    image = bytearray(192)
    struct.pack_into('<II', image, 0, 0x20008000, base + len(image) + 1)
    literals = []

    def emit(op):
        image.extend(struct.pack('<H', op))

    def literal(reg, value):
        literals.append((len(image), reg, value))
        emit(0)

    def write(address, value):
        literal(0, address)
        literal(1, value)
        emit(0x6001)  # STR r1, [r0]

    write(0x42004808, 0)  # a silent game can leave the DAC at zero
    write(0x4100401c, 0x3ff00 // 2)
    write(0x41004000, 0xa502)  # erase row
    write(0x41004000, 0xa544)  # page buffer clear
    write(0x3ff00, 0xdec0de21)
    write(0x41004000, 0xa504)  # program
    port = 0x41004410 if tiny else 0x41004490
    spi = 0x42001828
    data = (1 << 12) if tiny else (1 << 23) | 8
    write(port, 0 if tiny else 8)
    write(spi, 0xa0 if tiny else 0x2c)
    if tiny:
        write(spi, 0x40)
    write(port, data)
    write(spi, 0xf8)
    write(spi, 0)
    if not tiny:
        write(0x41004410, 1 << 27)
        write(port, 1 << 22)
    literal(0, 0x41004420 if tiny else spi)
    literal(3, 1 << (30 if tiny else 4))
    loop = len(image)
    if not tiny:
        emit(0x6001)
    emit(0x6802)  # LDR r2, [r0]
    emit(0x401a)  # ANDS r2, r3
    emit(0xd100 | (((loop - len(image) - 4) // 2) & 255))
    write(port, data)
    write(0x42004808, 512)
    write(0x42004808, 896)
    write(spi, 7)
    write(spi, 0xe0)
    emit(0xbf30)  # WFI
    emit(0xe7fd)
    if len(image) % 4:
        emit(0xbf00)
    for pc, reg, value in literals:
        off = len(image) - ((pc+4) & ~3)
        assert off % 4 == 0 and 0 <= off < 1024
        struct.pack_into('<H', image, pc, 0x4800 | (reg << 8) | (off // 4))
        image.extend(struct.pack('<I', value))
    return image


class Core:
    def __init__(self, board):
        _, self.width, self.height = BOARDS[board]
        lib = BUILD / (board + '-portable') / ('libabyss' + board + '_portable.so')
        self.core = ct.CDLL(str(lib))
        self.core.meta_open.argtypes = [ct.c_char_p, ct.c_char_p]
        self.core.meta_open.restype = self.core.meta_flush.restype = ct.c_bool
        self.core.meta_close.restype = None
        self.core.meta_frame.argtypes = [ct.c_uint8, ct.POINTER(ct.c_int16)]
        self.core.meta_frame.restype = ct.POINTER(ct.c_uint16)
        self.samples = (ct.c_int16 * 804)()

    def start(self, game, saves):
        return self.core.meta_open(os.fsencode(game), os.fsencode(saves))

    def step(self, held=0):
        pixels = self.core.meta_frame(held, self.samples)
        if pixels:
            return ct.string_at(pixels, self.width * self.height * 2)

    def stop(self):
        assert self.core.meta_flush()
        self.core.meta_close()


def test(board, folder):
    game = folder / 'game.bin'
    saves = folder / 'data'
    asset = folder / 'sd' / 'Mixed names' / 'Sound.bin'
    asset.parent.mkdir(parents=True)
    asset.write_bytes(b'test media')
    saves.mkdir()
    game.write_bytes(diagnostic(board))
    vm = Core(board)
    card, flash = saves / 'sd.img', saves / 'flash.bin'
    assert vm.start(game, saves)
    assert not vm.start(game, saves)
    assert vm.step()[:4] == b'\x00\xf8\0\0'
    assert not any(vm.samples)
    assert not vm.step() and not vm.step(32)  # idle and B
    assert vm.step(16)[:4] == b'\0\xf8\xe0\x07'
    assert max(vm.samples) > 0
    assert not vm.step(16)
    vm.stop()
    assert flash.stat().st_size == 262144
    assert flash.read_bytes()[0x3ff00:0x3ff04] == b'\x21\xde\xc0\xde'
    with card.open('r+b') as f:
        assert f.read(512)[510:] == b'\x55\xaa'
        f.seek(-512, os.SEEK_END)
        f.write(b'player')
    asset.unlink()
    assert vm.start(game, saves)
    assert vm.step()[:4] == b'\x00\xf8\0\0'
    vm.stop()
    with card.open('rb') as f:
        f.seek(-512, os.SEEK_END)
        assert f.read(6) == b'player'
    card.write_bytes(b'truncated')
    assert not vm.start(game, saves) and card.read_bytes() == b'truncated'
    card.unlink()
    flash.write_bytes(b'broken')
    assert not vm.start(game, saves) and flash.read_bytes() == b'broken' and not card.exists()
    flash.unlink()
    asset.symlink_to(game)
    assert not vm.start(game, saves) and not card.exists()
    asset.unlink()
    game.write_bytes(diagnostic('gamebuinometa' if board == 'tinyarcade' else 'tinyarcade'))
    assert not vm.start(game, saves) and not card.exists()
    print(board, 'PASS input, fresh pixels, flash, card, restart, invalid files')


def guest_save(card, tiny):
    # Read the game file through the generated FAT16 geometry. The two
    # small score files and the game directory each fit in one cluster.
    with card.open('rb') as f:
        boot = f.read(512)
        root = int.from_bytes(boot[14:16], 'little') + boot[16] * int.from_bytes(boot[22:24], 'little')
        data = root * 512 + 32 * int.from_bytes(boot[17:19], 'little')
        cluster = 512 * boot[13]

        def entry(at, alias):
            f.seek(at)
            buf = f.read(cluster)
            for pos in range(0, cluster, 32):
                if buf[pos:pos+11] == alias:
                    start, length = struct.unpack_from('<HI', buf, pos+26)
                    return data + (start-2) * cluster, length
            raise AssertionError(alias)

        folder, _ = entry(root * 512, b'JUMPROPE   ' if tiny else b'GRUNIO~1   ')
        pos, size = entry(folder, b'HISCORE    ' if tiny else b'SAVE    SAV')
        assert size == (4 if tiny else 330)
        f.seek(pos)
        return f.read(size)


def check_scores(pixels, tiny, phase):
    # Only hash the rows with the score labels. The rest of the scene animates.
    if tiny:
        area = b''.join(pixels[y*192:y*192+128] for y in range(10))
        # The record changes colour while the current score equals it.
        expected = {'start': (0x57c1f759, 8), 'record': (0x5c7dbeb6, 9),
                    'retry': (0xbdeae338, 9), 'reopen': (0xbdeae338, 9)}
    else:
        area = pixels[38*320:64*320]
        # YOUR SCORE / TOP SCORE on Game Over. This build initializes the
        # record before the SDK mounts the SD card on a new launch.
        expected = {'record': (0xa6c68f3f, '1/1'), 'retry': (0x5b90f88e, '0/1'),
                    'reopen': (0x41e1964f, '0/0')}
    checksum, scores = expected[phase]
    actual = zlib.crc32(area)
    assert actual == checksum, (phase, hex(actual), hex(checksum))
    print(phase, 'display', scores, hex(actual), flush=True)


def replay(board, folder, game, reopen_card=None):
    """Only use the specified author's binary and companion files, in a disposable save directory."""
    tiny = board == 'tinyarcade'
    sha = ('deadadd36cf4900db82ad6ab362942ff1898157a218a344eff15f36aae2ca424' if tiny else
           'fba321d0026826eaa97cac244023d0ebf49412d62467ba944e93db3b5a65638b')
    assert hashlib.sha256(game.read_bytes()).hexdigest() == sha
    if tiny:
        assert (game.parent / 'sd/Jumprope/HISCORE').read_bytes() == struct.pack('<I', 8)
    else:
        assert (game.parent / 'sd/gruniozerca-meta/SFX/menu.wav').is_file()
    vm = Core(board)
    saves = folder / 'replay'
    saves.mkdir(parents=True)
    card = saves / 'sd.img'
    written = None
    if reopen_card:
        # The argument is an earlier probe image. Never open it for guest writes.
        assert reopen_card.is_file() and reopen_card.stat().st_size == 96 * 1024 * 1024
        shutil.copyfile(reopen_card, card)
        written = guest_save(card, tiny)
    for cold in ((True,) if reopen_card else (False, True)):
        assert vm.start(game, saves)
        frames = 0
        pixels = None
        levels = set()
        if tiny:
            count = 11 if cold else 948
            presses = [(77 + 85 * i, 12, 17) for i in range(9)]
            presses.append((932, 6, 17))  # restart after the Game Over input delay
            checks = {7: 'reopen'} if cold else {7: 'start', 867: 'record', 947: 'retry'}
        else:
            count = 124 if cold else 272
            presses = [(42, 9, 16), (70, 8, 16)]
            presses += [(93, 7, 64)] if cold else [(90, 16, 2), (191, 6, 64),
                                                  (222, 7, 16), (242, 7, 64)]
            checks = {123: 'reopen'} if cold else {219: 'record', 271: 'retry'}
        for t in range(count):
            # One emulated session at a time, with idle time between batches.
            if t % 5 == 0:
                time.sleep(0.06)
            held = sum(mask for start, span, mask in presses if start <= t < start + span)
            frame = vm.step(held)
            levels.update(vm.samples)
            if frame:
                frames += 1
                pixels = frame
            if t in checks:
                phase = checks[t]
                assert pixels
                check_scores(pixels, tiny, phase)
                if phase == 'record':
                    assert vm.core.meta_flush()
                    written = guest_save(card, tiny)
        vm.stop()
        assert frames > count // 2
        score = guest_save(card, tiny)
        assert score == written
        if tiny:
            assert score == struct.pack('<I', 9)
            assert levels == {0}
        else:
            # 64 slots, no blob data, integer slot zero defined at offset 10.
            assert score[:11] == struct.pack('<4sHIB', b'grun', 64, 0, 0x80)
            assert score[74:78] == struct.pack('<I', 1)
            assert len(levels) > 100 and min(levels) < 0 < max(levels)
        print(board, 'reopen' if cold else 'play', 'fresh', frames, 'audio range',
              min(levels), max(levels), 'save', hashlib.sha256(score).hexdigest(), flush=True)
    if reopen_card:
        assert filecmp.cmp(reopen_card, card, shallow=False)
        print(board, 'PASS complete card unchanged')


if __name__ == '__main__':
    if not __debug__:
        raise RuntimeError('Enable assertions')
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--board', choices=BOARDS)
    parser.add_argument('--gruniozerca', type=Path, help='Path to imported META game.bin')
    parser.add_argument('--jumprope', type=Path, help='Path to imported Tiny Arcade game.bin')
    parser.add_argument('--reopen-card', type=Path,
                        help='Run only the cold replay on a copy of a previous 96 MiB probe card')
    args = parser.parse_args()
    fixtures = {'gamebuinometa': args.gruniozerca, 'tinyarcade': args.jumprope}
    if args.reopen_card and not fixtures.get(args.board):
        parser.error('--reopen-card requires --board and the matching game')
    with TemporaryDirectory(dir=BUILD) as tmp:
        for board in ([args.board] if args.board else BOARDS):
            folder = Path(tmp) / board
            if not args.reopen_card:
                test(board, folder)
            fixture = fixtures[board]
            if fixture:
                replay(board, folder, fixture.resolve(), args.reopen_card)
