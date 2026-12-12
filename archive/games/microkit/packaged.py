# SPDX-License-Identifier: MIT
"""Build deterministic mobile game archives with just Python 3."""
import gzip
import io
import tarfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def zipped(files):
    stream = io.BytesIO()
    with zipfile.ZipFile(stream, 'w') as out:
        for name, raw in sorted(files.items()):
            entry = zipfile.ZipInfo(name)
            entry.create_system = 3
            entry.external_attr = 0o100644 << 16
            out.writestr(entry, raw)
    return stream.getvalue()


def tar(files):
    stream = io.BytesIO()
    with tarfile.open(fileobj=stream, mode='w') as out:
        for name, raw in sorted(files.items()):
            entry = tarfile.TarInfo(name)
            entry.size = len(raw)
            out.addfile(entry, io.BytesIO(raw))
    return gzip.compress(stream.getvalue(), mtime=0)


def ipk(files, identity):
    control = f'Package: {identity}\nVersion: 1.0.0\nArchitecture: all\nMaintainer: AbyssME contributors\nDescription: Offline webOS game\n'
    data = {f'usr/palm/applications/{identity}/{k}': v for k, v in files.items()}
    body = b'!<arch>\n'
    for name, raw in [('debian-binary', b'2.0\n'), ('control.tar.gz', tar({'control': control.encode()})),
                      ('data.tar.gz', tar(data))]:
        body += f'{name+"/":16}{0:<12}{0:<6}{0:<6}{100644:<8}{len(raw):<10}`\n'.encode()
        body += raw + b'\n' * (len(raw) % 2)
    return body


if __name__ == '__main__':
    for name in ['Frog', 'Snake', 'CoralShift', 'Firefly']:
        pew = name in ['Frog', 'Snake']
        slug = 'pew-' + name.lower() if pew else ('coral-shift' if name == 'CoralShift' else 'firefly')
        folder = ROOT / slug
        script = name.lower() + '.py' if pew else 'main.py'
        files = {script: (folder / script).read_bytes(), 'LICENSE': (folder / 'LICENSE').read_bytes()}
        (folder / (name + '.zip')).write_bytes(zipped(files))
