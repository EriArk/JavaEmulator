#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Additional startup cases derived only from generated Caanoo fixtures."""
import argparse
import os
import subprocess
from hashlib import sha256
from pathlib import Path
from struct import pack_into, unpack_from
from tempfile import TemporaryDirectory

import journal_cases as cases

BLOCK = 4096
MARKER = '/upper/Demo/marker'
INPUTS = {
    'revoke': '110412b6c8a1df2a6dbf354caa662d29d73d9a6f3090ee5f0133c6b7cd2adde6',
    'mounted': '4720f1b1e3b5d141d008be5b2a95aeea4e7c3fc4b03434d568f0dff92618ed9e',
}


def checksum(data, at, seed=b''):
    pack_into('>I', data, at, 0)
    pack_into('>I', data, at, cases.crc32c(seed + data))


def change(raw, name):
    journal = cases.journal_blocks(raw)
    with raw.open('r+b') as disk:
        def get(i):
            disk.seek(journal[i] * BLOCK)
            return bytearray(disk.read(BLOCK))

        def put(i, data):
            disk.seek(journal[i] * BLOCK)
            disk.write(data)

        head = get(0)[:1024]
        uuid = head[48:64]
        tail = get(4)
        cases.require(unpack_from('>II', tail, 0) == (0xc03b3998, 5), 'Missing revoke')
        if name == 'bad-revoke-header':
            tail[0] ^= 1
            put(4, tail)
        elif name == 'bad-revoke-sequence':
            tail[11] ^= 1
            put(4, tail)
        elif name == 'unfinished-tail':
            put(5, bytes(BLOCK))
        elif name == 'bad-commit':
            commit = get(3)
            commit[16] ^= 1
            put(3, commit)
        elif name == 'bad-revoke-checksum':
            tail[BLOCK - 1] ^= 1
            put(4, tail)
        elif name == 'bad-target':
            tag = get(1)
            pack_into('>I', tag, 12, journal[2])
            checksum(tag, BLOCK - 4, uuid)
            put(1, tag)
        elif name == 'foreign-owner':
            tag = get(1)
            tag[28] ^= 1
            checksum(tag, BLOCK - 4, uuid)
            put(1, tag)
        elif name == 'ring-wrap':
            # Relocate the descriptor and data to the end. The commit
            # follows at index 1. Leave no revoke in this modified log.
            put(len(journal) - 2, get(1))
            put(len(journal) - 1, get(2))
            put(1, get(3))
            for i in range(2, 6):
                put(i, bytes(BLOCK))
            pack_into('>I', head, 28, len(journal) - 2)
            checksum(head, 252)
            put(0, head)
        else:
            raise ValueError(name)
        return unpack_from('>I', head, 40)[0], unpack_from('>I', head, 28)[0]


def make_v2(raw):
    target = int(cases.debug(raw, 'blocks ' + MARKER))
    (raw.parent / 'payload').write_bytes(b'new!'.ljust(BLOCK, b'\0'))
    cmd = f'feature ^needs_recovery\njournal_open -c -v 2\njournal_write -b {target} payload\njournal_close\n'
    subprocess.run(['debugfs', '-w', '-f', '-', raw.name], cwd=raw.parent, check=True,
                   input=cmd.encode('ascii'), stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    journal = cases.journal_blocks(raw)
    with raw.open('rb') as disk:
        disk.seek(journal[0] * BLOCK)
        head = disk.read(1024)
        features, start = unpack_from('>I', head, 40)[0], unpack_from('>I', head, 28)[0]
        cases.require(features & 0x18 == 8 and start == 1, f'Expected v2, got {features:#x} at {start}')
        return features, start


def generate(root, inputs):
    root.mkdir(parents=True)
    cases.programs(root)
    with (root / 'cases.tsv').open('x', encoding='ascii') as rows:
        print('case\tpackage\tblock\tneeds_recovery\tincompat\tstart\tsnapshot\thome\treference\tstartup\tsha256', file=rows)
        for name in ('bad-revoke-header', 'bad-revoke-sequence', 'unfinished-tail', 'bad-commit',
                     'bad-revoke-checksum', 'bad-target', 'foreign-owner', 'ring-wrap', 'v2'):
            source = 'mounted' if name == 'v2' else 'revoke'
            src = inputs / source / 'sd.qcow2'
            cases.require(sha256(src.read_bytes()).hexdigest() == INPUTS[source], 'Expected pinned generated cases')
            with TemporaryDirectory(dir=root) as tmp:
                card = root / name / 'sd.qcow2'
                card.parent.mkdir()
                raw = Path(tmp) / 'test.ext4'
                cases.convert(src, raw)
                flags, start = make_v2(raw) if name == 'v2' else change(raw, name)
                cases.check_marker(raw, MARKER, 'old!')
                cases.convert(raw, card, raw=True)
                cases.fixtures.run('qemu-img', 'check', '-f', 'qcow2', card)
                valid = name in ('ring-wrap', 'v2')
                if valid:
                    cases.fixtures.run('e2fsck', '-p', '-E', 'journal_only', raw)
                    cases.fixtures.run('e2fsck', '-fn', raw)
                    cases.check_marker(raw, MARKER, 'new!')
                print(name, 'caanoo.zip', BLOCK, 1, hex(flags), start, '-', 'old!', 'new!' if valid else '-',
                      'new!' if valid else 'reject', sha256(card.read_bytes()).hexdigest(),
                      sep='\t', file=rows, flush=True)
                print(name, hex(flags), start, 'new!' if valid else 'reject')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('inputs', type=Path, help='journal_cases.py output from the pinned --suite run')
    opts = parser.parse_args()
    os.environ['LC_ALL'] = 'C.UTF-8'
    os.environ['E2FSPROGS_FAKE_TIME'] = str(cases.EPOCH)
    generate(opts.root, opts.inputs)
