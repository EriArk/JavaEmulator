#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build a tiny independent ARM/SDL guest. No cross compiler or retail archive required."""
from pathlib import Path
from struct import pack, pack_into
from zipfile import ZipFile
import argparse

BASE = 0x10000
ENTRY = 0x100
SLOTS = 0x400
DATA = 0x800


def elf(model, bad_name=False, formatted=False, worker=False, copy_symbol=None):
    image = bytearray(4096)
    names, ops, literals = [], [], []
    data = BASE + DATA

    def emit(word):
        ops.append(word)

    def load(reg, offset):
        delta = offset - (ENTRY + 4 * len(ops) + 8)
        assert 0 <= delta < 4096
        emit(0xe59f0000 | reg << 12 | delta)  # LDR from literal pool

    def call(name, *args):
        for i, arg in enumerate(args):
            if isinstance(arg, str):
                emit(0xe1a00000 | i << 12 | int(arg[1:]))  # MOV
            else:
                load(i, 0x500 + len(literals) * 4)
                literals.append(arg)
        if name not in names:
            names.append(name)
        load(12, SLOTS + names.index(name) * 4)
        emit(0xe12fff3c)  # BLX ip

    # On a second start the marker changes the idle blue screen to green.
    for at, text in [(0, b'tone.wav'), (16, b'marker'), (32, b'rb'), (36, b'wb'), (40, b'ok')]:
        image[DATA+at:DATA+at+len(text)] = text
    call('SDL_SetVideoMode', 40, 30, 16, 0)
    emit(0xe1a04000)  # r4 is the screen
    if worker:
        # Wait before a second interpreted ARM task posts the event.
        call('SDL_CreateThread', BASE+0x300, data+160)
        emit(0xe1a08000)  # r8 = handle
        call('SDL_WaitEvent', data+192)
        call('SDL_WaitThread', 'r8', data+224)
        # Preserve the last word in a 20-byte ARM SDL_Event and the
        # caller's first word after it. Sqrxz 3 saves a register there.
        pack_into('<I', image, DATA+160+16, 73)
        pack_into('<I', image, DATA+192+20, 91)
        for offset, expected in [(16, 73), (20, 91)]:
            load(0, DATA+192+offset)
            emit(0xe3500000 | expected)
            emit(0x1afffffe)
        load(0, DATA+192)
        emit(0xe3500018)  # SDL_USEREVENT
        emit(0x1afffffe)  # trap on incorrect event
        load(0, DATA+224)
        emit(0xe350002a)
        emit(0x1afffffe)
        pack_into('<I', image, DATA+160, 24)
        names.append('SDL_PushEvent')
        # Preserve LR, call SDL_PushEvent(r0) and return 42.
        pack_into('<6I', image, 0x300, 0xe92d4010, 0xe59fc000 | (SLOTS+4*(len(names)-1)-0x30c),
                  0xe12fff3c, 0xe3a0002a, 0xe8bd8010, 0)
    call('fopen', data + 16, data + 32)
    emit(0xe3500000)
    emit(0x03a0501f)  # idle RGB565 blue
    load(6, 0x600)
    emit(0x11a05006)  # if the marker exists, green
    call('fclose')
    call('fopen', data + 16, data + 36)
    emit(0xe1a07000)
    if formatted:
        for at, text in [(96, b'%s=%d%%\n'), (112, b'partial=%f'), (128, b'%04i:%3d')]:
            image[DATA+at:DATA+at+len(text)] = text
        call('fprintf', 'r7', data + 96, data + 40, 37)
        emit(0xe3500007)  # cmp r0, #7 for "ok=37%\n"
        emit(0x13a07000)  # suppress the trailing marker if the count is wrong
        call('fprintf', 'r7', data + 112, 0, 0)
        emit(0xe3700001)  # cmn r0, #1 for an unsupported conversion
        emit(0x13a07000)
        call('fprintf', 'r7', data + 128, (-7) & 0xffffffff, 4)
        emit(0xe3500008)  # count the sign inside the width, as in "-007:  4"
        emit(0x13a07000)
    call('fwrite', data + 40, 1, 2, 'r7')
    call('fclose', 'r7')
    call('Mix_OpenAudio', 48000, 0x8010, 2, 512)
    call('Mix_LoadMUS', data)
    call('Mix_PlayMusic', 'r0', 0xffffffff)
    loop = len(ops)
    call('SDL_JoystickGetButton', 0, 2 if model == 58 else 13)
    emit(0xe1a06005)
    emit(0xe3500000)
    load(7, 0x604)
    emit(0x11a06007)  # B is red
    call('SDL_JoystickGetAxis', 0, 0)
    emit(0xe3500000)
    load(7, 0x608)
    emit(0xc1a06007)  # positive horizontal is yellow
    call('SDL_PollEvent', data + 64)
    emit(0xe3500001)
    load(7, DATA + 64)
    emit(0xe20770ff)
    emit(0x03570005)  # SDL_MOUSEBUTTONDOWN
    load(7, 0x60c)
    emit(0x01a06007)  # pen is white
    # Button, touch and axis events must not overwrite the next word.
    pack_into('<I', image, DATA+64+20, 91)
    load(7, DATA+64+20)
    emit(0xe357005b)
    emit(0x1afffffe)
    call('SDL_FillRect', 'r4', 0, 'r6')
    call('SDL_Flip', 'r4')
    emit(0xea000000 | ((loop - len(ops) - 2) & 0xffffff))
    assert len(ops) * 4 + ENTRY <= SLOTS and len(literals) <= 64
    pack_into('<%dI' % len(ops), image, ENTRY, *ops)
    pack_into('<%dI' % len(literals), image, 0x500, *literals)
    pack_into('<4I', image, 0x600, 0x07e0, 0xf800, 0xffe0, 0xffff)

    # Real ELF32 PT_DYNAMIC, SysV symbols and R_ARM_JUMP_SLOT relocations.
    strings = bytearray([0])
    for i, name in enumerate(names, 1):
        pack_into('<IIIBBH', image, 0xa00 + i * 16, len(strings), 0, 0, 0x12, 0, 0)
        strings += name.encode('ascii') + b'\0'
        pack_into('<II', image, 0xc00 + (i - 1) * 8, BASE + SLOTS + (i - 1) * 4, i << 8 | 22)
    if bad_name:
        strings[1] = 255
    if copy_symbol:
        i=len(names)+1
        pack_into('<IIIBBH', image, 0xa00+i*16, len(strings), data+240, 4, 0x11, 0, 1)
        pack_into('<II', image, 0xc00+(i-1)*8, data+240, i << 8 | 20)
        strings += copy_symbol.encode('ascii') + b'\0'
        names.append(copy_symbol)
    image[0xd00:0xd00+len(strings)] = strings
    tags = [(5, BASE+0xd00), (6, BASE+0xa00), (10, len(strings)), (11, 16),
            (17, BASE+0xc00), (18, 8 * len(names)), (19, 8), (0, 0)]
    for i, pair in enumerate(tags):
        pack_into('<II', image, 0x900 + i * 8, *pair)
    pack_into('<16sHHIIIIIHHHHHH', image, 0, b'\x7fELF\1\1\1', 2, 40, 1, BASE+ENTRY, 52,
              0, 0x5000000, 52, 32, 2, 0, 0, 0)
    pack_into('<8I', image, 52, 1, 0, BASE, BASE, len(image), len(image), 7, 4096)
    pack_into('<8I', image, 84, 2, 0x900, BASE+0x900, BASE+0x900, 64, 64, 6, 4)
    return bytes(image)


def audio_writer():
    """ARM OABI guest: the waiting task must run between two successful OSS writes."""
    image = bytearray(elf(56))
    pack_into('<H', image, 44, 1)  # Drop PT_DYNAMIC. This guest needs only syscalls.
    image[DATA:DATA+9] = b'/dev/dsp\0'
    words = [
        0xe59f4070,                # ldr r4, =data
        0xe1a00004, 0xe3a01001,    # open(path, O_WRONLY)
        0xef900005, 0xe1a05000,    # r5 = sound fd
        0xe3a00c01, 0xe3a01802,    # CLONE_VM, stack=0x20000
        0xef900078, 0xe3500000,    # clone, cmp child return value
        0x0a000005,                # child at word 16
        0xef90009e,                # sched_yield
        0xe5940010, 0xe3500001,    # read shared count, exactly one expected
        0x03a00000, 0x13a00001,
        0xef900001,                # exit(0) on success
        0xe3a06001, 0xe5846010,    # child writes shared count = 1
        0xe1a00005, 0xe2841010,
        0xe3a02004, 0xef900004,    # write(fd, &count, 4)
        0xe3a06002, 0xe5846010,    # second write must not run before the parent
        0xe1a00005, 0xef900004,
        0xe3a00000, 0xef900001,
    ]
    pack_into('<%dI' % len(words), image, ENTRY, *words)
    pack_into('<I', image, ENTRY + 0x78, BASE + DATA)
    # Keep the counter out of the old string storage.
    pack_into('<I', image, DATA + 16, 0)
    return bytes(image)


def files(model, **kwargs):
    pcm = pack('<4h', 4000, -4000, -4000, 4000) * 64
    wav = (b'RIFF' + pack('<I', len(pcm)+36) + b'WAVEfmt ' +
           pack('<IHHIIHH', 16, 1, 2, 48000, 192000, 4, 16) + b'data' +
           pack('<I', len(pcm)) + pcm)
    return [('demo.gpe', elf(model, **kwargs)), ('tone.wav', wav)]


def game(model, entries):
    data = bytearray(pack('<III', 0x31485047, model, len(entries)))
    for name, payload in entries:
        name = name.encode()
        data += pack('<II', len(name), len(payload)) + name + payload
    return data


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    out = parser.parse_args().output
    out.mkdir()
    for i, machine in enumerate(('gp2x', 'wiz', 'caanoo'), 56):
        entries = files(i)
        with ZipFile(out / (machine + '.zip'), 'x') as archive:
            for name, payload in entries:
                archive.writestr('Demo/' + name, payload)
        (out / (machine + '.gph')).write_bytes(game(i, entries))
