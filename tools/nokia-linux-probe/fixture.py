# SPDX-License-Identifier: GPL-3.0-only
"""Generate a small A32 SDL program, tone and Debian container in memory."""
import gzip
from io import BytesIO
from struct import pack, pack_into
import tarfile

BASE, ENTRY, SLOTS, POOL, DATA = 0x10000, 0x100, 0x500, 0x600, 0x900
LAUNCH = b'/usr/bin/target'
SCRIPT = b'#!/bin/sh\ncd /opt/target ; ./play\nexit 0\n'


def program(bpp=16, first=None, effects=False, pie=False):
    image = bytearray(4096)
    code, imports, literals = [], [], []
    emit = code.append
    data = BASE + DATA

    def load(reg, offset):
        distance = offset - ENTRY - 4 * len(code) - 8
        assert 0 <= distance < 4096
        emit(0xe59f0000 | reg << 12 | distance)

    def move(reg, value):
        if isinstance(value, str):
            emit(0xe1a00000 | reg << 12 | int(value[1:]))
        else:
            load(reg, POOL + 4 * len(literals))
            literals.append(value)

    def call(name, *args):
        for i, value in enumerate(args):
            move(i, value)
        if name not in imports:
            imports.append(name)
        load(12, SLOTS + 4 * imports.index(name))
        emit(0xe12fff3c)  # blx ip

    for offset, value in [(0, b'ping.wav'), (16, b'/home/user/.target/hit'),
                          (44, b'rb'), (48, b'wb'), (52, b'yes')]:
        image[DATA+offset:DATA+offset+len(value)] = value
    pack_into('<4H', image, DATA+64, 0, 0, 2, 2)
    pack_into('<I', image, DATA+116, 42)
    if first is not None:
        emit(first)
    call('SDL_SetVideoMode', 160, 96, bpp, 0)
    move(4, 'r0')
    call('Mix_OpenAudio', 48000, 0x8010, 2, 512)
    if effects:
        call('Mix_ReserveChannels', 2)
        call('SDL_RWFromFile', data, data+44)
        call('Mix_LoadWAV_RW', 'r0', 1)
        move(11, 'r0')
        call('Mix_VolumeChunk', 'r11', 64)
        emit(0xe3500080)  # previous gain was 128
        emit(0x1f000000)
        call('Mix_PlayChannelTimed', 0xffffffff, 'r11', 0xffffffff, 50)
        emit(0xe3500002)  # channels 0 and 1 are reserved
        emit(0x1f000000)
        call('Mix_Volume', 2, 64)
    else:
        call('Mix_LoadMUS', data)
        call('Mix_PlayMusic', 'r0', 0xffffffff)
    call('fopen', data+16, data+44)
    move(5, 31 if bpp == 16 else 255)
    move(6, 0x7e0 if bpp == 16 else 0xff00)
    emit(0xe3500000)  # a hit saved in a previous process
    emit(0x11a05006)  # movne r5,r6
    call('fclose')
    move(7, 'r5')
    move(8, 0xf800 if bpp == 16 else 0xff0000)
    move(9, 0xffff if bpp == 16 else 0xffffff)
    loop = len(code)
    call('SDL_FillRect', 'r4', 0, 'r7')
    call('SDL_FillRect', 'r4', data+64, 'r9')
    call('SDL_Flip', 'r4')
    call('SDL_WaitEvent', data+96)
    load(1, DATA+116)
    emit(0xe351002a)  # sentinel immediately after the 20-byte armel event
    emit(0x1f000000)  # trap on overwrite
    call('SDL_GetMouseState', data+72, data+76)
    move(10, data+64)
    load(1, DATA+72)
    emit(0xe1ca10b0)  # strh r1,[r10]
    load(1, DATA+76)
    emit(0xe1ca10b2)  # strh r1,[r10,#2]
    move(7, 'r5')
    emit(0xe3500000)
    emit(0x11a07006)  # pointer down
    call('SDL_GetKeyState', 0)
    emit(0xe5d01000 | 275)  # right arrow
    emit(0xe5d02020)        # space
    emit(0xe1110002)        # tst r1,r2
    emit(0x0a000000 | ((loop-len(code)-2) & 0xffffff))
    move(7, 'r8')
    call('fopen', data+16, data+48)
    move(10, 'r0')
    call('fwrite', data+52, 1, 3, 'r10')
    call('fclose', 'r10')
    emit(0xea000000 | ((loop-len(code)-2) & 0xffffff))

    assert ENTRY + len(code)*4 <= SLOTS and POOL + len(literals)*4 <= DATA
    pack_into('<%dI' % len(code), image, ENTRY, *code)
    base = 0 if pie else BASE
    rel = 0
    if pie:
        # The PIE has no fixed link address. Relocate data pointers in
        # the literal pool separately from its imported function slots.
        for i, value in enumerate(literals):
            if data <= value < data+128:
                literals[i] -= BASE
                pack_into('<II', image, 0xc80+rel, POOL+i*4, 23)  # R_ARM_RELATIVE
                rel += 8
    pack_into('<%dI' % len(literals), image, POOL, *literals)
    names = bytearray([0])
    for i, name in enumerate(imports, 1):
        pack_into('<IIIBBH', image, 0xb00+i*16, len(names), 0, 0, 0x12, 0, 0)
        names += name.encode()+b'\0'
        pack_into('<II', image, 0xd00+(i-1)*8, base+SLOTS+(i-1)*4, i << 8 | 22)
    assert len(imports) < 24 and rel <= 0x80
    image[0xe00:0xe00+len(names)] = names
    tags = [(5, base+0xe00), (6, base+0xb00), (10, len(names)), (11, 16),
            (23, base+0xd00), (2, 8*len(imports)), (20, 17)]
    if pie:
        tags.extend([(17, 0xc80), (18, rel), (19, 8)])
    tags.append((0, 0))
    for i, record in enumerate(tags):
        pack_into('<II', image, 0xa00+i*8, *record)
    pack_into('<16sHHIIIIIHHHHHH', image, 0, b'\x7fELF\1\1\1', 3 if pie else 2, 40, 1, base+ENTRY, 52,
              0, 0x5000000, 52, 32, 2, 0, 0, 0)
    pack_into('<8I', image, 52, 1, 0, base, base, len(image), len(image), 7, 4096)
    pack_into('<8I', image, 84, 2, 0xa00, base+0xa00, base+0xa00, len(tags)*8, len(tags)*8, 6, 4)
    return bytes(image)


def tone():
    pcm = pack('<4h', 3500, -3500, -1700, 1700)*61
    return (b'RIFF' + pack('<I', 36 + len(pcm)) + b'WAVEfmt ' +
            pack('<IHHIIHH', 16, 1, 2, 48000, 192000, 4, 16) + b'data' +
            pack('<I', len(pcm)) + pcm)


def archive(items):
    buf = BytesIO()
    with tarfile.open(mode='w', fileobj=buf, format=tarfile.USTAR_FORMAT) as out:
        for path, value in items:
            f = tarfile.TarInfo('./' + path)
            if value is None:
                f.type = tarfile.SYMTYPE
                f.linkname = '/opt/target/play'
            else:
                f.size = len(value)
            out.addfile(f, BytesIO(value or b''))
    return buf.getvalue()


def ar(name, data):
    header = f'{name:16}{0:<12}{0:<6}{0:<6}{"100644":8}{len(data):<10}' + chr(96) + '\n'
    return header.encode() + data + (b'\n' if len(data) & 1 else b'')


def deb(model=63, executable=None, script=SCRIPT, extra=(), arch=b'armel', zipped=True):
    control = b'Package: target\nVersion: 1.0\nArchitecture: ' + arch + b'\n'
    if model == 64:
        control += b'X-Maemo-Platform: Harmattan\n'
    desktop = 'usr/share/applications/' + ('hildon/' if model == 63 else '') + 'target.desktop'
    data = [(desktop, b'[Desktop Entry]\nName=Target\nExec=' + LAUNCH + b'\nType=Application\n'),
            ('usr/bin/target', script), ('opt/target/ping.wav', tone()),
            ('opt/target/play', executable if executable is not None else program())]
    result = b'!<arch>\n' + ar('debian-binary', b'2.0\n')
    for member, files in [('control.tar', [('control', control)]), ('data.tar', data + list(extra))]:
        raw = archive(files)
        if zipped:
            member += '.gz'
            raw = gzip.compress(raw, mtime=0)
        result += ar(member, raw)
    return result


if __name__ == '__main__':
    from pathlib import Path
    import sys
    for shelf in (63, 64):
        with (Path(sys.argv[1]) / f'{shelf}.deb').open('xb') as stream:
            stream.write(deb(shelf))
