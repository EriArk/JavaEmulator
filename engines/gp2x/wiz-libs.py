"""Create a guest-only initramfs with the matching ARM runtime for the GPH handheld."""
import gzip
from pathlib import Path
import re
import stat
import subprocess
import sys

# Retain the original Wiz invocation for existing private build scripts.
caanoo = sys.argv[1] == '--caanoo'
output = Path(sys.argv[2])
if caanoo:
    platform = 'caanoo'
    root = Path(sys.argv[3])
    firmware_lib = root / 'lib'
    roots = [firmware_lib, root / 'usr/lib']
    loader, jpeg = 'ld-linux.so.3', 'libjpeg.so.7'
else:
    platform = 'wiz'
    sdk = Path(sys.argv[1])
    firmware_lib = Path(sys.argv[3])
    roots = [sdk / 'DGE/lib/target', sdk / 'lib/target',
             sdk / 'tools/gcc-4.0.2-glibc-2.3.6/arm-linux/arm-linux/lib', firmware_lib]
    loader, jpeg = 'ld-linux.so.2', 'libjpeg.so.62'
pending = [loader, 'libSDL-1.2.so.0', 'libSDL_mixer-1.2.so.0', 'libSDL_image-1.2.so.0',
           'libSDL_ttf-2.0.so.0', 'libz.so.1', 'libstdc++.so.6', 'libgcc_s.so.1', 'libnss_files.so.2',
           'libpng12.so.0', 'libpng.so.3', jpeg, 'libmad.so.0', 'libogg.so.0', 'libvorbisidec.so.1']
archive = bytearray()

def entry(name, mode, data):
    fields = [len(archive)+1, mode, 0, 0, 1, 0, len(data), 0, 0, 0, 0, len(name)+1, 0]
    archive.extend(b'070701' + b''.join(f'{value:08x}'.encode() for value in fields) + name.encode() + b'\0')
    archive.extend(b'\0' * (-len(archive) % 4))
    archive.extend(data)
    archive.extend(b'\0' * (-len(archive) % 4))

entry('lib', stat.S_IFDIR | 0o755, b'')
seen = set()
while pending:
    name = pending.pop()
    if name in seen:
        continue
    path = next((root / name for root in roots if (root / name).is_file()), None)
    if not path:
        raise SystemExit(f'{platform} dependency missing: {name}')
    deps = subprocess.check_output(['readelf', '-d', path], text=True)
    pending.extend(re.findall(r'\(NEEDED\).*?\[(.*?)\]', deps))
    entry('lib/' + name, stat.S_IFREG | 0o755, path.read_bytes())
    seen.add(name)
entry('lib/ts', stat.S_IFDIR | 0o755, b'')
entry('lib/ts/input.so', stat.S_IFREG | 0o755, (firmware_lib / 'ts/input.so').read_bytes())
entry(platform, stat.S_IFREG | 0o444, b'')
entry('TRAILER!!!', 0, b'')
output.write_bytes(gzip.compress(archive, mtime=0))
