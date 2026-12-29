#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Gate the isolated two-file stage before a portable module can package it."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess

NOTICE = {
    'zaurus': '06d5e554400463442b2a20b669de2f0e0ab8f44765a9e66d4d52e58dffa26482',
    'didj': 'a95e94d5a6dcbe9a346a8cbbfd3a808d1b9f047a310b6eb4e69e33e94fd35fd9',
}


def check_elf(platform, report):
    if not (re.search(r'Class:\s+ELF64\b', report)
            and re.search(r'Machine:\s+AArch64\b', report)
            and re.search(r'Type:\s+DYN\b', report)
            and 'Requesting program interpreter: /system/bin/linker64]' in report):
        raise ValueError('Expected a 64-bit Android ARM PIE runner')
    markers = re.findall(r'\bOBJECT\s+GLOBAL\s+DEFAULT\s+\d+\s+(abyssme_\w+_portable_v\d+)\b', report)
    if markers != [f'abyssme_{platform}_portable_v1']:
        raise ValueError('Missing or unexpected interpreter identity')
    align = [line.split()[-1] for line in report.splitlines() if line.lstrip().startswith('LOAD ')]
    if not align or any(int(a, 0) < 16384 or int(a, 0) & (int(a, 0) - 1) for a in align):
        raise ValueError('Expected at least 16 KiB LOAD alignment')
    allowed = {'libandroid.so', 'libdl.so', 'liblog.so', 'libm.so', 'libc.so'}
    required = {'libc.so'}
    if platform == 'didj':
        required.add('libEGL.so')
    if platform == 'zodiac':
        required.add('libz.so')
        allowed.remove('libandroid.so')
    allowed.update(required)
    needed = set(re.findall(r'\(NEEDED\).*?\[([^\]]+)\]', report))
    if (len(needed) != report.count('(NEEDED)') or required - needed or needed - allowed
            or '(RPATH)' in report or '(RUNPATH)' in report):
        raise ValueError(f'Unexpected {platform} dependencies {sorted(needed)}')


def check(platform, folder, readelf='readelf'):
    runner = folder / f'jniLibs/arm64-v8a/lib{platform}_run.so'
    notice = folder / f'assets/licenses/{platform}-portable.txt'
    if folder.is_symlink() or not folder.is_dir():
        raise ValueError(f'Missing or linked stage {folder}')
    files = set()
    for path in folder.rglob('*'):
        if path.is_symlink():
            raise ValueError(f'Unexpected link {path}')
        if not path.is_dir():
            if not path.is_file():
                raise ValueError(f'Unexpected file type {path}')
            files.add(path)
    if files != {notice, runner}:
        raise ValueError(f'Unexpected {platform} stage {files ^ {notice, runner}}')
    if runner.stat().st_size == 0:
        raise ValueError(f'Empty runner {runner}')
    if hashlib.sha256(notice.read_bytes()).hexdigest() != NOTICE[platform]:
        raise ValueError(f'Incorrect notice {notice}')
    report = subprocess.check_output([readelf, '-W', '-h', '-l', '-d', '--dyn-syms', runner],
                                     text=True, env=dict(os.environ, LC_ALL='C'))
    check_elf(platform, report)
    print(f'Checked {platform} runner and notice')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('platform', choices=NOTICE)
    parser.add_argument('folder', type=Path)
    parser.add_argument('--readelf', default='readelf')
    args = parser.parse_args()
    check(args.platform, args.folder, args.readelf)
