#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise source and JNI checks without an Android toolchain or library."""
import argparse
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile

import guest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[1] / 'engines/wince-portable'))
from build import check_report, library
from workspace import JNI, check_signatures, exports
from wince_sources import verify


def reject(test, *args):
    try:
        test(*args)
    except ValueError:
        return
    raise AssertionError(f'{test.__name__} failed to reject invalid input')


def bridge(profile, root):
    modules = (root / 'hle' / JNI / 'src').rglob('*.rs')
    api = '\n'.join(path.read_text() for path in sorted(modules))
    check_signatures(profile, api)
    reject(check_signatures, profile, api.replace('handle: jlong', 'handle: jint'))
    # Test only the report parser. This synthetic text is not an ELF result.
    symbols = sorted(exports(profile))
    report = f' LOAD 0x4000\n(SONAME) [{library(profile)}]\n(NEEDED) [libc.so]\n'
    report += ''.join(f' FUNC GLOBAL DEFAULT 9 {sym}\n' for sym in symbols)
    check_report(profile, report)
    for bad in [report.replace('0x4000', '0x1000'), report.replace(symbols[0], ''),
                report.replace('_portable.so', '_jni.so'), report + '(NEEDED) [libunicorn.so]\n',
                report + ' FUNC GLOBAL DEFAULT 9 Java_foreign_bridge_x\n']:
        reject(check_report, profile, bad)
    print(f'{profile} rejected signature drift and five invalid synthetic ELF reports')


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('pc', type=Path)
    cli.add_argument('giz', type=Path)
    cli.add_argument('guests', type=Path)
    cli.add_argument('native_pc', type=Path)
    args = cli.parse_args()
    for mode in ('arm', 'thumb'):
        data = guest.image(mode == 'thumb')
        assert (args.guests / (mode + '.exe')).read_bytes() == data
        with ZipFile(args.guests / (mode + '.zip')) as archive:
            assert archive.namelist() == ['Probe.exe'] and archive.read('Probe.exe') == data
    bridge('pc', args.pc)
    bridge('giz', args.giz)
    with TemporaryDirectory(dir=args.pc) as folder:
        temp = Path(folder)
        (temp / 'pc').mkdir()
        (temp / 'pc/LICENSE').write_bytes(b'changed')
        reject(verify, 'pc', temp)
        (temp / 'pc/LICENSE').unlink()
        (temp / 'extra.so').write_bytes(b'unexpected')
        reject(verify, 'pc', temp)
        executable = temp / 'xmp'
        subprocess.run(['cc', '-std=c11', '-I', args.pc / 'hle/xmp/include', HERE / 'xmp.c',
                        '-Wl,--whole-archive', args.native_pc / 'libxmp-lite.a',
                        '-Wl,--no-whole-archive', '-lm', '-o', executable], check=True)
        subprocess.run([executable], check=True, timeout=3)


if __name__ == '__main__':
    main()
