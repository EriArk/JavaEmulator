#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a private build tree from the shared GamePark source and verified offline inputs."""
from hashlib import sha256
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import sys

HERE = Path(__file__).resolve().parent
SHARED = HERE.parent / 'portable'
sys.path.insert(0, str(HERE.parents[1]))
from gp2x.portable.prepare import FILES


def prepare(work, notice):
    root = Path(os.environ['ABYSSME_GP2X_SOURCES'])
    if root.is_symlink() or any(p.is_symlink() for p in root.rglob('*')):
        raise ValueError('Unexpected link in Motorola source inputs')
    if {p.relative_to(root).as_posix() for p in root.rglob('*') if p.is_file()} != FILES.keys():
        raise ValueError('Expected the five reviewed SkyEmu and stb files')
    work.mkdir()
    for name, digest in FILES.items():
        content = (root / name).read_bytes()
        if sha256(content).hexdigest() != digest:
            raise ValueError('Unexpected Motorola source input ' + name)
        target = work / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(content)

    # Keep both private handset guests and the standalone GamePark model intact.
    for name in ('guest.h', 'runtime.h', 'abi.cpp', 'audio.cpp', 'codecs.c', 'devices.cpp',
                 'files.cpp', 'loader.cpp', 'machine.cpp', 'storage.cpp', 'tasks.cpp', 'video.cpp'):
        shutil.copyfile(SHARED / name, work / name)
    subprocess.run(['patch', '-p1', '--fuzz=0', '--batch', '--forward', '-i', HERE / 'portable.patch'],
                   cwd=work, check=True)
    parts = [HERE / 'NOTICE.txt', HERE.parent / 'bridge/src/main/assets/licenses/MotoEZX.txt',
             work / 'sky/LICENSE', work / 'stb/LICENSE']
    if notice.is_symlink():
        raise ValueError('Refusing to overwrite a link')
    notice.parent.mkdir(parents=True, exist_ok=True)
    notice.write_bytes(b'\n'.join(path.read_bytes() for path in parts))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('work', type=Path)
    parser.add_argument('notice', type=Path)
    args = parser.parse_args()
    prepare(args.work, args.notice)
