#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check Epoch speaker output on restore and before replacing a slot."""
import argparse
from ctypes import CDLL, c_bool, c_size_t, c_void_p
from pathlib import Path
from tempfile import TemporaryDirectory
from zlib import crc32

from fixtures import epoch
from test import Core, write_command

HEADER = 28
TIMER_OUT = HEADER + 126  # v1 Console starts with EpochCpu, offsetof(EpochCpu, m_to)


def frame(core, keys):
    core.step(keys, core.frame, core.pcm)
    return core.frame.raw, core.pcm.raw, core.save()


def check(lib, folder, previous):
    cmd, boot, cart = folder / 'epoch.portable', folder / 'boot', folder / 'cart'
    system, guest = epoch()
    boot.write_bytes(system)
    cart.write_bytes(guest)
    write_command(cmd, 'gamepock', boot, cart)

    reference = Core(previous or lib)
    assert reference.open(cmd)
    first = frame(reference, 0)[2]
    held = frame(reference, 0x180)  # Right + button 2
    released = frame(reference, 0)
    reference.close()
    assert len(first) == 3024 and int.from_bytes(first[4:8], 'little') == 1
    assert {first[TIMER_OUT], held[2][TIMER_OUT]} == {0, 1}
    assert held[0] != released[0]
    for _, pcm, _ in (held, released):
        samples = memoryview(pcm).cast('h')
        assert samples[::2] == samples[1::2] and set(samples) == {0, 16384}

    core = Core(lib)
    can_replace = CDLL(str(lib)).pocket_can_replace_state
    can_replace.argtypes, can_replace.restype = (c_void_p, c_size_t), c_bool
    assert core.open(cmd)
    assert core.load(first) and core.save() == first
    assert can_replace(held[2], len(held[2])) and core.save() == first
    for value in range(2, 256):
        bad = bytearray(first)
        bad[TIMER_OUT] = value
        bad[24:28] = crc32(bad[HEADER:]).to_bytes(4, 'little')
        slot = bytes(bad)
        writable = can_replace(slot, len(slot))
        loaded = core.load(slot)
        if writable or loaded:
            pcm = frame(core, 0x180)[1]
            levels = sorted(set(memoryview(pcm).cast('h')))
            raise AssertionError(f'TO={value} replace={writable} load={loaded} PCM levels={levels}')
        assert core.save() == first, value
    assert frame(core, 0x180) == held
    assert frame(core, 0) == released
    assert can_replace(first, len(first)) and core.save() == released[2]
    assert core.load(held[2]) and core.save() == held[2]
    assert frame(core, 0) == released
    core.close()
    print('Epoch rejected 254 timer outputs on load and replacement. Both valid levels replayed.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--lib', type=Path, required=True)
    parser.add_argument('--previous', type=Path, help='record valid v1 slots using this library')
    args = parser.parse_args()
    with TemporaryDirectory() as tmp:
        check(args.lib.resolve(), Path(tmp), args.previous.resolve() if args.previous else None)
