"""Build the Sailfish ARM hard-float terminal overlay from the listed Debian inputs."""
import gzip
import io
from pathlib import Path
import sys

sysroot, terminal, target = map(Path, sys.argv[1:])
libs = sysroot / 'lib/arm-linux-gnueabihf'
files = {name: None for name in ('lib', 'libhf', 'terminfo', 'terminfo/l')}
files.update({'init': Path(__file__).with_name('init'), 'terminal': terminal,
              'terminfo/l/linux': sysroot/'lib/terminfo/l/linux',
              'lib/ld-linux-armhf.so.3': libs/'ld-linux-armhf.so.3'})
for name in ('libc.so.6', 'libtinfo.so.6', 'libncurses.so.6', 'libgcc_s.so.1'):
    files['libhf/' + name] = libs/name
files['TRAILER!!!'] = None
out = io.BytesIO()
for inode, (name, path) in enumerate(files.items(), 1):
    data = path.read_bytes() if path else b''
    mode = 0o100755 if path else 0o40755
    fields = (inode, mode, 0, 0, 1, 0, len(data), 0, 0, 0, 0, len(name) + 1, 0)
    out.write(b'070701' + b''.join(f'{v:08x}'.encode() for v in fields) + name.encode() + b'\0')
    out.write(b'\0' * (-out.tell() % 4))
    out.write(data)
    out.write(b'\0' * (-out.tell() % 4))
target.write_bytes(gzip.compress(out.getvalue(), mtime=0))
