#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Verify Xump Wiz game files and cold progress from isolated replay.py runs."""
import argparse
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from struct import unpack, unpack_from
from zlib import crc32, decompress


PACK = '7fbf9bba91f2be0ec84ddeb768d5f4f469b6fba04343327e4a97af7561575285'
MODEL = 57
IDENTITY = 0x5e4d3182


class Reader(BytesIO):
    def number(self):
        return unpack('<I', self.read(4))[0]

    def field(self):
        length = self.number()
        data = self.read(length)
        assert len(data) == length
        return data


def saved(path, magic):
    raw = path.read_bytes()
    assert crc32(raw[:-4]) == unpack_from('<I', raw, len(raw) - 4)[0], path
    stream = Reader(raw[:-4])
    assert (stream.read(4), stream.number(), stream.number()) == (magic, MODEL, IDENTITY), path
    files = {}
    for _ in range(stream.number()):
        name, payload = stream.field(), stream.field()
        assert name not in files
        files[name] = payload
    if magic == b'GSF1':
        assert not stream.read(1)
    return files, stream


def slot_pages(path, expected, tick):
    # Check the overlay separately before reading the game's own RAM.
    # The Wiz globals used here all lie in the first MiB.
    files, stream = saved(path, b'GSS1')
    assert files == expected
    state = stream.field()
    assert len(state) == 58216
    # ArmState and 15 words precede the frame counter in this GSS1 layout.
    assert unpack_from('<I', state, 280 + 15 * 4)[0] == tick, path
    imports = {stream.field() for _ in range(stream.number())}
    assert {b'fwrite', b'fprintf', b'fread'} <= imports
    for _ in range(stream.number()):
        stream.number()
        stream.field()
    pages = {}
    while True:
        address = stream.number()
        if address == 0x06000000:
            break
        data = stream.field()
        if address < 0x100000:
            page = decompress(data)
            assert len(page) == 65536
            assert address not in pages and address % 65536 == 0
            pages[address] = page
    assert not stream.read(1)
    return pages


def original_config(pack):
    data = pack.read_bytes()
    assert sha256(data).hexdigest() == PACK and crc32(data) == IDENTITY
    stream = Reader(data)
    assert (stream.read(4), stream.number(), stream.number()) == (b'GPH1', MODEL, 8)
    members = {}
    for _ in range(8):
        n, size = stream.number(), stream.number()
        name = stream.read(n)
        members[name] = stream.read(size)
    assert not stream.read(1) and b'xump.hi' not in members
    config = members[b'xump.cfg']
    assert len(config) == 331 and b'last_pw=' not in config
    return config


def check_exit(directory):
    raw = directory / 'saves' / 'gph.files'
    data = raw.read_bytes()
    assert data == (directory / 'cold-saves' / 'gph.files').read_bytes()
    files, _ = saved(raw, b'GSF1')
    assert set(files) == {b'xump.cfg', b'xump.hi'}
    print(directory.name, len(data), sha256(data).hexdigest())
    return files


def check_records(root, config):
    assert not (root / 'name/saves/gph.files').exists()
    before = check_exit(root / 'before')
    fixed = check_exit(root / 'exit')
    for filename in ('saves/slot.gphstate', 'continuation.sha256'):
        assert (root / 'exit' / filename).read_bytes() == (root / 'before' / filename).read_bytes()
    assert before[b'xump.cfg'] == b''
    lines = fixed[b'xump.cfg'].splitlines(keepends=True)
    password = lines.pop(3)
    assert password.startswith(b'last_pw=') and len(password) == 13 and password.endswith(b'\n')
    assert b''.join(lines) == config
    raw = (root / 'exit/saves/gph.files').read_bytes()
    assert sha256(raw).hexdigest() == '3cd9652ab87a098d56e1f3535b99580c546326a7171bebfa319b15c219475a5d'
    hi = fixed[b'xump.hi']
    assert hi == before[b'xump.hi'] and len(hi) == 66
    scores = unpack_from('<6I', hi)
    assert scores == (512, 438, 316, 263, 210, 120) and hi[45:52] == b'Z0    \0'
    print('Wiz config grew by one line, fourth score', scores[3], 'Z0')
    return fixed


def board(frame):
    # Zero-based tiles on Wiz level 03. Ignore the new score, lives and backdrop.
    assert len(frame) == 320 * 240 * 4
    cells = [(x, 5) for x in (3, 4, 15, 16)] + [(x, 6) for x in range(3, 17)]
    cells += [(9, y) for y in range(7, 11)] + [(x, 11) for x in range(3, 10)] + [(3, 12), (4, 12)]
    rows = []
    for x, y in cells:
        for row in range(16 * y, 16 * y + 16):
            start = (320 * row + 16 * x) * 4
            rows.append(frame[start:start + 64])
    return b''.join(rows)


def check_continue(root):
    password = (root / 'win/saved.xrgb').read_bytes()
    assert len(password) == 307200 and password == (root / 'continue/308.xrgb').read_bytes()
    first = (root / 'menu/1163.xrgb').read_bytes()
    cold = (root / 'continue/330.xrgb').read_bytes()
    assert first[:48 * 1280] != cold[:48 * 1280]
    assert board(first) == board(cold)
    print('Identical password frame and 31 level 03 cells, board SHA-256', sha256(board(first)).hexdigest())


def check_settings(root, fixed):
    # Closing the host at the menu does not call Xump's EXIT handler.
    assert (root / 'volume/saves/gph.files').read_bytes() == (root / 'exit/saves/gph.files').read_bytes()
    rewritten = check_exit(root / 'rewrite')
    expected = fixed[b'xump.cfg'].replace(b'mus_volume=100\n', b'mus_volume=90\n', 1)
    assert len(expected) == 343 and rewritten[b'xump.cfg'] == expected
    assert rewritten[b'xump.hi'] == fixed[b'xump.hi']
    return rewritten


def check_ram(root, fixed, rewritten):
    hi = fixed[b'xump.hi']
    boots = {}
    # Addresses observed in this executable only. The two boot slots use
    # the same tick with the same inputs and different copies of gph.files.
    for run, tick, overlay, volume in [('name', 1304, {}, 100), ('boot', 85, fixed, 100),
                                       ('continue', 334, fixed, 100), ('settings', 536, fixed, 100),
                                       ('volume', 583, fixed, 90), ('reopen', 85, rewritten, 90)]:
        pages = slot_pages(root / run / 'saves/slot.gphstate', overlay, tick)
        assert pages[0xd0000][0x487c:0x48a6] == hi[24:], run
        assert pages[0xd0000][0x48a8:0x48c0] == hi[:24], run
        assert unpack_from('<I', pages[0x50000], 0x5338)[0] == volume, run
        if run in ('boot', 'reopen'):
            boots[run] = pages
    original = boots['boot']
    page = bytearray(original[0x50000])
    page[0x5338] = 90
    assert {**original, 0x50000: bytes(page)} == boots['reopen']
    print('Six score and name records matched. Only music volume changed in the first MiB at tick 85.')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('pack', type=Path, help='pinned Wiz GPH1')
    parser.add_argument('work', type=Path, help='private runs from 2026-12-30-gamepark-progress.md')
    args = parser.parse_args()
    if not __debug__:
        parser.error('Use Python with assertions enabled')
    fixed = check_records(args.work, original_config(args.pack))
    check_continue(args.work)
    rewritten = check_settings(args.work, fixed)
    check_ram(args.work, fixed, rewritten)


if __name__ == '__main__':
    main()
