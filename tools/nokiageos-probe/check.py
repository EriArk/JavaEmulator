#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Verify the complete standalone Nokia stage before Gradle merges assets."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
RUNNER = 'jniLibs/arm64-v8a/libnokiageos_run.so'
NOTICE = 'assets/licenses/nokiageos-portable.txt'
BOOT = 'assets/nokiageos/boot16.bin'
FILES = {
    NOTICE: '7534003f8e84eff8618068df968b478b59ab4b93142e58c498666a15967a117f',
    BOOT: '935ac9bd7069919616792ab8e0756ab1b0d7536b1c7c4dd93f87be63de9c668a',
}
ART = 'c99aaec12cd8ddcf2a3ae6c19ad33f1db458098296ae33e3914d26a817d288b8'
STICKER = ROOT / 'design-concepts/platform-stickers/n9000.webp'


def check_elf(report):
    if not (re.search(r'Class:\s+ELF64\b', report)
            and re.search(r'Machine:\s+AArch64\b', report)
            and re.search(r'Type:\s+DYN\b', report)
            and 'Requesting program interpreter: /system/bin/linker64]' in report
            and re.search(r'\(FLAGS_1\).*\bPIE\b', report)):
        raise ValueError('Expected an Android ARM64 PIE runner')
    markers = re.findall(r'\bOBJECT\s+GLOBAL\s+DEFAULT\s+\d+\s+(abyssme_\w+)\b', report)
    if markers != ['abyssme_nokiageos_portable_v1']:
        raise ValueError('Unexpected Communicator runner identity')
    loads = [line.split() for line in report.splitlines() if line.lstrip().startswith('LOAD ')]
    if not loads or any(int(row[-1], 0) < 16384 or int(row[-1], 0) & (int(row[-1], 0) - 1)
                        or ('W' in ''.join(row[6:-1]) and 'E' in ''.join(row[6:-1])) for row in loads):
        raise ValueError('Bad LOAD permissions or alignment')
    needed = set(re.findall(r'\(NEEDED\).*?\[([^\]]+)\]', report))
    if (len(needed) != report.count('(NEEDED)') or not {'libc.so', 'libaaudio.so'} <= needed
            or needed - {'libc.so', 'libm.so', 'libdl.so', 'liblog.so', 'libaaudio.so'}
            or any(tag in report for tag in ('(RPATH)', '(RUNPATH)', '(TEXTREL)'))):
        raise ValueError(f'Unexpected Communicator dependencies {sorted(needed)}')


def check_files(stage):
    if stage.is_symlink() or not stage.is_dir():
        raise ValueError(f'Expected an isolated stage at {stage}')
    expected = {RUNNER, *FILES}
    found = set()
    for path in stage.rglob('*'):
        name = path.relative_to(stage).as_posix()
        if path.is_symlink():
            raise ValueError(f'Linked path {name}')
        if path.is_dir():
            continue
        if not path.is_file() or name not in expected or not path.stat().st_size:
            raise ValueError(f'Unexpected stage file {name}')
        found.add(name)
    if found != expected:
        raise ValueError(f'Missing Communicator files {sorted(expected - found)}')
    if STICKER.is_symlink() or sha256(STICKER.read_bytes()).hexdigest() != ART:
        raise ValueError('Check the Communicator photo and notice')
    for name, expected_hash in FILES.items():
        if sha256((stage / name).read_bytes()).hexdigest() != expected_hash:
            raise ValueError(f'Wrong digest for {name}')


def check_apk(archive, selected):
    """Keep system ZIPs, firmware, private runners and saves out of the standalone APK."""
    art = []
    for item in archive.infolist():
        if item.is_dir():
            continue
        name = item.filename
        path = name.casefold()
        leaf = path.rsplit('/', 1)[-1]
        if leaf.split('.', 1)[0] == 'sticker_nokiageos':
            art.append(item)
        if selected and name in FILES:
            if sha256(archive.read(item)).hexdigest() != FILES[name]:
                raise ValueError(f'Changed Communicator resource {name}')
            continue
        if selected and name == RUNNER.replace('jniLibs/', 'lib/'):
            continue
        if (path.startswith(('assets/nokiageos/', 'assets/licenses/nokiageos',
                             'assets/geos/', 'assets/freedos/')) or
                leaf.startswith(('libgeosrunner', 'libgeomtools', 'libnokiageos', 'libdosbox')) or
                leaf.endswith(('.geo', '.fdpack')) or
                leaf in {'libretro.so', 'kernel.sys', 'command.com', 'himemx.exe', 'net.ini', 'loader.exe',
                         'portable.img', 'portable.zip', 'boot16.bin', 'geos.zip', 'nokiageos.zip'}):
            raise ValueError(f'Unexpected Communicator input {name}')
    if not selected and not art:
        return
    if (not selected or len(art) != 1
            or not re.fullmatch(r'res/drawable[^/]*/sticker_nokiageos\.webp', art[0].filename)
            or sha256(archive.read(art[0])).hexdigest() != ART):
        raise ValueError('Unexpected, missing or changed Communicator sticker')


def check(stage, readelf='readelf'):
    check_files(stage)
    report = subprocess.check_output([readelf, '-W', '-h', '-l', '-d', '--dyn-syms', stage / RUNNER],
                                     text=True, env=dict(os.environ, LC_ALL='C'))
    check_elf(report)
    print('Checked Communicator runner, boot code, notice and sticker')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('stage', type=Path)
    parser.add_argument('--readelf', default='readelf')
    args = parser.parse_args()
    check(args.stage, args.readelf)
