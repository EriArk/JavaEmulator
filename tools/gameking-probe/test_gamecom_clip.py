#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the Game.com mixer when a guest starts or replaces a clip mid-frame."""
import argparse
from pathlib import Path
import struct
from tempfile import TemporaryDirectory

from test_gamecom import Host, command, jump, mov, rom
from test_gamecom_restore import HEADER, MIXER, step


def guest(folder, playing, sync):
    # Call the bank 2 stream hook, then return to our internal program.
    call = b'\x49\x23\x54'
    code = mov(0x1d, 0xf0) + mov(0x1b, 0x38) + mov(0x25, 2)
    code += mov(2, 0x60) + mov(3, 0) + mov(4, 32) + mov(6, 0)
    code += mov(0x17, 0x40) + mov(7, 16 if playing else 0) + call
    # MOV R0,0 and DBNZ R0,-2 take 6 + 255 * 10 + 6 cycles per loop.
    code += (mov(0, 0) + b'\x70\xfe') * 48
    code += mov(0x17, 0x80) + mov(7, 16)
    # Rewriting the unchanged SGC advances the mixer at cycle 123060.
    # MOV R0,0 takes the same time. No sample falls between that write
    # and entry at cycle 123076, so the programs must sound identical.
    code += mov(0x40 if sync else 0, 0) + call
    code += jump(0x1020 + len(code))
    (folder / 'internal.bin').write_bytes(rom(4096, 0x20, code))
    (folder / 'external.bin').write_bytes(rom(262144, 0x4354, b'\xf8'))
    first, second = folder / 'first.tgc', folder / 'second.tgc'
    first.write_bytes(rom(32768, 0, b'\xf0' * 512))
    second.write_bytes(rom(32768, 0, b'\x0f' * 512))
    return command(folder, folder, first, second)


def run(host, folder, playing, sync):
    path = guest(folder, playing, sync)
    assert host.start(path, folder)
    _, before, saved = step(host, 0)
    assert bool(any(before)) == playing
    assert saved[MIXER + 77] == int(playing)
    expected = step(host, 0)
    host.close()
    assert host.start(path, folder) and host.load(saved) and host.save() == saved
    assert step(host, 0) == expected
    host.close()
    _, pcm, state = expected
    assert state[MIXER + 77] == 2
    stereo = memoryview(pcm).cast('h')
    assert stereo[::2] == stereo[1::2]
    cycles = struct.unpack_from('<Q', state, HEADER + 36)[0]
    cursor = struct.unpack_from('<H', state, MIXER + 74)[0]
    return list(stereo[::2]), cursor, cycles


def verify(host, folder):
    failures = []
    for playing in (False, True):
        name = 'replace' if playing else 'start'
        control, position, end = run(host, folder, playing, True)
        pcm, cursor, cycles = run(host, folder, playing, False)
        assert end == cycles and 163840 <= end < 163860
        assert position == end * 44100 // 4915200 - 123076 * 44100 // 4915200
        # Of the 1104 samples before entry, 735 belong to frame one.
        # Interpolation first touches sample 369 at output index 401.
        if not playing:
            assert not any(control[:401]) and control[401] != 0
        else:
            assert any(control[:401])
        differing = sum(a != b for a, b in zip(control, pcm))
        print(name, 'different stereo pairs', differing, 'of', len(pcm),
              'clip cursor', cursor, 'expected', position)
        if differing or cursor != position:
            failures.append(name)
    assert not failures, failures


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    args = parser.parse_args()
    if not __debug__:
        parser.error('Enable assertions')
    with TemporaryDirectory(prefix='Game.com clip ') as temp:
        verify(Host(args.lib), Path(temp).resolve())
