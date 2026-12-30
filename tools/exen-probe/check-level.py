#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Verify the two Crazy Cobra continuations recorded with level.cpp."""
import argparse
from hashlib import sha256
from pathlib import Path
from zlib import crc32

LCD_BYTES = 132 * 176 * 4
PCM_BYTES_PER_MS = 48 * 2 * 2


def trace(root, name):
    return [line.split() for line in (root / (name + '.trace')).read_text().splitlines()]


def compare(root, before, after, start, end):
    original, replay = trace(root, before), trace(root, after)
    index = next(i for i, row in enumerate(original) if int(row[0]) == start)
    mark = original[index]
    # The recording advanced 37 ms during a note without a new submission.
    # The restored buffer is delivered once, before the remaining 88 ms.
    assert mark[1:3] == ['37', '0'] and int(mark[6]) and int(mark[8])
    assert replay[0][:3] == [str(start), '0', '1']
    assert mark[3:5] == replay[0][3:5] and mark[8:] == replay[0][8:]
    assert replay[1][1] == '88' and replay[1:] == original[index + 1:]
    assert int(replay[-1][0]) == end
    for prev, row in zip(replay, replay[1:]):
        assert int(prev[0]) + int(row[1]) == int(row[0])

    def identical(name, skip=0):
        with (root / before / name).open('rb') as source:
            source.seek(skip)
            data = source.read()
        assert data and data == (root / after / name).read_bytes(), name
        return data

    lcd = identical('lcd.argb', index * LCD_BYTES)
    audio = identical('sound.pcm', (start - int(original[0][0])) * PCM_BYTES_PER_MS)
    state = identical('final.exp2')
    eeprom = identical('portable/eeprom.bin')
    assert len(lcd) == len(replay) * LCD_BYTES
    assert len(audio) == (end - start) * PCM_BYTES_PER_MS
    assert state[:4] == b'EXP2' and eeprom[:4] == b'EEP1'
    assert len(eeprom) == 2064 and state[44:2092] == eeprom[12:-4]
    for data in (state, eeprom):
        assert crc32(data[:-4]) == int.from_bytes(data[-4:], 'little')
    delivered = sum(int(row[2]) for row in replay[1:])
    nonzero = sum(int(row[6]) for row in replay[1:])
    peak = max(int(row[7]) for row in replay[1:])
    print(f'{after} {start}-{end} ms, restored image plus {len(replay)-1} intervals, '
          f'{delivered} submissions, ARGB {crc32(lcd[LCD_BYTES:]):08x}, '
          f'PCM {len(audio)} bytes {crc32(audio):08x}, {nonzero} nonzero, peak {peak}, '
          f'EXP2 {len(state)} bytes {crc32(state[:-4]):08x}, EEP1 {sha256(eeprom).hexdigest()}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('--arena', action='store_true', help='also compare the level 003 pickup')
    args = parser.parse_args()
    if not __debug__:
        parser.error('run with assertions enabled')
    root = args.root
    compare(root, 'record', 'replay', 17912, 32750)
    assert (root / 'record/portable/slot.exnstate').read_bytes() == (
        root / 'replay/portable/slot.exnstate').read_bytes()
    assert sha256((root / 'record/portable/eeprom.bin').read_bytes()).hexdigest() == (
        'c44611db5e7f772b55afbcfe3110fb1261c4698cf7056c3d51c916d2169a5d91')
    screens = {int(r[0]): r[3] for r in trace(root, 'next')}
    assert screens[4500] == 'bc81706f' and screens[10500] == '3eb0dbbc'
    if args.arena:
        compare(root, 'control', 'rescue', 12912, 13912)


if __name__ == '__main__':
    main()
