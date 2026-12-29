#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare uninterrupted Game.com output with same-process and cold restores."""
import argparse
from hashlib import sha256
from pathlib import Path
import struct
import subprocess
import sys
from tempfile import TemporaryDirectory
import zlib

from test_gamecom import Host, command, files, jump, mov, rom

HEADER = 28
TAG = HEADER + 105
SIZE = 66212
MIXER = SIZE - 32000 - 8192
TONES = {'wave0': 1, 'wave1': 2, 'noise': 4, 'mixed': 7}
# Bank, offset within bank, 32-byte blocks, source slot (zero for system ROM).
CLIPS = {'clip': (14, 0x200, 16, 0), 'system-wrap': (31, 0x1f00, 16, 0),
         'cart-wrap': (255, 0x1f00, 16, 2), 'full-ring': (32, 0, 2048, 1)}
CASES = ('ramp', 'latch', *TONES, *CLIPS)


def guest(folder, case):
    """The guest itself programs the SM8521. No audio callbacks are injected."""
    directory, first, second = files(folder)
    if case == 'ramp':
        return command(folder, directory, first, second)
    if case == 'latch':
        # Keep one SGDA write live while SGC repeatedly gates its output.
        code = mov(0x4e, 231)
        loop = 0x1020 + len(code)
        code += mov(0x40, 0x88) + mov(0, 0) * 140 + mov(0x40, 0x80) + mov(0, 0) * 123 + jump(loop)
    elif case in TONES:
        code = b''.join(mov(0x60 + i, (i * 39 + 0x17) & 255) for i in range(32))
        code += mov(0x42, 26) + mov(0x44, 23) + mov(0x4a, 21)
        code += mov(0x47, 97) + mov(0x49, 127) + mov(0x4d, 53)
        code += mov(0x40, 0x80 | TONES[case])
        code += jump(0x1020 + len(code))
    else:
        bank, offset, blocks, slot = CLIPS[case]
        external = bytearray(262144)
        data = external if slot == 0 else bytearray(262144)
        for i in range(blocks * 32):
            data[((bank << 13) + offset + i) % len(data)] = (i * 17 + i // 3) & 255
        if slot:
            (first if slot == 1 else second).write_bytes(data)
        # Set the stream arguments in register bank 0x38 and enter the
        # pinned core's clip hook. Then switch slots and overwrite the args.
        code = mov(0x1b, 0x38) + mov(2, 0x60 + (offset >> 8)) + mov(3, offset & 255)
        code += mov(4, bank) + mov(6, blocks >> 8) + mov(7, blocks & 255)
        code += mov(0x17, 0x80 if slot == 2 else 0x40) + mov(0x25, 2) + jump(0x2354)
        tail = mov(0x17, 0x40 if slot == 2 else 0x80) + mov(2, 0) + mov(4, 0)
        tail += jump(0x2354 + len(tail))
        external[0x4354:0x4354 + len(tail)] = tail
        (directory / 'external.bin').write_bytes(external)
    (directory / 'internal.bin').write_bytes(rom(4096, 0x20, code))
    return command(folder, directory, first, second)


def step(host, keys):
    host._step(keys, host.frame, host.pcm)
    return bytes(host.frame), bytes(host.pcm), host.save()


def continuation(host):
    return [step(host, keys) for keys in (256, 256, 256, 0, 0, 16, 0, 0)]


def digest(frames):
    return sha256(b''.join(block for frame in frames for block in frame)).digest()


def update_crc(data):
    struct.pack_into('<I', data, 24, zlib.crc32(data[HEADER:]))
    return bytes(data)


def cpu_state(state):
    """Compare a current slot with an older CSP2 slot from the vsync adapter."""
    assert len(state) == SIZE and zlib.crc32(state[HEADER:]) == struct.unpack_from('<I', state, 24)[0]
    if state[TAG:TAG+4] == bytes(4):
        return state
    assert state[TAG:TAG+4] == b'GCA1' and not state[HEADER + 27]
    cpu = bytearray(state)
    cpu[TAG:TAG+4] = bytes(4)
    cpu[MIXER:MIXER+80] = bytes(80)
    return update_crc(cpu)


def invalid(host, state, case):
    # Exercise the board's validation even with a valid outer checksum.
    changes = [(TAG + 3, b'2'), (HEADER + 27, b'\1'),
               (MIXER, struct.pack('<d', float('nan'))), (MIXER, struct.pack('<d', 112.0)),
               (MIXER + 8, struct.pack('<f', float('inf'))), (MIXER + 24, struct.pack('<f', 1e30)),
               (MIXER + 56, b'\xff\xff'), (MIXER + 62, b'\0\0'),
               (MIXER + 64, b' '), (MIXER + 66, b'\x08'), (MIXER + 69, b'\x10'),
               (MIXER + 77, b'\3'), (MIXER + 78, b'\1')]
    if case == 'clip':
        changes.extend([(MIXER + 70, b'\0\x20'), (MIXER + 72, b'\x01\x08'),
                        (MIXER + 74, b'\xff\x7f'), (MIXER + 77, b'\1')])
    for offset, value in changes:
        bad = bytearray(state)
        bad[offset:offset + len(value)] = value
        assert not host.load(update_crc(bad)), (case, offset)
        assert host.save() == state, (case, offset)


def exercise(host, folder, case):
    folder.mkdir()
    path = guest(folder, case)
    assert host.start(path, folder)
    for _ in range(3):
        step(host, 0)
    saved = host.save()
    assert len(saved) == SIZE and saved[TAG:TAG+4] == b'GCA1'
    if case in CLIPS:
        bank, offset, blocks, slot = CLIPS[case]
        assert struct.unpack_from('<HH', saved, MIXER + 70) == (offset, blocks)
        assert saved[MIXER + 76:MIXER + 78] == bytes([bank, slot])
        if slot:
            assert saved[HEADER + 25] != slot
    (folder / 'slot.pocketstate').write_bytes(saved)
    expected = continuation(host)
    assert len(set(memoryview(expected[0][1]).cast('h'))) > 10, case
    if case in CLIPS and case != 'full-ring':
        assert not any(expected[-1][1]) and not any(expected[-1][2][MIXER + 70:MIXER + 78])
    assert host.load(saved) and host.save() == saved
    invalid(host, saved, case)
    replay = continuation(host)
    for i, (direct, restored) in enumerate(zip(expected, replay), 1):
        for signal, original, loaded in zip(('LCD', 'PCM', 'snapshot'), direct, restored):
            assert original == loaded, (case, i, signal, sum(a != b for a, b in zip(original, loaded)))
    host.close()
    (folder / 'expected').write_bytes(digest(expected))
    # The complete snapshot also contains the host time at cold boot.
    pcm = sha256(b''.join(sound for _, sound, _ in expected)).hexdigest()
    print('PASS', case, '8 full frames, PCM and states, PCM SHA-256', pcm[:16], flush=True)


def cold(host, root):
    for case in CASES:
        folder = root / case
        assert host.start(folder / 'gamecom.portable', folder)
        saved = (folder / 'slot.pocketstate').read_bytes()
        assert host.load(saved) and host.save() == saved
        assert digest(continuation(host)) == (folder / 'expected').read_bytes(), case
        host.close()
    print('PASS fresh process restored all', len(CASES), 'guests')


def previous(old, new, folder):
    folder.mkdir()
    path = guest(folder, 'ramp')
    assert old.start(path, folder)
    old.run()
    legacy = old.save()
    direct = continuation(old)
    old.close()
    battery = (folder / 'gamecom.sram').read_bytes()
    assert old.start(path, folder) and old.load(legacy)
    restored = continuation(old)
    old.close()
    differences = [sum(a != b for a, b in zip(x[1], y[1])) for x, y in zip(direct, restored)]
    assert any(differences)
    assert all(x[0] == y[0] and x[2] == y[2] for x, y in zip(direct, restored))
    print('Previous PCM differences in bytes', differences, flush=True)
    assert new.start(path, folder) and new.load(legacy) and new.save() == legacy
    upgraded = continuation(new)
    for (screen, pcm, state), (lcd, sound, data) in zip(restored, upgraded):
        assert screen == lcd and pcm == sound
        # Only the tag, formerly unused page bytes and outer CRC can differ.
        assert data[TAG:TAG+4] == b'GCA1'
        assert cpu_state(data) == state
    current = new.save()
    following = continuation(new)
    assert new.load(current) and continuation(new) == following
    new.close()
    # A pre-extension binary can still load and run an upgraded slot.
    assert old.start(path, folder) and old.load(current)
    for (lcd, _, _), (screen, _, _) in zip(following, continuation(old)):
        assert screen == lcd
    downgraded = old.save()
    assert downgraded[TAG:TAG+4] == bytes(4)
    assert old.load(downgraded)
    legacy_frame = step(old, 0)
    old.close()
    # The old serializer clears the tag but leaves the inactive page intact.
    # A second upgrade must ignore that stale copy of the mixer.
    assert new.start(path, folder) and new.load(downgraded)
    assert new.save() == downgraded and step(new, 0)[:2] == legacy_frame[:2]
    new.close()
    assert (folder / 'gamecom.sram').read_bytes() == battery and len(battery) == 8192
    print('PASS previous save, upgrade, downgrade and SRAM')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--previous', type=Path, help='Pre-extension Game.com host library')
    parser.add_argument('--cold', type=Path, help=argparse.SUPPRESS)
    args = parser.parse_args()
    if not __debug__:
        parser.error('Enable assertions')
    core = Host(args.lib)
    if args.cold:
        cold(core, args.cold)
    else:
        with TemporaryDirectory(prefix='Game.com restore ') as temp:
            root = Path(temp).resolve()
            if args.previous:
                previous(Host(args.previous), core, root / 'previous')
            for name in CASES:
                exercise(core, root / name, name)
            subprocess.run([sys.executable, '-B', __file__, '--lib', str(args.lib.resolve()),
                            '--cold', str(root)], check=True)
