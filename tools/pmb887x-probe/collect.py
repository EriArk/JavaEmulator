#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Collect only reviewed PMB source blobs. Never request a branch, commit or source archive."""
import argparse
from collections import defaultdict
from hashlib import sha1
import io
import os
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory, NamedTemporaryFile

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'engines/pmb887x/portable'))
import sources


def groups(cache, key, rows):
    pending = defaultdict(list)
    size = 0
    for row in rows:
        name, _, length, oid = row
        path = cache / key / name
        if path.exists() or path.is_symlink():
            sources.read_source(cache, key, row, False)
            continue
        if not re.fullmatch('[0-9a-f]{40}', oid) or not sources.select(key, name):
            raise ValueError(f'Unreviewed source object {key}/{name}')
        if pending and (len(pending) >= 480 or size + length > 8 << 20):
            yield pending
            pending = defaultdict(list)
            size = 0
        pending[oid].append(row)
        size += length
    if pending:
        yield pending


def git(repo, *args, data=None):
    result = subprocess.run(['git', '-C', str(repo), '-c', 'protocol.version=2', '-c', 'gc.auto=0',
                             '-c', 'index.threads=1', '-c', 'fetch.unpackLimit=1', *args],
                            input=data, stdout=subprocess.PIPE, check=True, timeout=120,
                            env={**os.environ, 'GIT_TERMINAL_PROMPT': '0'})
    return result.stdout


def extract(cache, key, pending, stream):
    for oid, references in pending.items():
        size = references[0][2]
        if stream.readline() != f'{oid} blob {size}\n'.encode():
            raise ValueError(f'Unexpected Git object for {references[0][0]}')
        data = stream.read(size)
        if (len(data) != size or stream.read(1) != b'\n' or
                sha1(f'blob {size}\0'.encode() + data).hexdigest() != oid):
            raise ValueError(f'Incorrect Git blob for {references[0][0]}')
        for row in references:
            name = row[0]
            output = cache / key / name
            if output.resolve() != cache.resolve() / key / name or output.is_symlink() or row[2] != size:
                raise ValueError(f'Invalid source destination {key}/{name}')
            output.parent.mkdir(parents=True, exist_ok=True)
            # Never replace an existing input, even if two preparations overlap.
            with NamedTemporaryFile(dir=output.parent) as temp:
                temp.write(data)
                temp.flush()
                os.link(temp.name, output)
    if stream.read(1):
        raise ValueError('Unexpected data after Git objects')


def batch(cache, key, pending, repo):
    if not pending or any(not re.fullmatch('[0-9a-f]{40}', oid) for oid in pending):
        raise ValueError('Expected explicit Git blob IDs')
    repo_name = sources.PINS[key][0]
    ids = ''.join(oid + '\n' for oid in pending).encode()
    git(repo, 'fetch', '--quiet', '--no-tags', '--no-recurse-submodules', '--no-write-fetch-head',
        '--stdin', f'https://github.com/{repo_name}.git', data=ids)
    extract(cache, key, pending, io.BytesIO(git(repo, 'cat-file', '--batch', data=ids)))


def collect(cache):
    cache.mkdir(parents=True, exist_ok=True)
    plan = sources.inventory(cache, True)
    with TemporaryDirectory(dir=cache.parent) as folder:
        git(folder, 'init', '--quiet', '--bare')
        for key, rows in plan.items():
            fetched = 0
            for pending in groups(cache, key, rows):
                batch(cache, key, pending, folder)
                fetched += sum(map(len, pending.values()))
                print(key, 'new files', fetched, flush=True)
            print(key, len(rows), 'selected files', flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('cache', type=Path)
    collect(parser.parse_args().cache)
