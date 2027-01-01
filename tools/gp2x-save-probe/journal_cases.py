#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build small Caanoo launch cases in a new directory. Never mount or repair a card."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
from struct import pack, pack_into, unpack_from
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

import fixtures
from diagnostic import BASE, DATA, ENTRY, SLOTS

EPOCH = 1798761600  # 2027-01-01 00:00 UTC

# Optional reuse is restricted to the generated 30 December host suite.
# No game, device backup, installed save directory or arbitrary disk input.
SOURCES = {
    'clean': ('good', '5874f66387918f6336a79baa85882544208f068279b21fa777b9b97c7c7703d5'),
    'dirty': ('dirty', 'c6162ccdb6fa4e7a626aac4234c0405b0ab6acd93ba143d36b63469972c49ba2'),
    'empty': ('empty', 'f0aacc2d582b2cd58792592d02dfb0a473171b3763eca0a22c32cadc189e230b'),
    'clean-1k': ('small-block', '5aa5d179ba58fdfaf051e83b9099ca265e81e321e788e708edc629521137cb72'),
    'raw': ('raw', '5d22e20ecba57a5ce45eec0d492bd3c93437a5fce46186583ef612e0101f2b5a'),
}


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def programs(root):
    # Keep the diagnostic's ELF, relocations and SDL bindings. Replace the
    # write-on-open test with a read-only colour test of all four saved bytes.
    (name, image), tone = fixtures.files(58)
    names = image[image.index(b'SDL_SetVideoMode\0'):].split(b'\0\0', 1)[0].split(b'\0')
    names[names.index(b'fwrite')] = b'fread'
    elf = bytearray(image.replace(b'\0fwrite\0', b'\0fread\0\0'))
    ops = []
    emit = ops.append

    def load(reg, offset, equal=False):
        delta = offset - (ENTRY + 4 * len(ops) + 8)
        require(0 <= delta < 4096, 'ARM literal out of range')
        emit((0x059f0000 if equal else 0xe59f0000) | reg << 12 | delta)

    def call(symbol):
        load(12, SLOTS + 4 * names.index(symbol))
        emit(0xe12fff3c)  # blx ip

    buffer = DATA + 128
    pack_into('<III4sI4sI4sII', elf, DATA, BASE + buffer, BASE + DATA + 64,
              BASE + DATA + 72, b'old!', 0x001f, b'new!', 0x07e0, b'cccc', 0xffe0, 0xf800)
    elf[DATA+64:DATA+75] = b'marker\0\0rb\0'
    emit(0xe3a00028)  # SDL_SetVideoMode(40, 30, 16, 0)
    emit(0xe3a0101e)
    emit(0xe3a02010)
    emit(0xe3a03000)
    call(b'SDL_SetVideoMode')
    emit(0xe1a04000)  # r4 = screen
    load(0, DATA + 4)
    load(1, DATA + 8)
    call(b'fopen')
    emit(0xe1a07000)  # r7 = stream
    emit(0xe1a03000)
    load(0, DATA)
    emit(0xe3a01001)
    emit(0xe3a02005)  # fread(buffer, 1, 5, stream) also detects trailing bytes
    call(b'fread')
    load(6, buffer)
    emit(0xe3500004)
    emit(0x13a06000)  # movne r6, #0
    emit(0xe1a00007)
    call(b'fclose')
    load(5, DATA + 36)  # red for a missing, short or unknown marker
    for offset in (12, 20, 28):
        load(0, DATA + offset)
        emit(0xe1560000)  # cmp r6, r0
        load(5, DATA + offset + 4, equal=True)
    loop = len(ops)
    emit(0xe1a00004)
    emit(0xe3a01000)
    emit(0xe1a02005)
    call(b'SDL_FillRect')
    emit(0xe1a00004)
    call(b'SDL_Flip')
    emit(0xea000000 | ((loop - len(ops) - 2) & 0xffffff))
    require(ENTRY + 4 * len(ops) <= SLOTS and len(elf) == len(image), 'Diagnostic layout changed')
    pack_into(f'<{len(ops)}I', elf, ENTRY, *ops)
    (root / 'caanoo.gpe').write_bytes(elf)
    with ZipFile(root / 'caanoo.zip', 'x') as archive:
        archive.writestr(ZipInfo('Caanoo.ini'), b'[info]\nname=Caanoo Journal\npath=Demo/demo.gpe\n')
        for member, data in [(name, elf), tone]:
            archive.writestr(ZipInfo('Demo/' + member), data)


def convert(source, target, raw=False, snapshot=False, update=False):
    src, dst = ('raw', 'qcow2') if raw else ('qcow2', 'raw')
    options = ['-l', 'snapshot.name=user'] if snapshot else []
    if update:
        options.append('-n')
    fixtures.run('qemu-img', 'convert', '-m', '1', '-f', src, '-O', dst, *options, source, target)


def seed(tmp, name, card, suite):
    original, digest = SOURCES[name]
    if suite is None:
        edits = ['ea_set /upper/Demo trusted.overlay.origin ""',
                 'ea_set /upper/Demo trusted.overlay.impure y'] if name == 'clean' else []
        fixtures.fixture(tmp, original, block=1024 if name == 'clean-1k' else 4096,
                         entry='' if name == 'raw' else 'Demo', edits=edits,
                         snapshot=name in ('clean', 'empty'))
        (tmp / original / 'sd.qcow2').rename(card)
    else:
        source = suite / original / 'sd.qcow2'
        require(source.is_file() and not source.is_symlink() and source.stat().st_size < 2 << 20, source)
        data = source.read_bytes()
        require(sha256(data).hexdigest() == digest, f'Unrecognized generated fixture: {source}')
        card.write_bytes(data)


def debug(raw, command):
    return fixtures.run('debugfs', '-R', command, raw)


def crc32c(data):
    crc = 0xffffffff
    for byte in data:
        crc ^= byte
        for _ in range(8):
            crc = (crc >> 1) ^ (0x82f63b78 if crc & 1 else 0)
    return crc


def linux_v3(disk, journal, block, descriptor):
    # debugfs 1.47 sets 64BIT | CSUM_V3 but leaves the first tag UUID
    # zeroed. Also advertise REVOKE and put the actual UUID in that tag.
    disk.seek(journal[0] * block)
    sb = bytearray(disk.read(1024))
    require(unpack_from('>I', sb, 40)[0] in (0x12, 0x13), 'Expected v3 with 64-bit tags')
    pack_into('>I', sb, 40, 0x13)
    pack_into('>I', sb, 252, 0)
    pack_into('>I', sb, 252, crc32c(sb))
    disk.seek(journal[0] * block)
    disk.write(sb)
    if descriptor:
        disk.seek(journal[1] * block)
        tag = bytearray(disk.read(block))
        require(unpack_from('>I', tag, 16)[0] == 8, 'Expected one explicit-UUID tag')
        uuid = sb[48:64]
        tag[28:44] = uuid
        pack_into('>I', tag, block - 4, 0)
        pack_into('>I', tag, block - 4, crc32c(uuid + tag))
        disk.seek(journal[1] * block)
        disk.write(tag)


# Source, home bytes, expected recovery, JBD2 incompat, start, snapshot.
# An empty tree has no in-game save. Corruption must never count as recovery.
CASES = {
    'clean':         (None,       'cccc', 'cccc',    0,    0, 'old!'),
    'dirty':         (None,       'old!', 'new!',    0x12, 1, '-'),
    'empty':         (None,       '-',    'empty',   0,    0, 'empty'),
    'clean-1k':      (None,       'old!', 'old!',    0,    0, '-'),
    'raw':           (None,       'old!', 'old!',    0,    0, '-'),
    'dirty-1k':      ('clean-1k', 'old!', 'new!',    0x12, 1, '-'),
    'raw-dirty':     ('raw',      'old!', 'new!',    0x12, 1, '-'),
    'mounted':       ('clean',    'old!', 'old!',    0x13, 0, '-'),
    'mounted-1k':    ('clean-1k', 'old!', 'old!',    0,    0, '-'),
    'mounted-empty': ('empty',    '-',    'empty',   0,    0, '-'),
    'linux-v3':      ('clean',    'old!', 'new!',    0x13, 1, 'cccc'),
    'revoke':        ('clean',    'old!', 'old!',    0x13, 1, '-'),
    'uncommitted':   ('dirty',    'old!', 'old!',    0x12, 1, '-'),
    'bad-super':     ('dirty',    'old!', 'reject',  0x12, 1, '-'),
    'bad-data':      ('dirty',    'old!', 'reject',  0x12, 1, '-'),
}


def journal_blocks(raw):
    return [int(n) for n in debug(raw, 'blocks <8>').split()]


def freeze_commits(disk, journal, block, name):
    # journal_write ignores E2FSPROGS_FAKE_TIME. Preserve the first verified
    # run's 12 on-disk timestamp bytes, including debugfs 1.47's word order.
    # Only the freshly written commit blocks vary when reusing the pinned SDs.
    stamps = {
        'dirty-1k': [(1798813352, 0, 988892000)],
        'raw-dirty': [(1798813353, 0, 130505000)],
        'linux-v3': [(1798813353, 0, 708028000)],
        'revoke': [(1798813353, 0, 878259000), (1798813353, 0, 878304000)],
    }
    disk.seek(journal[0] * block + 48)
    uuid = disk.read(16)
    for index, stamp in zip((3, 5), stamps[name]):
        start = journal[index] * block
        disk.seek(start)
        commit = bytearray(disk.read(block))
        require(unpack_from('>II', commit) == (0xc03b3998, 2), 'Expected JBD2 commit')
        pack_into('>III', commit, 48, *stamp)
        pack_into('>I', commit, 16, 0)
        pack_into('>I', commit, 16, crc32c(uuid + commit))
        disk.seek(start)
        disk.write(commit)


def variant(root, tmp, name, card, source, block, marker):
    raw = tmp / 'edit.ext4'
    convert(root / source / 'sd.qcow2', raw)
    journal = journal_blocks(raw)
    snapshot = name == 'linux-v3'
    if snapshot:
        convert(raw, card, raw=True)
        fixtures.run('qemu-img', 'snapshot', '-c', 'user', card)
    if source == 'dirty':
        with raw.open('r+b') as disk:
            if name == 'uncommitted':
                disk.seek(journal[3] * block)
                disk.write(bytes(block))
            else:
                # Damage only the journal superblock checksum or data padding.
                disk.seek(journal[0] * block + 252 if name == 'bad-super' else journal[2] * block + 32)
                value = disk.read(1)[0]
                disk.seek(-1, 1)
                disk.write(bytes([value ^ 1]))
    else:
        if source == 'clean':
            with raw.open('r+b') as disk:
                disk.seek(int(debug(raw, 'blocks ' + marker)) * block)
                disk.write(b'old!')
        commands = ['journal_open -c -v 3']
        if name.startswith('mounted'):
            commands = commands + ['journal_close'] if name == 'mounted' else []
            commands.append('feature needs_recovery')
        else:
            target = int(debug(raw, 'blocks ' + marker))
            (tmp / 'payload').write_bytes(b'new!'.ljust(block, b'\0'))
            commands.append(f'journal_write -b {target} payload')
            if name == 'revoke':
                commands.append(f'journal_write -r {target} payload')
            commands.append('journal_close')
        result = subprocess.run(['debugfs', '-w', '-f', '-', raw.name], cwd=tmp,
                                input=('\n'.join(commands) + '\n').encode('ascii'),
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, check=True)
        print(result.stdout.decode(), end='')
        with raw.open('r+b') as disk:
            if not name.startswith('mounted'):
                freeze_commits(disk, journal, block, name)
            if name in ('linux-v3', 'revoke', 'mounted'):
                linux_v3(disk, journal, block, name != 'mounted')
    convert(raw, card, raw=True, update=snapshot)
    if snapshot:
        fixtures.checkpoint(card)
        # qemu-img records wall time even with a fixed e2fsprogs clock.
        with card.open('r+b') as disk:
            table = unpack_from('>Q', disk.read(72), 64)[0]
            disk.seek(table + 16)
            disk.write(pack('>II', EPOCH, 0))


def check_marker(raw, marker, expected):
    if expected in ('empty', '-'):
        listing = debug(raw, 'ls -p /upper/Demo')
        require([entry.split(b'/')[5] for entry in listing.splitlines() if entry] == [b'.', b'..'],
                'Expected an empty launch directory')
    else:
        require(debug(raw, 'cat ' + marker) == expected.encode('ascii'), f'Expected {expected} at {marker}')


def reference(tmp, card, name, block, marker, dirty, log):
    _, before, expected, features, start, snapshot = CASES[name]
    raw = tmp / 'reference.ext4'
    if snapshot != '-':
        convert(card, raw, snapshot=True)
        check_marker(raw, marker, snapshot)
        raw.unlink()
    # Re-read the *final* active QCOW2 mapping. Only this disposable raw copy
    # goes to e2fsck. Keep even a successful repair away from the startup case.
    convert(card, raw)
    check_marker(raw, marker, before)
    journal = journal_blocks(raw)
    with raw.open('rb') as disk:
        disk.seek(1024)
        sb = disk.read(1024)
        require(1024 << unpack_from('<I', sb, 24)[0] == block and
                unpack_from('<I', sb, 96)[0] == (0x2c6 if dirty else 0x2c2), 'Wrong ext4 geometry or flags')
        disk.seek(journal[0] * block)
        jsb = disk.read(1024)
        require(unpack_from('>I', jsb, 28)[0] == start and unpack_from('>I', jsb, 40)[0] == features,
                'Wrong journal start or features')
        if start:
            disk.seek(journal[2] * block)
            require(disk.read(4) == b'new!', 'Missing journal payload')
    dump = debug(raw, 'logdump -a').decode()
    print(f'[{name}] {block} bytes, needs_recovery={int(dirty)}, incompat={features:#x}', file=log)
    print(dump, end='', file=log)
    if start:
        target = int(debug(raw, 'blocks ' + marker))
        require(f'FS block {target} logged at journal block 2' in dump, 'Wrong target block')
        require(dump.count('(commit block)') == (0 if name == 'uncommitted' else 2 if name == 'revoke' else 1),
                'Unexpected commit count')
        if name == 'revoke':
            require(f'Revoke FS block {target}' in dump, 'Missing revoke')
    for options in [('-p', '-E', 'journal_only'), ('-fn',)]:
        result = subprocess.run(['e2fsck', *options, raw.name], cwd=tmp, text=True,
                                stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        print('e2fsck', *options, 'exit', result.returncode, file=log)
        print(result.stdout, end='', file=log, flush=True)
        if expected == 'reject':
            error = 'Journal superblock is corrupt' if name == 'bad-super' else 'Invalid checksum'
            require(error in result.stdout, f'Expected {error}')
            return
        require(result.returncode == 0 and 'checksum error' not in result.stdout.lower()
                and 'invalid checksum' not in result.stdout.lower(), result.stdout)
    check_marker(raw, marker, expected)
    print(f'Marker {before} -> {expected}\n', file=log)


def generate(root, suite):
    root = root.absolute()
    root.mkdir(mode=0o700)
    programs(root)
    with (root / 'reference.log').open('x') as log, (root / 'cases.tsv').open('x') as rows:
        print('case\tpackage\tblock\tneeds_recovery\tincompat\tstart\tsnapshot\thome\treference\tstartup\tsha256',
              file=rows)
        for name, (source, before, expected, features, start, snapshot) in CASES.items():
            card = root / name / 'sd.qcow2'
            card.parent.mkdir()
            package, marker = ('caanoo.gpe', '/upper/marker') if name.startswith('raw') else (
                'caanoo.zip', '/upper/Demo/marker')
            block = 1024 if name.endswith('-1k') else 4096
            dirty = source is not None or name == 'dirty'
            with TemporaryDirectory(dir=root) as tmp:
                if source is None:
                    seed(Path(tmp), name, card, suite)
                else:
                    variant(root, Path(tmp), name, card, source, block, marker)
            fixtures.run('qemu-img', 'check', '-f', 'qcow2', card)
            digest = sha256(card.read_bytes()).hexdigest()
            with TemporaryDirectory(dir=root) as tmp:
                reference(Path(tmp), card, name, block, marker, dirty, log)
            require(sha256(card.read_bytes()).hexdigest() == digest, 'Changed QCOW2')
            # e2fsck can discard an incomplete transaction. The bounded
            # in-app reader should refuse an open transaction without a commit.
            startup = 'reject' if name == 'uncommitted' else expected
            print(name, package, block, int(dirty), hex(features), start, snapshot, before, expected,
                  startup, digest, sep='\t', file=rows, flush=True)
            print(name, before, '->', expected, digest, flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path, help='new directory under private scratch')
    parser.add_argument('--suite', type=Path, help='reuse only the pinned December fixtures')
    args = parser.parse_args()
    os.environ['LC_ALL'] = 'C.UTF-8'
    os.environ['E2FSPROGS_FAKE_TIME'] = str(EPOCH)
    generate(args.root, args.suite)
