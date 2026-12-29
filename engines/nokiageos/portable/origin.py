# SPDX-License-Identifier: GPL-3.0-only
"""Verify the two Git trees and selected source blobs without a checkout or submodule fetch."""
from collections import defaultdict
from datetime import datetime
from hashlib import sha1
import json

PINS = {
    'dosbox-svn': 'cde336e86fb71a036a560912f6fa19aa6aa3ac41',
    'libretro-common': 'fa8a1b572a444fcb552007019f8caf68281108aa',
}
TREES = {
    'dosbox-svn': '4f7aba4aa450734070d594f20ce2ec4ab651d300',
    'libretro-common': 'a2310a3b2ded15953a93995c25545dd3056114b0',
}
# The REST API normalizes both dates to UTC. Restore the offsets shown in
# the two upstream .patch headers to reproduce the unsigned Git commits.
OFFSETS = {'dosbox-svn': '+0100', 'libretro-common': '+0200'}


def git_id(kind, body):
    # SHA-1 is the upstream Git object format. Source manifests use SHA-256.
    return sha1(f'{kind} {len(body)}\0'.encode('ascii') + body).hexdigest()


def commit_id(project, record):
    if record['verification']['reason'] != 'unsigned':
        raise ValueError('Recheck the signed commit format')
    lines = ['tree ' + record['tree']['sha']]
    lines += ['parent ' + row['sha'] for row in record['parents']]
    for role in ('author', 'committer'):
        person = record[role]
        seconds = int(datetime.fromisoformat(person['date'].replace('Z', '+00:00')).timestamp())
        lines.append(f"{role} {person['name']} <{person['email']}> {seconds} {OFFSETS[project]}")
    lines.extend(['', record['message'], ''])
    return git_id('commit', '\n'.join(lines).encode('utf-8'))


def tree(project, inputs):
    pin = PINS[project]
    commit = json.loads((inputs / f'{project}.commit.json').read_bytes())
    report = json.loads((inputs / f'{project}.tree.json').read_bytes())
    if (commit.get('sha') != pin or commit_id(project, commit) != pin or commit['tree']['sha'] != TREES[project]
            or report.get('sha') != pin or report.get('truncated') is not False):
        raise ValueError(f'Incomplete or wrong Git records for {project}')
    entries, folders = {}, defaultdict(list)
    for row in report['tree']:
        path, mode, oid = row['path'], row['mode'], row['sha']
        if path in entries or any(part in ('', '.', '..') for part in path.split('/')):
            raise ValueError(f'Invalid Git entry at {path}')
        if len(oid) != 40 or mode not in ('100644', '100755', '040000', '160000', '120000'):
            raise ValueError(f'Unexpected object at {path}')
        entries[path] = (mode, oid)
        parent, _, name = path.rpartition('/')
        key = name.encode('utf-8') + (b'/' if mode == '040000' else b'')
        item = (mode.lstrip('0') + ' ' + name).encode('utf-8') + b'\0' + bytes.fromhex(oid)
        folders[parent].append((key, item))
    for parent, contents in folders.items():
        body = b''.join(item for _, item in sorted(contents))
        expected = ('040000', TREES[project]) if not parent else entries.get(parent)
        if ('040000', git_id('tree', body)) != expected:
            raise ValueError(f'Git tree mismatch at {project}/{parent}')
    if '' not in folders or any(mode == '040000' and path not in folders
                                for path, (mode, _) in entries.items()):
        raise ValueError(f'Incomplete tree for {project}')
    if project == 'dosbox-svn' and entries.get('libretro/deps/common') != ('160000', PINS['libretro-common']):
        raise ValueError('Different libretro-common gitlink')
    print(f'{project} at {pin}, checked tree {TREES[project]} and {len(entries)} entries')
    return entries
