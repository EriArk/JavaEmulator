#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Select the reviewed sources for LGE, LittleFS and both MicroPython ports."""
import argparse
from io import BytesIO
from pathlib import Path
import subprocess

from runtime import PORT, digest, emscripten_notices, read_tree, write_files

ENGINE = 'TinyCircuits-Tiny-Game-Engine'
REVISIONS = {
    'lge': {'': 'c225ad0aaf428081e50f105e5d56dbf401cf1fa2'},
    'littlefs': {'': '1863dc7883d82bd6ca79faa164b65341064d1c16'},
    'color': {
        '': '28cfbc90d4122f4e900c82ff14ff6c7ebd211711',
        'lib/micropython-lib': '50ed36fbeb919753bcc26ce13a8cffd7691d06ef',
        ENGINE: '64b5f0dc4ceebf273bf6bbc36261fdcfbe2ee4f2',
        ENGINE + '/lib/bm8563': 'c8b01e715a0cd0e59700453d8f67b8c62e36380d',
        ENGINE + '/lib/cglm': 'da4224ba32f47472900a00ce9eb1d6b7c1003fa4',
        ENGINE + '/lib/FastNoiseLite': '88a0850f2eac6c7043a6d7bf1d6344b5cdf89a8a',
    },
    'firmware': {
        '': '09f2b86450f430ce5c19815bcc624502ce3948ec',
        'lib/pico-sdk': '2062372d203b372849d573f252cf7c6dc2800c0a',
        'lib/mbedtls': '1bc2c9cb8b8fe4659bd94b8ebba5a4c02029b7fa',
        'lib/tinyusb': '4bfab30c02279a0530e1a56f4a7c539f2d35a293',
    },
}
HASHES = {
    'lge': 'f877cf3fa6b3e12b5ab1f25b4cffeb9022eb3bea77237c64c7c2c66d7b0da5b1',
    'littlefs': 'e88ae224ac68355d26320ed99414ca2bc18fc95ba883cfc6d4fa7913f1d23fb2',
    'color': '50087cc4bc580508ddd68ef3ac916959f0c266b066a32cd6f8602e82cba4827e',
    'firmware': 'c88b7a53a133f60fae030e483b57b6ba4746d7d4829fc5e20dbdff7dd6c088e1',
}


def names(group):
    if group == 'lge':
        return ['LICENSE', 'cpu.js', 'font.js', 'sound.js']
    if group == 'littlefs':
        return ['LICENSE.md', 'lfs.c', 'lfs.h', 'lfs_util.c', 'lfs_util.h']
    result = []
    for line in (PORT / 'support' / (group + '.sources')).read_text().splitlines():
        folder, *items = line.split()
        result.extend((Path(folder) / name).as_posix() for name in items)
    if len(result) != len(set(result)):
        raise ValueError(f'{group}: duplicate source path')
    return result


def from_git(group, source):
    """Read objects at the pinned revisions even if an earlier build patched the checkout."""
    repo = REVISIONS[group]
    by_repo = {path: [] for path in repo}
    for name in names(group):
        path = max((p for p in repo if not p or name.startswith(p + '/')), key=len)
        by_repo[path].append(name)
    files = {}
    for path, paths in by_repo.items():
        git = ['git', '-C', source / path]
        revision = repo[path]
        if subprocess.check_output(git + ['rev-parse', 'HEAD'], text=True).strip() != revision:
            raise ValueError(f'{group}/{path}: check out {revision} and its pinned submodules')
        batch = ''.join(f'{revision}:{name.removeprefix(path + "/")}\n' for name in paths)
        data = BytesIO(subprocess.check_output(git + ['cat-file', '--batch'], input=batch.encode()))
        for name in paths:
            header = data.readline().split()
            if len(header) != 3 or header[1] != b'blob':
                raise ValueError(f'{name} missing from {revision}')
            files[name] = data.read(int(header[2]))
            if data.read(1) != b'\n':
                raise ValueError(f'Error reading {name} from {revision}')
    return files


def validate(group, files):
    actual = digest(files)
    if files.keys() != set(names(group)) or actual != HASHES[group]:
        raise ValueError(f'{group}: unexpected sources ({actual}). Check the pinned revision and file set.')


def sources(group, source):
    files = from_git(group, source) if (source / '.git').exists() else read_tree(source)
    validate(group, files)
    return files


def prepare(group, source, dest):
    files = sources(group, source)
    if dest.exists() and any(dest.iterdir()):
        raise ValueError(f'Use an empty destination for {group}: {dest}')
    write_files(dest, files)
    print(f'{group}: selected {len(files)} verified files')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('group', choices=REVISIONS)
    cli.add_argument('source', type=Path, help='Pinned checkout with submodules or exported directory')
    cli.add_argument('dest', type=Path, help='Empty work or distribution directory')
    cli.add_argument('--wasm-notices', type=Path, help='Generate the shared Thumby WebAssembly notices')
    args = cli.parse_args()
    try:
        prepare(args.group, args.source, args.dest)
        if args.wasm_notices:
            version = subprocess.check_output(['emcc', '-dumpversion'], text=True).strip()
            if version.removesuffix('-git') != '3.1.68':
                raise ValueError('Use Emscripten 3.1.68 for LittleFS and Color MicroPython')
            args.wasm_notices.write_bytes(emscripten_notices('3.1.68', True))
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        cli.error(str(exc))
