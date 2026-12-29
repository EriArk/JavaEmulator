#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline preparation and packaging tests using pinned input trees and report fixtures."""
import argparse
from pathlib import Path
import shutil
import tempfile
from unittest.mock import patch
import xml.etree.ElementTree as xml

import check
import prepare


def refused(fn, *args):
    try:
        fn(*args)
    except ValueError:
        return
    raise AssertionError(f'{fn.__name__} accepted invalid input')


def report(platform):
    result = f"""Class: ELF64
Type: DYN (Position-Independent Executable file)
Machine: AArch64
[Requesting program interpreter: /system/bin/linker64]
 LOAD 0x000000 0x0000000000000000 0x0000000000000000 0x200 0x200 R 0x4000
 LOAD 0x004000 0x0000000000004000 0x0000000000004000 0x500 0x500 R E 0x4000
 (NEEDED) Shared library: [libc.so]
  15: 0000000000002014  20 OBJECT  GLOBAL DEFAULT  11 abyssme_{platform}_portable_v1
"""
    if platform == 'didj':
        result += ' (NEEDED) Shared library: [libEGL.so]\n'
    return result


def exercise(platform, inputs, work):
    engine = prepare.ROOT / 'engines' / platform
    artwork = engine / f'portable/res/drawable/sticker_{platform}.xml'
    assert xml.parse(artwork).getroot().tag == 'vector'
    raw = work / 'raw'
    _, pins = prepare.copy_sources(engine, inputs, raw)
    link = work / 'linked'
    link.symlink_to(raw.resolve())
    refused(prepare.copy_sources, engine, link, work / 'bad')
    first = raw / next(iter(pins))
    first.rename(work / 'good')
    refused(prepare.copy_sources, engine, raw, work / 'bad')
    first.symlink_to((work / 'good').resolve())
    refused(prepare.copy_sources, engine, raw, work / 'bad')
    first.unlink()
    first.write_bytes(b'unverified')
    refused(prepare.copy_sources, engine, raw, work / 'bad')
    (work / 'good').replace(first)
    (raw / 'unlisted.bin').write_bytes(b'unlisted')
    prepared = work / 'prepared'
    prepare.prepare(engine, raw, prepared)
    assert not (prepared / 'sources/unlisted.bin').exists()
    folder = work / 'stage'
    shutil.copytree(prepared / 'assets', folder / 'assets')
    notice = folder / f'assets/licenses/{platform}-portable.txt'
    runner = folder / f'jniLibs/arm64-v8a/lib{platform}_run.so'
    runner.parent.mkdir(parents=True)
    refused(check.check, platform, folder)
    runner.touch()
    refused(check.check, platform, folder)
    runner.write_bytes(b'fixture')
    valid = report(platform)
    with patch('check.subprocess.check_output', return_value=valid):
        check.check(platform, folder)
        extra = runner.with_name('libextra.so')
        extra.touch()
        refused(check.check, platform, folder)
        extra.unlink()
        extra.symlink_to(runner.resolve())
        refused(check.check, platform, folder)
        extra.unlink()
        notice.write_bytes(b'unverified')
        refused(check.check, platform, folder)
    for old, new in [('ELF64', 'ELF32'), ('AArch64', 'X86-64'), ('DYN', 'EXEC'),
                     ('linker64', 'linker'), ('0x4000', '0x1000'), ('0x4000', 'broken'),
                     ('_portable_v1', '_private'), ('libc.so', 'libother.so')]:
        refused(check.check_elf, platform, valid.replace(old, new, 1))
    for extra in ['(NEEDED) Shared library: [libdidj_unicorn.so]',
                  '(NEEDED) Shared library: [libzaurus_main.so]', '(NEEDED) invalid',
                  '(RUNPATH) [$ORIGIN]', '(RPATH) [/tmp]']:
        refused(check.check_elf, platform, valid + extra)
    if platform == 'didj':
        refused(check.check_elf, platform, valid.replace('libEGL.so', 'liblog.so'))
    print(f'{platform} preparation and synthetic readelf refusal cases passed')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('platform', choices=check.NOTICE)
    parser.add_argument('inputs', type=Path)
    parser.add_argument('work', type=Path)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(dir=args.work) as tmp:
        exercise(args.platform, args.inputs, Path(tmp))
