"""Stage the MotoMAGX overlay on top of the shared ARM EABI Linux handset image."""
import argparse
import gzip
from pathlib import Path
import subprocess
import tempfile

parser = argparse.ArgumentParser()
for argument in ('sdl', 'community_libs', 'compiler', 'output'):
    parser.add_argument(argument, type=Path)
args = parser.parse_args()
here = Path(__file__).resolve().parent
with tempfile.TemporaryDirectory() as directory:
    stub = Path(directory) / 'bootstrap.so'
    subprocess.run([str(args.compiler.resolve()), '-shared', '-fPIC', '-nostdlib',
                    str(here.parent / 'motoezx/sdl-bootstrap.c'), '-o', str(stub)], check=True)
    bootstrap = stub.read_bytes()
    subprocess.run([str(args.compiler.resolve()), '-O2', str(here / 'threads.c'), '-o', str(stub)], check=True)
    threads = stub.read_bytes()
    subprocess.run([str(args.compiler.resolve()), '-shared', '-fPIC', '-O2',
                    str(here / 'card-paths.c'), '-l:libdl.so.2', '-o', str(stub)], check=True)
    paths = stub.read_bytes()
files = {'lib/libmagxcard.so': (0o100755, paths), 'bin/magx-threads': (0o100755, threads), 'init': (0o100755, (here / 'init').read_bytes()), 'lib': (0o40755, b''),
         'lib/libSDL-1.2.so.0': (0o100755, args.sdl.read_bytes())}
# These vendor libraries appear on SDL games' link lines. Only the application
# lifetime hooks used before SDL initialization are implemented by the bridge.
for name in ('libezxappbase.so.1', 'libqte-mt.so.2', 'libezxpm.so.2', 'liblighting.so.1',
             'libezxtapi-xscale-r.so', 'liblog_util.so', 'libezxsound.so'):
    files['lib/' + name] = (0o100755, bootstrap)
for name in ('libjpeg.so.62', 'libjpeg.so.7', 'libSDL_ttf-2.0.so.0', 'libfreetype.so.6',
             'libmad.so.0', 'libmodplug.so.0', 'libSDL_net-1.2.so.0', 'libSDL_gfx.so.13'):
    files['lib/' + name] = (0o100755, (args.community_libs / name).read_bytes())
files['TRAILER!!!'] = (0, b'')
out = bytearray()
for inode, (name, (mode, data)) in enumerate(files.items(), 1):
    fields = (inode, mode, 0, 0, 1, 0, len(data), 0, 0, 0, 0, len(name) + 1, 0)
    out.extend(b'070701' + b''.join(f'{n:08x}'.encode() for n in fields) + name.encode() + b'\0')
    out.extend(b'\0' * (-len(out) % 4))
    out.extend(data)
    out.extend(b'\0' * (-len(out) % 4))
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_bytes(gzip.compress(out, mtime=0))
