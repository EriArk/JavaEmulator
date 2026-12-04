"""Build the private MotoEZX guest overlay from the pinned OABI inputs in README."""
import argparse
import gzip
import re
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser()
for argument in ('toolchain', 'environment', 'sdl', 'bootstrap', 'qt_placeholder', 'output'):
    parser.add_argument(argument, type=Path)
args = parser.parse_args()
roots = [args.environment, args.toolchain / 'lib', args.toolchain / 'arm-linux/lib']
files = {'libSDL-1.2.so.0': args.sdl, 'libezxappbase.so.1': args.bootstrap,
         'libqte-mt.so.2': args.qt_placeholder}
pending = list(files) + ['ld-linux.so.2', 'libSDL_mixer-1.2.so.0', 'libSDL_image-1.2.so.0',
    'libvorbisidec.so.1', 'libmad.so.0', 'libmikmod.so.2', 'libfreetype.so.6', 'libSDL_ttf-2.0.so.0', 'libSDL_gfx.so.13', 'libstdc++.so.5', 'libz.so.1',
    'libpng12.so.0', 'libpng.so.3', 'libjpeg.so.62', 'libogg.so.0', 'libvorbisfile.so.3']
entries = {'init': Path(__file__).with_name('init').read_bytes()}
while pending:
    name = pending.pop()
    if 'lib/' + name in entries:
        continue
    path = files.get(name) or next((d / name for d in roots if (d / name).is_file()), None)
    if path is None:
        raise SystemExit('Missing guest library ' + name)
    entries['lib/' + name] = path.read_bytes()
    headers = subprocess.check_output(['readelf', '-d', path], text=True)
    pending.extend(re.findall(r'\(NEEDED\).*?\[(.*?)\]', headers))

out = bytearray()
def append(name, mode, data):
    fields = [len(out)+1, mode, 0, 0, 1, 0, len(data), 0, 0, 0, 0, len(name)+1, 0]
    out.extend(b'070701' + b''.join(f'{field:08x}'.encode() for field in fields) + name.encode() + b'\0')
    out.extend(b'\0' * (-len(out) % 4))
    out.extend(data)
    out.extend(b'\0' * (-len(out) % 4))
append('lib', 0o40755, b'')
for name, content in sorted(entries.items()):
    append(name, 0o100755, content)
append('TRAILER!!!', 0, b'')
args.output.write_bytes(gzip.compress(out, mtime=0))
