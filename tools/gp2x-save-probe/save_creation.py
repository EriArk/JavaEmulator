#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Model creation of a first in-game save with ordered data and a metadata transaction."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
from shutil import copyfile
import subprocess
from tempfile import TemporaryDirectory

import journal_cases as cases

MARKER = '/upper/Demo/marker'


def make(root, tmp, block):
    # Start empty. Use the host ext4 tools to obtain all metadata for a
    # conventional file creation, including the correct checksums.
    tree = tmp / 'tree'
    (tree / 'upper/Demo').mkdir(parents=True)
    (tree / 'work/work').mkdir(parents=True)
    first, last = tmp / 'empty.ext4', tmp / 'saved.ext4'
    cases.fixtures.run('mkfs.ext4', '-q', '-F', '-b', str(block), '-d', tree,
                       '-O', '^metadata_csum_seed,^orphan_file', first, '32M')
    (tmp / 'marker').write_bytes(b'new!')
    copyfile(first, last)
    subprocess.run(['debugfs', '-w', '-R', 'write marker ' + MARKER, last.name], cwd=tmp,
                   check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    cases.check_marker(last, MARKER, 'new!')
    data = int(cases.debug(last, 'blocks ' + MARKER))
    changed = {}
    with first.open('rb') as old, last.open('rb') as saved:
        for i in range(first.stat().st_size // block):
            a, b = old.read(block), saved.read(block)
            if a != b:
                changed[i] = b
    # Directory, inode, descriptor and both bitmaps go to the journal.
    # The game data reaches its home block before the metadata commit.
    directory = int(cases.debug(last, 'blocks /upper/Demo'))
    descriptor = 2 if block == 1024 else 1
    bitmap = int.from_bytes(changed[descriptor][:4], 'little')
    cases.require(directory in changed and bitmap in changed and data in changed, 'Missing changed blocks')
    with first.open('r+b') as old:
        old.seek(data * block)
        old.write(changed.pop(data))
    name = 'create-' + str(block)
    # Control with no pending writes. A bitmap mismatch must still fail
    # the final consistency check even if the recovery bit is present.
    control = tmp / 'control.ext4'
    copyfile(first, control)
    cases.fixtures.run('debugfs', '-w', '-R', 'feature needs_recovery', control)
    with control.open('r+b') as disk:
        disk.seek(bitmap * block)
        disk.write(changed[bitmap])
    refused = root / (name + '-incomplete') / 'sd.qcow2'
    refused.parent.mkdir()
    cases.convert(control, refused, raw=True)
    cases.fixtures.run('qemu-img', 'check', '-f', 'qcow2', refused)
    control.unlink()
    (tmp / 'metadata').write_bytes(b''.join(changed.values()))
    targets = ','.join(map(str, changed))
    operations = f'journal_open -c -v 3\njournal_write -b {targets} metadata\njournal_close\n'
    subprocess.run(['debugfs', '-w', '-f', '-', first.name], input=operations.encode('ascii'), cwd=tmp,
                   check=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    cases.check_marker(first, MARKER, 'empty')
    # Checkpoint one bitmap before the group descriptor. The next open
    # needs the associated committed metadata before comparing these CRCs.
    with first.open('r+b') as disk:
        disk.seek(bitmap * block)
        disk.write(changed[bitmap])
    card = root / name / 'sd.qcow2'
    card.parent.mkdir()
    cases.convert(first, card, raw=True)
    cases.fixtures.run('qemu-img', 'check', '-f', 'qcow2', card)
    # Check the reference using a decoded copy of the final active mapping.
    check = tmp / 'check.ext4'
    cases.convert(card, check)
    cases.fixtures.run('e2fsck', '-p', '-E', 'journal_only', check)
    cases.fixtures.run('e2fsck', '-fn', check)
    cases.check_marker(check, MARKER, 'new!')
    print(name, len(changed), 'metadata blocks, checkpointed bitmap', bitmap, 'new!')
    return name, sha256(card.read_bytes()).hexdigest(), sha256(refused.read_bytes()).hexdigest()


def generate(root):
    root.mkdir(parents=True)
    cases.programs(root)
    with (root / 'cases.tsv').open('x', encoding='ascii') as rows:
        print('case\tpackage\tblock\tneeds_recovery\tincompat\tstart\tsnapshot\thome\treference\tstartup\tsha256', file=rows)
        for block in (1024, 4096):
            with TemporaryDirectory(dir=root) as tmp:
                name, digest, refused = make(root, Path(tmp), block)
                print(name, 'caanoo.zip', block, 1, '0x12', 1, '-', 'empty', 'new!', 'new!', digest, sep='\t', file=rows)
                print(name + '-incomplete', 'caanoo.zip', block, 1, '0x0', 0, '-', 'empty',
                      '-', 'reject', refused, sep='\t', file=rows)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path, help='new work directory')
    os.environ['LC_ALL'] = 'C.UTF-8'
    os.environ['E2FSPROGS_FAKE_TIME'] = str(cases.EPOCH)
    generate(parser.parse_args().root)
