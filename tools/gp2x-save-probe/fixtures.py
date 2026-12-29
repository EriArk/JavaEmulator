#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Generate private test cards from scratch. No guest, mounts or downloaded inputs."""
import argparse
import hashlib
from pathlib import Path
from struct import pack_into, unpack_from
import subprocess
import sys
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'gp2x-probe'))
from diagnostic import files


def run(*args):
    return subprocess.run(args, check=True, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE).stdout


def checkpoint(card):
    # qemu-img creates a disk-only snapshot. Add an opaque, shared VM-state
    # cluster beyond the disk as savevm would. This is not a runnable VM.
    image = bytearray(card.read_bytes())
    cluster = 65536
    table = (len(image) + cluster - 1) // cluster
    image.extend(bytes((table + 2) * cluster - len(image)))
    ref_table = unpack_from('>Q', image, 48)[0]
    refs = unpack_from('>Q', image, ref_table)[0]
    snap = unpack_from('>Q', image, 64)[0]
    for pointer, size in [(40, 36), (snap, snap + 8)]:
        l1 = unpack_from('>Q', image, pointer)[0]
        pack_into('>I', image, size, 2)
        pack_into('>Q', image, l1 + 8, table * cluster)
    pack_into('>HH', image, refs + table * 2, 2, 2)
    pack_into('>Q', image, table * cluster, (table + 1) * cluster)
    image[-cluster:] = bytes(range(256)) * 256
    pack_into('>I', image, snap + 32, cluster)
    pack_into('>Q', image, snap + 40, cluster)
    card.write_bytes(image)


def fixture(root, name, block=4096, entry='Demo', edits=(), snapshot=False):
    home = root / name
    game = home / 'tree' / 'upper' / entry
    game.mkdir(parents=True)
    (home / 'tree/work/work').mkdir(parents=True)
    if name != 'empty':
        (game / 'profile').mkdir()
        (game / 'profile/ä.sav').write_bytes(bytes(range(256)) * 33)
        (game / 'marker').write_bytes(b'old!')
        (game / 'flag').touch()
    if name == 'too-many':
        for n in range(62):
            (game / str(n)).touch()
    if name == 'too-large':
        (game / 'too-large').write_bytes(b'a' * ((2 << 20) + 1))
    if name == 'outside':
        (home / 'tree/.profile').write_bytes(b'HOME')
    if name == 'link':
        (game / 'alias').symlink_to('../marker')
    if name == 'hardlink':
        import os
        os.link(game / 'marker', game / 'alias')
    if name == 'unsafe':
        (game / 'bad\\name').touch()
    if name == 'program':
        (game / 'demo.gpe').touch()
    raw, card = home / 'test.ext4', home / 'sd.qcow2'
    run('mkfs.ext4', '-q', '-F', '-b', str(block), '-d', home / 'tree',
        '-O', '^metadata_csum_seed,^orphan_file', raw, '32M')
    for command in edits:
        run('debugfs', '-w', '-R', command, raw)
    if name == 'dirty':
        start = int(run('debugfs', '-R', 'blocks /upper/Demo/marker', raw))
        (home / 'payload').write_bytes(b'new!'.ljust(block, b'\0'))
        (home / 'commands').write_text(
            f'journal_open -c -v 3\njournal_write -b {start} payload\njournal_close\n', encoding='ascii')
        subprocess.run(['debugfs', '-w', '-f', 'commands', raw.name], cwd=home, check=True)
        if run('debugfs', '-R', 'cat /upper/Demo/marker', raw) != b'old!':
            raise ValueError('Expected the new bytes only in the journal')
    run('qemu-img', 'convert', '-m', '1', '-f', 'raw', '-O', 'qcow2', raw, card)
    if snapshot:
        run('qemu-img', 'snapshot', '-c', 'user', card)
        if name != 'empty':
            start = int(run('debugfs', '-R', 'blocks /upper/Demo/marker', raw))
            run('qemu-io', '-f', 'qcow2', '-c', f'write -P 0x63 {block * start} 4', card)
        checkpoint(card)
    run('qemu-img', 'check', '-f', 'qcow2', card)


def programs(root):
    for model, machine in enumerate(('gp2x', 'wiz', 'caanoo'), 56):
        entries = files(model)
        with ZipFile(root / (machine + '.zip'), 'x') as archive:
            if model == 57:
                archive.writestr('Demo/start.gpe', b'exec ./demo.gpe\n')
            for name, content in entries:
                archive.writestr('Demo/' + name, content)
    (root / 'raw.gpe').write_bytes(files(56)[0][1])


def journal(root):
    fixture(root, 'dirty')
    # A private copy of the normal packages/<hash> and data/<hash> layout.
    game = (root / 'gp2x.zip').read_bytes()
    key = hashlib.sha256(game).hexdigest()
    package = root / 'gp2x/packages' / key
    package.mkdir(parents=True)
    (package / 'card.pkg').write_bytes(game)
    (package / 'card.properties').write_text(
        f'archive=true\nentry=Demo/demo.gpe\narchiveSha256={key}\n', encoding='ascii')
    saves = root / 'gp2x/data' / key
    saves.mkdir(parents=True)
    (saves / 'sd.qcow2').write_bytes((root / 'dirty/sd.qcow2').read_bytes())


def invalid(root):
    original = (root / 'good/sd.qcow2').read_bytes()
    l1 = unpack_from('>Q', original, 40)[0]
    l2 = unpack_from('>Q', original, l1)[0] & ((1 << 63) - 1)
    start = unpack_from('>Q', original, l2)[0] & ((1 << 63) - 1)
    for name, offset, fmt, value in (
            ('backing', 8, '>Q', 512), ('dirty-qcow', 72, '>Q', 1),
            ('external', 72, '>Q', 4), ('wrong-size', 24, '>Q', 1 << 30),
            ('compressed', l2, '>Q', 1 << 62), ('alias', l2, '>Q', l1),
            ('bad-offset', l1, '>Q', 1 << 56), ('bad-super', start + 1024 + 56, '<H', 0),
            ('bad-group', start + 4096, '<I', 0)):
        data = bytearray(original)
        pack_into(fmt, data, offset, value)
        (root / name).mkdir()
        (root / name / 'sd.qcow2').write_bytes(data)
    (root / 'truncated').mkdir()
    (root / 'truncated/sd.qcow2').write_bytes(original[:70000])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('group', choices=['valid', 'overlay', 'limits', 'journal'])
    args = parser.parse_args()
    where = args.root
    if args.group == 'valid':
        where.mkdir()
        programs(where)
        fixture(where, 'good', snapshot=True, edits=[
            'ea_set /upper/Demo trusted.overlay.origin ""',
            'ea_set /upper/Demo trusted.overlay.impure y'])
        fixture(where, 'small-block', 1024)
        fixture(where, 'raw', entry='')
        invalid(where)
    elif args.group == 'overlay':
        fixture(where, 'empty', snapshot=True)
        for case in ('link', 'hardlink', 'unsafe', 'outside', 'program'):
            fixture(where, case)
    elif args.group == 'limits':
        fixture(where, 'opaque', edits=['ea_set /upper/Demo trusted.overlay.opaque y'])
        fixture(where, 'whiteout', edits=['ea_set /upper/Demo/flag trusted.overlay.whiteout y'])
        fixture(where, 'too-large')
        fixture(where, 'too-many')
    else:
        journal(where)
    print('Generated', args.group, 'fixtures in', where)
