# SPDX-License-Identifier: GPL-3.0-only
"""Read the generated volumes independently of the Java FAT writer."""
from contextlib import closing
from struct import unpack_from
import subprocess


class Volume:
    def __init__(self, path):
        self.disk = path.open('rb')
        self.disk.seek(0, 2)
        assert self.disk.tell() == 512 * 63 * 16 * 65
        self.mbr = self.read(0, 512)
        assert self.mbr[510:] == b'\x55\xaa' and self.mbr[446] == 128 and self.mbr[450] == 6
        start, sectors = unpack_from('<II', self.mbr, 454)
        assert (start, sectors) == (63, 65457)
        boot = self.read(start * 512, 512)
        assert boot[510:] == b'\x55\xaa' and boot[54:62] == b'FAT16   '
        bps, spc, reserved, copies, slots, size, media, fat_size, spt, heads, hidden = unpack_from(
            '<HBHBHHBHHHI', boot, 11)
        assert (bps, copies, size, media, spt, heads, hidden) == (512, 2, sectors, 248, 63, 16, start)
        self.cluster = spc * bps
        fat = (start + reserved) * bps
        self.table = self.read(fat, fat_size * bps)
        assert self.table[:4] == b'\xf8\xff\xff\xff'
        assert self.table == self.read(fat + len(self.table), len(self.table))
        root = fat + copies * len(self.table)
        self.data = root + slots * 32
        self.end = 2 + ((start + size) * bps - self.data) // self.cluster
        assert 4085 <= self.end - 2 < 65525
        self.files = {}
        self.offsets = {}
        self.used = set()
        self.directory('', self.read(root, slots * 32), 0, 0)
        for cluster in range(2, self.end):
            assert (cluster in self.used) == bool(self.link(cluster))

    def close(self):
        self.disk.close()

    def read(self, start, size):
        self.disk.seek(start)
        data = self.disk.read(size)
        assert len(data) == size
        return data

    def link(self, index):
        return unpack_from('<H', self.table, index * 2)[0]

    def directory(self, path, entries, current, parent):
        for p in range(0, len(entries), 32):
            entry = entries[p:p + 32]
            if not entry[0]:
                break
            name = entry[:8].decode('cp437').rstrip()
            ext = entry[8:11].decode('cp437').rstrip()
            if ext:
                name += '.' + ext
            first, size = unpack_from('<HI', entry, 26)
            if name in ('.', '..'):
                assert first == (current if name == '.' else parent)
                continue
            key = path + name
            assert key not in self.files
            cluster = first
            blocks = []
            while cluster and cluster < 0xfff8:
                assert 2 <= cluster < self.end and cluster not in self.used
                self.used.add(cluster)
                offset = self.data + (cluster - 2) * self.cluster
                self.offsets.setdefault(key, offset)
                blocks.append(self.read(offset, self.cluster))
                cluster = self.link(cluster)
            body = b''.join(blocks)
            if entry[11] & 16:
                assert not size and body and body[:2] == b'. ' and body[32:34] == b'..'
                self.directory(key + '/', body, first, current)
            else:
                assert len(blocks) == (size + self.cluster - 1) // self.cluster
                self.files[key] = body[:size]


def check_boot(volume, program):
    assert volume.mbr.startswith(program)
    lba, count = unpack_from('<HH', volume.mbr, 432)
    kernel = volume.files['KERNEL.SYS']
    assert volume.offsets['KERNEL.SYS'] == lba * 512
    assert len(kernel) == 80001 and count == 157
    # Independently check the BIOS CHS request and destination of every sector.
    for index in range(count):
        track, sector = divmod(lba + index, 63)
        cylinder, head = divmod(track, 16)
        chs = ((cylinder * 16 + head) * 63 + sector) * 512
        assert volume.read(chs, 512) == kernel[index * 512:(index + 1) * 512].ljust(512, b'\0')
        address = (0x60 + 32 * index) * 16
        assert address % 65536 <= 65536 - 512 and address + 512 <= 0x90000


def exercise(work):
    with closing(Volume(work / 'data/first/portable.img')) as first, \
            closing(Volume(work / 'data/second/portable.img')) as second:
        assert not any(first.mbr[:428]) and not any(first.mbr[432:436])
        assert not any('/' not in name for name in first.files)
        assert first.files['PHONE/SYSTEM/GEOS.GEO'] == b'internal'
        assert second.files['PHONE/SYSTEM/GEOS.GEO'] == b'external'
        assert first.files['PHONE/USERDATA/HELP/ORBIT.000'] == b'HELP'
        assert first.files['PHONE/WORLD/EXTRAPPS/ORBIT.GEO'] == second.files['PHONE/WORLD/EXTRAPPS/GAME.GEO']
        for vol, fsd in [(first, b'os2.geo'), (second, b'ms4.geo')]:
            assert vol.files['PHONE/SYSTEM/VIDEO/VGA.GEO'] == b'first VIDEO/VGA'
            assert vol.files['PHONE/LOADER.EXE'] == (work / 'diagnostic.exe').read_bytes()
            assert 'PHONE/SECRET.DAT' not in vol.files
            ini = vol.files['PHONE/NET.INI']
            for token in (b'primaryFSD = ' + fsd, b'driver = rdkbd.geo', b'driver = vga.geo',
                          b'defaultLauncher = EXTRAPPS\\Orbit $1', b'app0 = EXTRAPPS\\Orbit $1'):
                assert token in ini, ini
        assert second.files['PHONE/SYSTEM/FS/MS4.GEO'] == b'first FS/MS4'
        assert b'FILES=80' in second.files['FDCONFIG.SYS']
        assert b'cd \\PHONE\r\nLOADER.EXE' in second.files['FDAUTO.BAT']
        check_boot(second, (work / 'assets/nokiageos/boot16.bin').read_bytes())
        assert first.files['PHONE/DOCUMENT/COUNT.TXT'] == second.files['PHONE/DOCUMENT/COUNT.TXT'] == b'0'
        offset = first.offsets['PHONE/DOCUMENT/COUNT.TXT']
    subprocess.run([work / 'bin/sectors', 'data/first/portable.img', 'data/second/portable.img', str(offset)],
                   cwd=work, check=True, timeout=5)
    print('Two mirrored FAT16 volumes, file chains, launcher names and synthetic kernel extent passed')


def check_saved(work):
    for name, value in [('first', b'9'), ('second', b'0')]:
        with closing(Volume(work / f'data/{name}/portable.img')) as vol:
            assert vol.files['PHONE/DOCUMENT/COUNT.TXT'] == value
    print('Independent saved byte retained only on the first card')
