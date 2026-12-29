#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exchange verified inputs for the isolated portable ARM64 debug target."""
import argparse
from hashlib import sha256
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

from restore_platform import check_pin, kit

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import portable_cores as cores


def read(path):
    kit.check_paths(path, ('',))
    with ZipFile(path) as archive:
        entries = {name: archive.read(name) for name in archive.namelist() if not name.endswith('/')}
    guest = {name: entries.pop(name) for name in list(entries) if name.startswith('rp2040/')}
    return cores.sources(cores.selections(), archive=entries), cores.guest_files(guest)


def export(sources, output):
    files = cores.verify_zip(cores.selections(), sources)
    guest = cores.guest_files()
    output.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=output.parent) as folder:
        path = Path(folder) / 'portable-kit.zip'
        kit.write_zip(path, {**files, **guest})
        if read(path) != (files, guest):
            raise ValueError('Portable builder kit round trip failed')
        data = path.read_bytes()
        with output.open('xb') as dest:
            dest.write(data)
    print(f'{sha256(data).hexdigest()}  {output.name}')


def restore(path, pin, root=cores.ROOT):
    build = root / 'build'
    if build.exists() or build.is_symlink():
        raise ValueError(f'Refusing to overlay {build}')
    check_pin(path, pin)
    sources, guest = read(path)
    with TemporaryDirectory(dir=root) as folder:
        stage = Path(folder) / 'build'
        kit.runtime.write_files(stage, sources)
        kit.runtime.write_files(stage / 'rp2040-boot/assets', guest)
        stage.rename(build)
    print(f'Restored {len(sources)} portable source files and {len(guest)} guest inputs')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    sub = cli.add_subparsers(dest='cmd', required=True)
    create = sub.add_parser('export')
    create.add_argument('sources', type=Path)
    create.add_argument('output', type=Path)
    load = sub.add_parser('restore')
    load.add_argument('path', type=Path)
    load.add_argument('sha256')
    args = cli.parse_args()
    try:
        if args.cmd == 'export':
            export(args.sources, args.output)
        else:
            restore(args.path, args.sha256)
    except (BadZipFile, OSError, ValueError) as exc:
        cli.error(str(exc))
