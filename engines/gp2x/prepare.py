"""Stage the optional private GP2X host from a Linux guest and an Alpine ARM64 QEMU tree."""
import gzip
from pathlib import Path
import re
import shutil
import stat
import subprocess
import sys

engine = Path(__file__).resolve().parent
project = engine.parents[1]
cache = Path(sys.argv[1]).resolve()
kernel = cache / 'linux-6.1.193'
assets = project / 'build/gp2x/assets/gp2x'
libs = project / 'build/gp2x/jniLibs/arm64-v8a'
for path in (assets, libs):
    path.mkdir(parents=True, exist_ok=True)
shutil.copyfile(kernel / 'arch/arm/boot/zImage', assets / 'kernel')
shutil.copyfile(kernel / 'arch/arm/boot/dts/versatile-pb.dtb', assets / 'board.dtb')
shutil.copyfile(cache / 'card.qcow2', assets / 'card.qcow2')

# The APK installer extracts uniquely named arm64 executables. The private loader maps
# their original SONAMEs through this list without colliding with other Android cores.
machine = cache / 'machine'
todo = ['ld-musl-aarch64.so.1', 'qemu-system-arm']
names = {}
while todo:
    name = todo.pop()
    if name in names:
        continue
    src = (machine / name).resolve(strict=True)
    dest = 'libgp2x_' + re.sub(r'[^a-zA-Z0-9_]', '_', src.name) + '.so'
    names[name] = dest
    shutil.copyfile(src, libs / dest)
    dynamic = subprocess.check_output(['readelf', '-d', src], text=True)
    todo.extend(re.findall(r'\(NEEDED\).*?\[(.*?)\]', dynamic))
(assets / 'libraries').write_text(''.join(f'{name}={dest}\n' for name,dest in sorted(names.items())))

# Linux accepts another newc archive after this initial ramdisk. The Android host
# appends the installed package and entry point when it starts a session.
out = bytearray()
def entry(name, mode, data=b'', major=0, minor=0):
    fields = [len(out)+1, mode, 0, 0, 1, 0, len(data), 0, 0, major, minor, len(name)+1, 0]
    out.extend(b'070701' + b''.join(f'{n:08x}'.encode() for n in fields) + name.encode() + b'\0')
    out.extend(b'\0' * (-len(out) % 4))
    out.extend(data)
    out.extend(b'\0' * (-len(out) % 4))
for name in ['dev', 'proc', 'sys', 'bin', 'tmp', 'root']:
    entry(name, stat.S_IFDIR | 0o755)
entry('dev/console', stat.S_IFCHR | 0o600, major=5, minor=1)
for name, path in [('init', engine/'guest/init'), ('bin/busybox', cache/'guest-tools/bin/busybox'), ('display', cache/'display')]:
    entry(name, stat.S_IFREG | 0o755, path.read_bytes())
entry('TRAILER!!!', 0)
(assets/'boot.img').write_bytes(gzip.compress(out, mtime=0))
