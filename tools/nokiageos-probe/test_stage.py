#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Adversarial source and staging checks. The ELF reports are synthetic."""
from pathlib import Path
import json
import subprocess
import sys
import tempfile
import check

sys.path.insert(0, str(check.ROOT / 'engines/nokiageos/portable'))
import prepare
import plan


def rejects(function, *args):
    try:
        function(*args)
    except ValueError:
        return
    raise AssertionError('Gate accepted invalid input')


def reports():
    report = '''
  Class:                             ELF64
  Type:                              DYN (Position-Independent Executable file)
  Machine:                           AArch64
      [Requesting program interpreter: /system/bin/linker64]
  LOAD 0x000000 0x0000000000000000 0x0000000000000000 0x002000 0x002000 R E 0x4000
  0x0000000000000001 (NEEDED)             Shared library: [libc.so]
  0x0000000000000001 (NEEDED)             Shared library: [libaaudio.so]
  0x000000006ffffffb (FLAGS_1)            Flags: NOW PIE
  12: 0000000000001120 50 OBJECT  GLOBAL DEFAULT  11 abyssme_nokiageos_portable_v1
'''
    check.check_elf(report)
    for before, after in [('AArch64', 'ARM'), ('0x4000', '0x1000'), ('R E', 'RWE'),
                          ('libaaudio.so', 'libretro.so'), ('NOW PIE', 'NOW'),
                          ('linker64', 'ld.so'), ('portable_v1', 'legacy')]:
        rejects(check.check_elf, report.replace(before, after))
    for tag in ('(RUNPATH)', '(RPATH)', '(TEXTREL)', '(NEEDED) Shared library: [libretro.so]'):
        rejects(check.check_elf, report + tag)


def exercise(source, work, archives=None):
    reports()
    with tempfile.TemporaryDirectory(dir=work) as temp:
        folder = Path(temp)
        selected = folder / 'selected'
        if archives:
            prepare.verify(source)
            prepare.select(archives, selected)
            project = 'dosbox-svn'
            for suffix in ('commit', 'tree'):
                name = f'{project}.{suffix}.json'
                (folder / name).write_bytes((archives / name).read_bytes())
            record = folder / 'dosbox-svn.commit.json'
            commit = json.loads(record.read_bytes())
            record.write_text(json.dumps(dict(commit, message='other change')))
            rejects(prepare.origin.tree, project, folder)
            record.write_text(json.dumps(commit))
            record = folder / 'dosbox-svn.tree.json'
            tree = json.loads(record.read_bytes())
            tree['tree'][0]['sha'] = '0' * 40
            record.write_text(json.dumps(tree))
            rejects(prepare.origin.tree, project, folder)
        else:
            for name in prepare.manifest():
                dest = selected / name
                dest.parent.mkdir(parents=True, exist_ok=True)
                dest.write_bytes((source / name).read_bytes())
        prepared = folder / 'prepared'
        prepare.prepare(selected, prepared)
        android = (prepared / 'android.list').read_text().splitlines()
        host = (prepared / 'host.list').read_text().splitlines()
        assert len(android) == len(host) == len(set(android)) == len(set(host)) == 94
        assert set(android) - set(host) == {'src/libretro-common/libco/aarch64.c'}
        assert set(host) - set(android) == {'local/host-co.c'}
        assert [item for item in android if item in host] == [item for item in host if item in android]
        assert (prepared / 'defines.list').read_text().splitlines() == list(plan.DEFINES)
        assert (prepared / 'includes.list').read_text().splitlines() == list(plan.INCLUDES)
        assert (prepared / 'nokiageos-portable.txt').read_bytes() == prepare.notice(source)
        # Also exercise the static plan gate independently of the original file hashes.
        frontend = prepared / 'dosbox-svn/libretro/libretro.cpp'
        saved = frontend.read_bytes()
        for addition in (b'#include "external.h"\n', b'int TandyConfig[4] = {};\n',
                         b'void CDROM_Image_Init(Section *) {}\n',
                         b'unsigned char data[] = {' + b'0xab,' * 16 + b'};\n'):
            frontend.write_bytes(addition + saved)
            rejects(plan.build_plan, prepared, prepare.manifest(), 'host')
        frontend.write_bytes(saved)
        extra = selected / 'libretro.so'
        extra.write_bytes(b'unexpected')
        rejects(prepare.verify, selected)
        extra.unlink()
        target = selected / 'dosbox-svn/AUTHORS'
        target.write_text('wrong')
        rejects(prepare.verify, selected)
        target.unlink()
        rejects(prepare.verify, selected)
        target.symlink_to((source / 'dosbox-svn/AUTHORS').resolve())
        rejects(prepare.verify, selected)
        stage = folder / 'stage'
        for path in (*check.FILES, check.RUNNER):
            (stage / path).parent.mkdir(parents=True, exist_ok=True)
        (stage / check.NOTICE).write_bytes((prepared / 'nokiageos-portable.txt').read_bytes())
        subprocess.run(['as', '--32', prepare.HERE / 'boot16.S', '-o', folder / 'boot.o'], check=True)
        subprocess.run(['objcopy', '-O', 'binary', '--only-section=.text', folder / 'boot.o',
                        stage / check.BOOT], check=True)
        runner = stage / check.RUNNER
        rejects(check.check_files, stage)
        runner.write_bytes(b'placeholder for file inventory tests only')
        check.check_files(stage)
        for name in ['assets/nokiageos/boot.fdpack', 'assets/licenses/nokiageos.txt',
                     'jniLibs/arm64-v8a/libretro.so', 'jniLibs/arm64-v8a/libgeomtools.so',
                     'jniLibs/arm64-v8a/libgeosrunner.so', 'game.geo']:
            file = stage / name
            file.write_bytes(b'wrong')
            rejects(check.check_files, stage)
            file.unlink()
        for name in check.FILES:
            path = stage / name
            data = path.read_bytes()
            path.write_bytes(data + b'wrong')
            rejects(check.check_files, stage)
            path.write_bytes(data)
        runner.unlink()
        runner.symlink_to(stage / check.NOTICE)
        rejects(check.check_files, stage)
    print('Source tampering, missing files, private extras, symlinks and simulated ELF checks passed')


if __name__ == '__main__':
    exercise(Path(sys.argv[1]).resolve(), Path(sys.argv[2]).resolve(),
             Path(sys.argv[3]).resolve() if len(sys.argv) > 3 else None)
