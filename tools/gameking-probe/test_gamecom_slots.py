#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Replay a two-cartridge selection and the SM8521 saved-data prompt."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

from test_gamecom import Host, PALETTE, cell, command, files, jump, load, mov, rom, store
from test_gamecom_restore import HEADER, SIZE, TAG, cpu_state, step, update_crc

A = 1 << 8
UP = 1 << 4
PROMPT = HEADER + 109


def selection(host, folder):
    path = command(folder, *files(folder))
    assert host.start(path, folder)
    assert host.run(A)[:3] == [27, 228, 127] and host.slot() == 2
    saved = host.save()
    assert len(saved) == SIZE and saved[HEADER + 25] == 2

    def play():
        results = []
        for keys, pen in [(A, -1), (A | UP, 0), (0, 0x9c), (0, -1)]:
            host.pen(pen)
            results.append((*step(host, keys), host.slot()))
        return results

    expected = play()
    assert [row[-1] for row in expected] == [2, 2, 1, 1]
    host.close()
    assert host.start(path, folder) and host.load(saved) and host.save() == saved
    immediate = host.slot()
    assert play() == expected
    host.close()
    print('PASS slot 2, before next frame', immediate, 'then 2, 2, 1, 1 with matching LCD, PCM and states')


def guest(folder):
    # Latch slot 2, then clear both P3 select bits. All subsequent fetches
    # in the 0x6000 window depend on the saved latch.
    boot = mov(0x1d, 0xf0) + mov(0x26, 3) + mov(0x17, 0x80) + mov(0x17, 0)
    boot += mov(0x27, 0x20) + jump(0x6020)
    (folder / 'internal.bin').write_bytes(rom(4096, 0x20, boot))
    # The pinned core admits the first call to bank 3 at 0x5e11 and
    # returns directly from later calls. Count admitted calls in SRAM.
    prompt = load(0xe001) + b'\x08\x00' + store(0xe001) + store(cell(1)) + b'\xf8'
    (folder / 'external.bin').write_bytes(rom(262144, 0x7e11, prompt))
    first, second = folder / 'first.tgc', folder / 'second.tgc'
    for slot, path in enumerate((first, second), 1):
        # BBS and BBC on P0 bit 7 wait for A and its release. Rewrite
        # the slot marker from cartridge code during both wait loops.
        poll = mov(0x16, 0x7f) + mov(0x15, 255) + mov(0, slot) + store(0xe000) + store(cell(0))
        back = (-len(poll) - 3) & 255
        code = poll + bytes([0x8f, 0x14, back]) + b'\x49\x5e\x11'
        code += poll + bytes([0x87, 0x14, back]) + jump(0x6020)
        path.write_bytes(rom(32768, 0x20, code))
    return command(folder, folder, first, second)


def sample(host, folder, keys):
    screen, pcm, state = step(host, keys)
    assert host.slot() == 2 and state[HEADER + 25] == 2
    assert 0x6020 <= int.from_bytes(state[HEADER + 4:HEADER + 6], 'little') < 0x6050
    assert host.flush()
    battery = (folder / 'gamecom.sram').read_bytes()
    assert len(battery) == 8192 and battery[0] == 2
    for x in range(2):
        assert battery[x] == sum(PALETTE.index(host.frame[y*200+x]) << (6-2*y) for y in range(4))
    return screen, pcm, state, battery


def prompts(host, folder):
    path = guest(folder)
    assert host.start(path, folder)
    before = sample(host, folder, 0)
    first = sample(host, folder, A)
    release = sample(host, folder, 0)
    second = sample(host, folder, A)
    assert [row[3][1] for row in (before, first, release, second)] == [0, 1, 1, 1]
    assert host.load(before[2]) and host.save() == before[2]
    rewind = sample(host, folder, A)
    host.close()
    assert host.start(path, folder) and host.load(first[2]) and host.save() == first[2]
    resumed = sample(host, folder, 0)
    replay = sample(host, folder, A)
    print('Prompt counts after rewind and reopen', rewind[3][1], replay[3][1], 'expected 1 1')
    assert rewind == first and resumed == release and replay == second
    invalid = bytearray(second[2])
    invalid[PROMPT] = 2
    assert not host.load(update_crc(invalid)) and host.save() == second[2]
    host.close()
    print('PASS slot 2 program, A press and release, prompt, SRAM and invalid flag')


def previous(old, host, folder):
    path = guest(folder)
    assert old.start(path, folder)
    before = sample(old, folder, 0)[2]
    first = sample(old, folder, A)
    old.close()
    assert host.start(path, folder)
    for state in (first[2], before):
        assert len(state) == SIZE and not state[PROMPT]
        assert host.load(state) and host.save() == state
    current = sample(host, folder, A)
    host.close()
    assert current[:2] == first[:2] and current[3] == first[3]
    # Apart from audio on pre-GCA1 hosts, only the prompt byte and CRC change.
    comparable = bytearray(current[2])
    assert comparable[PROMPT] == 1
    comparable[PROMPT] = 0
    prior = update_crc(comparable)
    if first[2][TAG:TAG+4] == bytes(4):
        prior = cpu_state(prior)
    assert prior == first[2]
    assert old.start(path, folder) and old.load(current[2])
    downgraded = old.save()
    assert not downgraded[PROMPT]
    old.close()
    assert host.start(path, folder) and host.load(downgraded) and host.save() == downgraded
    host.close()
    print('PASS previous states before and after prompt, upgrade, downgrade and reload')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--previous', type=Path, action='append', default=[],
                        help='Earlier host library without the prompt flag. Repeat for multiple builds.')
    args = parser.parse_args()
    if not __debug__:
        parser.error('Enable assertions')
    core = Host(args.lib)
    for check in (selection, prompts):
        with TemporaryDirectory(prefix='Game.com slots ') as tmp:
            check(core, Path(tmp).resolve())
    for library in args.previous:
        with TemporaryDirectory(prefix='Game.com previous ') as tmp:
            previous(Host(library), core, Path(tmp).resolve())
