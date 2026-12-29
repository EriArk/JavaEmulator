#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Transport only the pinned PMB887x builder inputs between offline Linux hosts."""
import argparse
from binascii import crc32
from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import re
import stat
from struct import Struct
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'engines/pmb887x/portable'))
import sources


MAX_TREE = 8 << 20       # Full index in a provisioning cache, as in sources.py.
MAX_INDEX = 2 << 20      # Only selected rows travel.
MAX_BLOB = 4 << 20
MAX_ZIP = 96 << 20
FILE_ATTR = 0o100644 << 16


def directory(path):
    if not path.is_dir() or path.resolve() != path.absolute():
        raise ValueError(f'Expected a real directory without links or parent traversal at {path}')


def fresh(path):
    directory(path.parent)
    if os.path.lexists(path):
        raise FileExistsError(f'Use a fresh output at {path}')


@contextmanager
def regular(path, limit):
    before = path.lstat()
    if not stat.S_ISREG(before.st_mode) or before.st_nlink != 1 or before.st_size > limit:
        raise ValueError(f'Linked, special or oversized file at {path}')
    with os.fdopen(os.open(path, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK), 'rb') as stream:
        if not os.path.samestat(before, os.fstat(stream.fileno())):
            raise ValueError(f'File changed while opening {path}')
        yield stream
        if before.st_ctime_ns != os.fstat(stream.fileno()).st_ctime_ns:
            raise ValueError(f'File changed while reading {path}')


def unique_object(pairs):
    value = dict(pairs)
    if len(value) != len(pairs):
        raise ValueError('Duplicate JSON field')
    return value


def selection(key, raw):
    """Apply the same revision, selection and TSV locks as sources.inventory."""
    try:
        tree = json.loads(raw, object_pairs_hook=unique_object)
        paths = [item['path'] for item in tree['tree']]
        if tree['truncated'] is not False or len(set(paths)) != len(paths):
            raise ValueError(f'Incomplete or duplicate tree entries for {key}')
        rows = sources.entries(key, tree)
        for name, _, size, oid in rows:
            if (not re.fullmatch(r'[A-Za-z0-9_./+@-]+', name)
                    or any(p in ('', '.', '..') for p in name.split('/'))
                    or type(size) is not int or not 0 <= size <= MAX_BLOB
                    or not re.fullmatch('[0-9a-f]{40}', oid)):
                raise ValueError(f'Invalid source row for {key}')
    except (KeyError, TypeError, AttributeError, RecursionError) as error:
        raise ValueError(f'Malformed source index for {key}') from error
    if hashlib.sha256(sources.manifest(rows)).hexdigest() != sources.LOCK[key]:
        raise ValueError(f'Changed source selection for {key}')
    return rows


def members(read, *, cache=None):
    """Yield the same checked files for export, verification and restore."""
    indexes = {}
    blobs = {}
    for key in sorted(sources.PINS):
        name = key + 'tree.json'
        raw = read(name)
        rows = selection(key, raw)
        tree = {'sha': sources.PINS[key][1], 'truncated': False, 'tree': [
            dict(path=path, mode=mode, size=size, sha=oid, type='blob')
            for path, mode, size, oid in rows]}
        data = json.dumps(tree, sort_keys=True, separators=(',', ':')).encode() + b'\n'
        if len(data) > MAX_INDEX or (cache is None and raw != data):
            raise ValueError(f'Expected only canonical selected rows in {name}')
        indexes[name] = data
        for path, _, size, oid in rows:
            blobs[f'{key}/{path}'] = (size, oid)
    if cache is not None:
        check_layout(cache, indexes.keys() | blobs.keys())
    yield from indexes.items()
    for name, (size, oid) in blobs.items():
        data = read(name, size)
        if len(data) != size or hashlib.sha1(f'blob {size}\0'.encode() + data).hexdigest() != oid:
            raise ValueError(f'Wrong Git blob for {name}')
        yield name, data


def check_layout(cache, names):
    # Reject receipts, empty extra directories and links, even outside the selection.
    expected = set(names)
    folders = {str(p) for name in names for p in Path(name).parents}

    def visit(folder, prefix):
        with os.scandir(folder) as entries:
            for entry in entries:
                name = prefix + entry.name
                if name in folders and entry.is_dir(follow_symlinks=False):
                    visit(entry.path, name + '/')
                elif name in expected and entry.is_file(follow_symlinks=False):
                    expected.remove(name)
                else:
                    raise ValueError(f'Unexpected cache entry {name!r}')

    visit(cache, '')
    if expected:
        raise ValueError(f'Missing cache entry {min(expected)}')


def export(cache, output):
    directory(cache)
    fresh(output)
    if cache.absolute() in output.absolute().parents:
        raise ValueError('Keep the ZIP outside the read-only cache')

    def read(name, limit=MAX_TREE):
        with regular(cache / name, limit) as stream:
            return stream.read(limit + 1)

    with TemporaryDirectory(dir=output.parent) as tmp:
        path = Path(tmp) / 'sources.zip'
        with ZipFile(path, 'x', allowZip64=False) as archive:
            for name, data in members(read, cache=cache):
                entry = ZipInfo(name)  # Stored, 1980-01-01 00:00:00.
                entry.create_system = 3
                entry.external_attr = FILE_ATTR
                archive.writestr(entry, data)
        with regular(path, MAX_ZIP) as stream:
            read_archive(stream)
            stream.seek(0)
            pin = hashlib.file_digest(stream, 'sha256').hexdigest()
        os.link(path, output)
    return pin


# Read the fixed ZIP32 layout in manifest order, without trusting a central
# directory, offsets or any archive name.
# Requiring identical headers and footer also excludes extra fields, gaps,
# hidden records, comments and trailers. No decompressor runs.
LOCAL = Struct('<4s5H3I2H')
CENTRAL = Struct('<4s6H3I5H2I')
END = Struct('<4s4H2IH')


class StoredKit:
    def __init__(self, stream):
        self.stream = stream
        self.central = bytearray()
        self.count = 0

    def read(self, name, size=None):
        offset = self.stream.tell()
        header = self.stream.read(LOCAL.size)
        if len(header) != LOCAL.size:
            raise ValueError(f'Missing header for {name}')
        encoded = name.encode('ascii')
        fields = LOCAL.unpack(header)
        crc, length = fields[6], fields[8]
        # ZIP 2.0, no flags, stored, midnight on 1980-01-01, no extra fields.
        metadata = (20, 0, 0, 0, 33, crc, length, length, len(encoded), 0)
        if (fields != (b'PK\x03\x04', *metadata)
                or (length > MAX_INDEX if size is None else length != size)
                or self.stream.read(len(encoded)) != encoded):
            raise ValueError(f'Unexpected ZIP entry, size or attributes at {name}')
        data = self.stream.read(length)
        if len(data) != length or crc32(data) != crc:
            raise ValueError(f'Corrupt ZIP entry at {name}')
        # Unix creator, no comment, single disk, regular file.
        self.central.extend(CENTRAL.pack(b'PK\x01\x02', 0x0314, *metadata, 0, 0, 0, FILE_ATTR, offset))
        self.central.extend(encoded)
        self.count += 1
        return data

    def finish(self):
        end = END.pack(b'PK\x05\x06', 0, 0, self.count, self.count, len(self.central), self.stream.tell(), 0)
        if self.stream.read(len(self.central)) != self.central or self.stream.read(len(end) + 1) != end:
            raise ValueError('Unexpected ZIP directory or extra data')


def read_archive(stream, stage=None):
    archive = StoredKit(stream)
    for name, data in members(archive.read):
        if stage is not None:
            dest = stage / name
            dest.parent.mkdir(parents=True, exist_ok=True)
            with dest.open('xb') as output:
                output.write(data)
    archive.finish()
    return archive.count - len(sources.PINS)


def verify(path, pin, stage=None):
    directory(path.parent)
    if not re.fullmatch('[0-9a-f]{64}', pin):
        raise ValueError('Expected a lowercase SHA-256 digest')
    with regular(path, MAX_ZIP) as stream:
        if hashlib.file_digest(stream, 'sha256').hexdigest() != pin:
            raise ValueError('ZIP SHA-256 mismatch')
        stream.seek(0)
        return read_archive(stream, stage)


def restore(path, pin, output):
    fresh(output)
    with TemporaryDirectory(dir=output.parent) as tmp:
        stage = Path(tmp) / 'inputs'
        stage.mkdir()
        count = verify(path, pin, stage)
        # Reserve this name exclusively, even against another concurrent restore.
        output.mkdir()
        stage.rename(output)
    return count


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    create = commands.add_parser('export')
    create.add_argument('cache', type=Path)
    create.add_argument('zip', type=Path)
    for action in ('verify', 'restore'):
        command = commands.add_parser(action)
        command.add_argument('zip', type=Path)
        command.add_argument('sha256')
        if action == 'restore':
            command.add_argument('out', type=Path)
    args = parser.parse_args()
    try:
        if args.command == 'export':
            print(f'{export(args.cache, args.zip)}  {args.zip.name}')
        elif args.command == 'restore':
            print(f'Restored {restore(args.zip, args.sha256, args.out)} PMB source files in {args.out}')
        else:
            print(f'Verified {verify(args.zip, args.sha256)} PMB source files in {args.zip}')
    except (OSError, ValueError) as error:
        parser.error(str(error))


if __name__ == '__main__':
    main()
