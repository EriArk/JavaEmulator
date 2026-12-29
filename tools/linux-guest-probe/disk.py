#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the same empty-file builder that the Zaurus runner uses."""
import io
from pathlib import Path
import struct
import subprocess
import sys
import tarfile
import tempfile


def archive(files):
    out = io.BytesIO()
    with tarfile.open(fileobj=out, mode='w:gz', format=tarfile.USTAR_FORMAT) as tar:
        folders = set()
        for name, data in files.items():
            for parent in reversed(Path(name).parents):
                if parent == Path(".") or parent in folders or ".." in parent.parts:
                    continue
                directory = tarfile.TarInfo(str(parent))
                directory.type = tarfile.DIRTYPE
                tar.addfile(directory)
                folders.add(parent)
            entry = tarfile.TarInfo(name)
            entry.size = len(data)
            tar.addfile(entry, io.BytesIO(data))
    return out.getvalue()


def check(executable, folder):
    with tempfile.TemporaryDirectory(dir=folder) as tmp:
        hdd1 = Path(tmp) / 'generated.tgz'
        image = Path(tmp) / 'microdrive.img'

        def run(error=None):
            result = subprocess.run([executable, hdd1, image], capture_output=True, text=True, timeout=10)
            if result.returncode != int(bool(error)) or (error and error not in result.stderr):
                raise RuntimeError(f'Unexpected disk result {result.returncode} {result.stderr}')

        image.write_bytes(b'original')
        files = {'hdd1/.sys/hdlist1.dat': b'test'}
        hdd1.write_bytes(archive(files))
        run('empty file')
        assert image.read_bytes() == b'original'
        target = Path(tmp) / 'target'
        target.touch()
        image.unlink()
        image.symlink_to(target.name)
        run('Cannot open Zaurus disk files')
        assert target.stat().st_size == 0
        image.unlink()
        image.touch()
        hdd1.rename(Path(tmp) / 'input')
        hdd1.symlink_to('input')
        run('Cannot open Zaurus disk files')
        hdd1.unlink()
        (Path(tmp) / 'input').rename(hdd1)
        run('hdimage2')
        image.write_bytes(b'')
        files['hdd1/.sys/hdimage2.tgz'] = archive({'hdd2/../other': b'bad'})
        hdd1.write_bytes(archive(files))
        run('unexpected path')
        image.write_bytes(b'')
        files['hdd1/.sys/hdimage2.tgz'] = archive({'hdd2/test': b'generated', 'hdd3/test': b'example'})
        hdd1.write_bytes(archive(files))
        run()
        assert image.stat().st_size == 4095737856
        assert image.stat().st_blocks * 512 < 64 << 20
        with image.open('rb') as disk:
            mbr = disk.read(512)
            assert mbr[510:] == b'\x55\xaa'
            sectors = (63, 205632, 1028160, 7999488)
            for i, kind in enumerate([0x83, 0x83, 0x0c]):
                off = 446 + 16*i
                assert mbr[off+4] == kind
                assert struct.unpack_from('<II', mbr, off+8) == (sectors[i], sectors[i+1] - sectors[i])
                disk.seek(512 * sectors[i] + (1080 if i < 2 else 82))
                assert disk.read(2 if i < 2 else 8) == (b'\x53\xef' if i < 2 else b'FAT32   ')
        print('Zaurus sparse disk, partitions and refusal checks passed')


if __name__ == '__main__':
    check(Path(sys.argv[1]).resolve(), Path(sys.argv[2]))
