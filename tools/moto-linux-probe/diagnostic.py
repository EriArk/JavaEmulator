#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Create two independent, runnable ARM programs and original-format packages."""
from io import BytesIO
from pathlib import Path
from struct import pack, pack_into
from tarfile import TarInfo
from zipfile import ZipFile
import argparse
import gzip
import tarfile

BASE = 0x10000
START, SLOTS, POOL, DATA = 0x100, 0x500, 0x600, 0x800


def program(ezx):
    image = bytearray(4096)
    ops, literals, imports = [], [], []
    emit = ops.append
    data = BASE + DATA

    def load(reg, offset, cond=14):
        delta = offset - (START + len(ops)*4 + 8)
        assert 0 <= delta < 4096
        emit(cond << 28 | 0x059f0000 | reg << 12 | delta)

    def literal(reg, value, cond=14):
        load(reg, POOL + len(literals)*4, cond)
        literals.append(value)

    def call(name, *args):
        if name not in imports:
            imports.append(name)
        for reg, value in enumerate(args):
            if isinstance(value, str):
                emit(0xe1a00000 | reg << 12 | int(value[1:]))
            else:
                literal(reg, value)
        load(12, SLOTS + imports.index(name)*4)
        emit(0xe12fff3c)  # blx ip

    for at, text in ((0, b'marker'), (8, b'rb'), (12, b'wb'), (16, b'OK'),
                     (32, b'/mmc/mmca1/games/data/demo/tone.wav' if ezx else b'/mmc/mmca1/.Games/demo/TONE.wav')):
        image[DATA+at:DATA+at+len(text)] = text
    emit(0xe3a00000)
    emit(0xe3a0700d)
    emit(0xef90000d if ezx else 0xef000000)  # time(NULL), OABI or EABI
    emit(0xe3500000)
    emit(0x0a000000)
    emit(0xea000000)
    emit(0xe7f000f0)  # trap if no time was returned
    if not ezx:
        literal(1, 0xabcd1234)
        emit(0xe6ff2071)  # uxth r2, r1
        literal(3, 0x1234)
        emit(0xe1520003)
        emit(0x17f000f0)  # trap if UXTH returned the wrong low half
        literal(5, 4)
        emit(0xee065a90)  # vmov s13,r5
        emit(0xeeb87be6)  # vcvt.f64.s32 d7,s13
        emit(0xee875b07)  # vdiv.f64 d5,d7,d7
        emit(0xec510b15)  # vmov r0,r1,d5
        emit(0xec410b14)  # vmov d4,r0,r1
        emit(0xeef78bc4)  # vcvt.f32.f64 s17,d4
        emit(0xeeb88ae6)  # vcvt.f32.s32 s16,s13
        emit(0xed2d8b05)  # fstmdbx sp!,{d8,d9}
        emit(0xe3a00000)
        emit(0xee080a10)  # vmov s16,r0
        emit(0xecbd8b05)  # fldmiax sp!,{d8,d9}
        emit(0xeef87ae6)  # vcvt.f32.s32 s15,s13
        emit(0xee078aa8)  # vmla.f32 s16,s15,s17 -> 4 + 4 * (4/4)
    # An interpreted SDL filter drops key 'x' while preserving all other keys.
    call('SDL_SetEventFilter', BASE+0x480)
    pack_into('<5I', image, 0x480, 0xe5900008, 0xe3500078, 0x03a00000, 0x13a00001, 0xe12fff1e)
    call('SDL_SetVideoMode', 240 if ezx else 320, 320 if ezx else 240, 16, 0)
    emit(0xe1a04000)  # r4 = surface
    call('fopen', data, data+8)
    emit(0xe1a07000)
    call('fread', data+20, 1, 2, 'r7')
    call('fclose', 'r7')
    load(6, DATA+20)
    literal(7, 0x4b4f)
    emit(0xe1560007)
    literal(5, 0x001f)       # blue on first open
    literal(5, 0x07e0, 0)    # green after reading the two marker bytes
    call('fopen', data, data+12)
    emit(0xe1a07000)
    call('fwrite', data+16, 1, 2, 'r7')
    call('fclose', 'r7')
    call('Mix_OpenAudio', 48000, 0x8010, 2, 512)
    call('Mix_LoadMUS', data+32)
    call('Mix_PlayMusic', 'r0', 0xffffffff)
    call('SDL_GetKeyState', 0)
    emit(0xe1a08000)  # r8 = key state array
    loop = len(ops)
    if not ezx:
        emit(0xeefd7ac8)  # vcvt.s32.f32 s15,s16
        emit(0xee172a90)  # vmov r2,s15
        emit(0xe3520008)
        emit(0x17f000f0)  # also check VFP state after a cold restore
    emit(0xe1a06005)
    emit(0xe5d80000 | 275)   # right held
    emit(0xe3500000)
    literal(6, 0xf800, 1)
    emit(0xe5d81000 | ord('f'))
    emit(0xe3510000)
    literal(6, 0xffe0, 1)
    emit(0xe1100001)          # right and action together
    literal(6, 0xf81f, 1)
    call('SDL_GetMouseState', data+88, data+92)
    emit(0xe3500001)
    load(0, DATA+92)
    emit(0x035000f0)          # pressed in last 80 rows of the portrait panel
    # The E6 pen uses full 320-row coordinates, including row 240.
    literal(6, 0xffff, 0)
    call('SDL_PollEvent', data+96)
    emit(0xe3500001)
    load(0, DATA+96)
    emit(0xe20000ff)
    emit(0x03500002)          # SDL_KEYDOWN
    load(0, DATA+104)
    emit(0x03500000 | ord('q'))
    literal(6, 0x07ff, 0)
    call('SDL_FillRect', 'r4', 0, 'r6')
    call('SDL_Flip', 'r4')
    call('SDL_Delay', 20)
    emit(0xea000000 | ((loop-len(ops)-2) & 0xffffff))
    assert START+len(ops)*4 <= 0x480 and POOL+len(literals)*4 <= DATA and len(imports) < 31
    pack_into('<%dI' % len(ops), image, START, *ops)
    pack_into('<%dI' % len(literals), image, POOL, *literals)

    names = bytearray([0])
    for i, name in enumerate(imports, 1):
        pack_into('<IIIBBH', image, 0xa00+i*16, len(names), 0, 0, 0x12, 0, 0)
        names += name.encode('ascii') + b'\0'
        pack_into('<II', image, 0xc00+(i-1)*8, BASE+SLOTS+(i-1)*4, i << 8 | 22)
    assert len(names) <= 0x300
    image[0xd00:0xd00+len(names)] = names
    tags = [(5,BASE+0xd00), (6,BASE+0xa00), (10,len(names)), (11,16),
            (17,BASE+0xc00), (18,8*len(imports)), (19,8), (0,0)]
    for i, pair in enumerate(tags):
        pack_into('<II', image, 0x900+i*8, *pair)
    pack_into('<16sHHIIIIIHHHHHH', image, 0, b'\x7fELF\1\1\1', 2, 40, 1, BASE+START, 52,
              0, 0x602 if ezx else 0x4000002, 52, 32, 2, 0, 0, 0)
    pack_into('<8I', image, 52, 1, 0, BASE, BASE, len(image), len(image), 7, 4096)
    pack_into('<8I', image, 84, 2, 0x900, BASE+0x900, BASE+0x900, 64, 64, 6, 4)
    return image


def tone():
    samples = pack('<4h', 2000,-2000,-2000,2000)*64
    return (b'RIFF'+pack('<I',len(samples)+36)+b'WAVEfmt '+
            pack('<IHHIIHH',16,1,2,48000,192000,4,16)+b'data'+pack('<I',len(samples))+samples)


def archive(items, tar=False):
    f = BytesIO()
    if tar:
        with tarfile.open(fileobj=f, mode='w') as package:
            for path, data in items:
                entry = TarInfo(path)
                entry.size = len(data)
                package.addfile(entry, BytesIO(data))
        return gzip.compress(f.getvalue(), mtime=0)
    with ZipFile(f, 'w') as package:
        for name, data in items:
            package.writestr(name,data)
    return f.getvalue()


def create(out):
    out.mkdir()
    ezx = archive([('App/app.desktop',b'[Desktop Entry]\nName=EZX test\nExec=run\n'),
                   ('App/run',b'#!/bin/sh\nexit 77\n'), ('App/demo.ezx',program(True))], True)
    card = archive([('games/data/demo/tone.wav',tone())])
    mgx = archive([('Demo/demo.cfg', b'Name=MAGX test\nExec=demo.sh\n'),
                   ('Demo/mySDL.cfg', b'Center=F\nRight=RIGHT\n'),
                   ('Demo/demo.sh',b'#!/bin/sh\nexit 77\n'),
                   ('Demo/demo',program(False)), ('Demo/tone.wav',tone())])
    pep = archive([('description.ini', b'[InstallApp]\nName=MAGX test\nExec=demo\n'),
                   ('app/demo',program(False)), ('app/tone.wav',tone())], True)
    (out/'test.mpkg').write_bytes(ezx)
    (out/'test.mgx').write_bytes(mgx)
    (out/'test.pep').write_bytes(pep)
    (out/'motoezx.zip').write_bytes(archive([('bundle/test.mpkg',ezx), ('bundle/data.zip',card)]))
    (out/'motomagx.zip').write_bytes(archive([('bundle/test.mgx',mgx)]))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output',type=Path)
    create(parser.parse_args().output)
