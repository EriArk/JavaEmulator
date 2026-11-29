#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Stage the ARM64 QEMU executable and its runtime closure for the private host."""
import argparse
import re
import shutil
import subprocess
from pathlib import Path


def stage(qemu, syslibs, boards, dest):
    libs = dest / 'jniLibs/arm64-v8a'
    assets = dest / 'assets/pmb887x'
    libs.mkdir(parents=True, exist_ok=True)
    assets.mkdir(parents=True, exist_ok=True)
    loader = 'ld-linux-aarch64.so.1'
    pending = {qemu.name: qemu, loader: syslibs / loader}
    mapping = {}
    while pending:
        name, source = pending.popitem()
        if name in mapping:
            continue
        headers = subprocess.check_output(['readelf', '-h', '-d', source], text=True)
        if not re.search(r'Machine:\s+AArch64', headers):
            raise ValueError(f'{source.name} is not an ARM64 binary')
        target = 'libpmb_' + re.sub(r'[^a-zA-Z0-9]', '_', name) + '.so'
        if target in mapping.values():
            raise ValueError(f'Ambiguous library name {name}')
        shutil.copyfile(source, libs / target)
        subprocess.run(['aarch64-linux-gnu-strip', '--strip-unneeded', libs / target], check=True)
        mapping[name] = target
        for dep in re.findall(r'\(NEEDED\).*?\[(.*?)\]', headers):
            pending[dep] = syslibs / dep
    (assets / 'libraries').write_text(''.join(f'{name}={mapping[name]}\n' for name in sorted(mapping)))
    shutil.copytree(boards, assets / 'board', dirs_exist_ok=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('qemu', 'syslibs', 'boards', 'dest'):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    stage(args.qemu, args.syslibs, args.boards, args.dest)
