#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare the same Handyplay subset from a clean checkout or the Beta 2 archive."""
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile

REVISION = '460b149302e9a52523bc314a37efabbee9f3d666'
ARCHIVE_SIZE = 320279
ARCHIVE_SHA256 = '3b74ebe5b69a88b5ade480ddc7936fb4def9511032ea30d332a663b5de318e26'
SUBSET_SHA256 = '3766ad18b2e285e41cb3447d6a69460ddf67906962f541e14c7bca8e55804869'
NATIVE = Path(__file__).resolve().parent / 'native'


def source_bytes(source):
    if source.is_dir():
        git = ['git', '--no-replace-objects', '--no-optional-locks',
               '-c', f'safe.directory={source}', '-C', str(source)]
        if subprocess.check_output(git + ['rev-parse', '--show-toplevel']).strip() != bytes(source):
            raise ValueError('Pass the Handyplay checkout root')
        if subprocess.check_output(git + ['rev-parse', 'HEAD']).strip() != REVISION.encode():
            raise ValueError(f'Expected Handyplay revision {REVISION}')
        if subprocess.check_output(git + ['status', '--porcelain', '--untracked-files=normal',
                                          '--ignore-submodules=none']):
            raise ValueError('Use a clean Handyplay checkout')
        return subprocess.check_output(git + ['archive', '--format=tar', '--prefix=Handyplay/',
                                              REVISION, '--', 'LICENSE', 'exen-core'])

    if not source.is_file():
        raise ValueError('Pass a Handyplay checkout or exen-vm.tar.gz')
    # Hash and parse the same bytes. Do not open a second copy by path.
    with source.open('rb') as stream:
        data = stream.read(ARCHIVE_SIZE + 1)
    if sha256(data).hexdigest() != ARCHIVE_SHA256:
        raise ValueError('Wrong SHA-256 for Beta 2 exen-vm.tar.gz')
    return data


def fingerprint(files):
    # Independent of Git's tar timestamps, permissions, ordering and compression.
    digest = sha256()
    for name, data in sorted(files.items()):
        digest.update(name.encode() + b'\0' + sha256(data).digest())
    return digest.hexdigest()


def subset(data):
    files = {}
    with tarfile.open(fileobj=BytesIO(data)) as archive:
        if archive.pax_headers.get('comment') != REVISION:
            raise ValueError('Wrong Handyplay archive revision')
        for entry in archive:
            if entry.isdir():
                continue  # Never apply archive directory metadata.
            name = entry.name
            if (not entry.isfile() or name in files or '..' in name.split('/') or
                    not (name == 'Handyplay/LICENSE' or name.startswith('Handyplay/exen-core/'))):
                raise ValueError(f'Unexpected Handyplay member {name!r}')
            files[name] = archive.extractfile(entry).read()
    if fingerprint(files) != SUBSET_SHA256:
        raise ValueError('Handyplay exen-core or LICENSE differs from the published subset')
    return files


def prepare(source, destination):
    patches = [NATIVE / name for name in ('android.patch', 'image.patch', 'sms.patch')]
    sprite = NATIVE / 'SpriteList.zig'
    for path in [*patches, sprite, NATIVE / 'session.zig', NATIVE / 'frontend.c',
                 NATIVE / 'melody.h', NATIVE.parent.parent / 'handheld/native/frontend.h']:
        if not path.is_file() or not path.stat().st_size:
            raise ValueError(f'Missing or empty ExEn input {path}')

    files = subset(source_bytes(source.resolve()))
    destination.mkdir()
    for name, data in files.items():
        path = destination / Path(name).relative_to('Handyplay')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    for patch in patches:
        with patch.open('rb') as stream:
            subprocess.run(['patch', '-s', '--batch', '--forward', '--fuzz=0', '-p1'],
                           cwd=destination, stdin=stream, check=True)
    shutil.copyfile(sprite, destination / 'exen-core/natives/exen/SpriteList.zig')
    prepared = {'Handyplay/' + str(p.relative_to(destination)): p.read_bytes()
                for p in destination.rglob('*') if p.is_file()}
    print(f'Handyplay {REVISION} prepared, {len(prepared)} files, SHA-256 {fingerprint(prepared)}')


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(f'Usage: {sys.argv[0]} <source> <new directory>')
    try:
        prepare(Path(sys.argv[1]), Path(sys.argv[2]))
    except (OSError, ValueError, tarfile.TarError, subprocess.CalledProcessError) as error:
        sys.exit(f'ExEn source preparation failed: {error}')
