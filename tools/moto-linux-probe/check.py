#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the standalone Motorola runtime with generated guest programs."""
import argparse
import ctypes as c
from pathlib import Path
from struct import pack
from tempfile import TemporaryDirectory

from diagnostic import program, tone
from replay import runtime


def package(model, entries):
    out = bytearray(pack('<III', 0x31544f4d, model, len(entries)))
    for path, data in entries:
        name = path.encode()
        out += pack('<II', len(name), len(data)) + name + data
    return out


def check(lib, work, model):
    ezx = model == 87
    folder = work / str(model)
    folder.mkdir()
    game = work / f'{model}.mot'
    slot = folder / 'slot.motostate'
    files = folder / 'moto.files'
    exe = 'App/demo.ezx' if ezx else 'Demo/demo'
    song = 'games/data/demo/tone.wav' if ezx else 'Demo/tone.wav'
    items = [(exe, program(ezx)), (song, tone())]
    data = package(model, items)
    screen = (c.c_uint32 * 76800)()
    pcm = (c.c_int16 * 1600)()

    def launch():
        return lib.moto_open(bytes(game), bytes(folder))

    def tick():
        before = lib.moto_presented()
        fresh = lib.moto_frame(0, screen, pcm)
        assert not lib.moto_done(), lib.moto_error()
        assert lib.moto_presented() == before + int(fresh)
        assert tuple(pcm[:4]) == (2000, -2000, -2000, 2000)
        return fresh

    def expect(rgb):
        for _ in range(4):
            if tick():
                assert screen[0] == screen[-1] == 0xff000000 | rgb, hex(screen[0])
                return
        raise AssertionError('No frame')

    for invalid in (package(175-model, items), package(56, items), data[:-1], data+b'x',
                    package(model, items + [(exe, b'')]), package(model, items + [('../x', b'')]),
                    package(model, items + [('/tmp/data', b'')]), package(model, items + [('a\\b', b'')])):
        game.write_bytes(invalid)
        assert not launch()
    game.write_bytes(data)
    assert launch(), lib.moto_error()
    try:
        assert not lib.moto_checkpoint(False) and not lib.moto_screen(screen)
        expect(0x0000ff)
        # Key x is dropped by the ARM filter. Both transitions of q occur
        # between ticks. Only SDL_KEYDOWN should turn the display cyan.
        for key in (ord('x'), ord('q')):
            lib.moto_key(key, True)
            lib.moto_key(key, False)
        expect(0x00ffff)
        expect(0x0000ff)
        lib.moto_touch(215, 240)
        expect(0xffffff if ezx else 0x0000ff)
        lib.moto_touch(-1, -1)
        lib.moto_key(275, True)
        expect(0xff0000)
        lib.moto_key(ord('f'), True)
        expect(0xff00ff)
        lib.moto_key(275, False)
        expect(0xffff00)
        lib.moto_cancel()
        expect(0x0000ff)
        assert lib.moto_checkpoint(True) and files.is_file()
        saved = slot.read_bytes()
        lib.moto_key(275, True)
        expect(0xff0000)
        before = lib.moto_presented()
        for damaged in (saved[:-1], saved[:-1] + bytes([saved[-1] ^ 1])):
            slot.write_bytes(damaged)
            assert not lib.moto_checkpoint(False)
            assert lib.moto_presented() == before and lib.moto_screen(screen)
            assert screen[0] == 0xffff0000
        slot.write_bytes(saved)
        assert lib.moto_checkpoint(False) and lib.moto_screen(screen)
        assert screen[0] == 0xff0000ff
        expect(0x0000ff)
        assert 0 < sum(tick() for _ in range(20)) < 20
        assert lib.moto_flush()
    finally:
        lib.moto_close()
    assert game.read_bytes() == data
    assert set(folder.iterdir()) == {slot, files}
    game.write_bytes(package(model, items + [('games/data/demo/more', b'1')]))
    assert launch()
    try:
        expect(0x00ff00)
        assert not lib.moto_checkpoint(False)
    finally:
        lib.moto_close()
    other = bytearray(items[0][1])
    other[-1] = 7
    game.write_bytes(package(model, [(exe, other), items[1]]))
    assert not launch()
    game.write_bytes(data)
    copy = folder / 'copy'
    files.rename(copy)
    files.symlink_to(copy.name)
    assert not launch()
    files.unlink()
    files.write_bytes(copy.read_bytes()[:-1])
    assert not launch()
    print(model, 'ABI, events, video, PCM, saves, slot recovery and refusal checks passed')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('library', type=Path)
    parser.add_argument('model', type=int, choices=(87, 88))
    args = parser.parse_args()
    if not __debug__:
        parser.error('Run without Python optimization so the checks are active')
    with TemporaryDirectory() as tmp:
        check(runtime(args.library), Path(tmp), args.model)
