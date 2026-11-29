"""Build the ARMv7 Linux handset boot overlay from local upstream packages."""
import gzip
import io
from pathlib import Path
import re
import subprocess
import sys
import tarfile

kernel, sysroot, sdl, output = map(Path, sys.argv[1:])
output.mkdir(parents=True, exist_ok=True)
files = {}
def add(name, data, mode=0o100755):
    parent = Path(name).parent
    if parent != Path('.') and str(parent) not in files:
        add(str(parent), b'', 0o40755)
    files[name] = mode, data

with tarfile.open(kernel, ignore_zeros=True) as apk:
    members = {m.name:m for m in apk if m.isfile()}
    (output/'phone-kernel').write_bytes(apk.extractfile(members['boot/vmlinuz-virt']).read())
    depfile = next(n for n in members if n.endswith('/modules.dep'))
    base = depfile.rsplit('/',1)[0]+'/'
    deps = dict(line.split(':',1) for line in apk.extractfile(members[depfile]).read().decode().splitlines())
    ordered = []
    def module(n):
        if n not in ordered:
            for dep in deps[n].split():
                module(dep)
            ordered.append(n)
    for name in ('virtio_blk', 'crc32c_generic', 'ext4', 'overlay'):
        module(next(n for n in deps if n.endswith('/'+name+'.ko.gz')))
    for i,n in enumerate(ordered):
        add(f'modules/{i:02}-{Path(n).stem}', gzip.decompress(apk.extractfile(members[base+n]).read()))
add('init', Path(__file__).with_name('init').read_bytes())
# Resolve exactly the ELF closure used by these SDK generations' software SDL clients.
paths = [sysroot/p for p in ('lib/arm-linux-gnueabi','usr/lib/arm-linux-gnueabi','usr/lib','lib')]
todo = ['ld-linux.so.3','libSDL-1.2.so.0','libSDL_image-1.2.so.0','libSDL_mixer-1.2.so.0','libstdc++.so.6']
while todo:
    name = todo.pop()
    if 'lib/'+name in files:
        continue
    src = sdl if name == 'libSDL-1.2.so.0' else next((p/name for p in paths if (p/name).is_file()), None)
    if src is None: raise SystemExit('Missing guest library: '+name)
    add('lib/'+name,src.read_bytes())
    todo.extend(re.findall(r'\(NEEDED\).*?\[(.*?)\]',subprocess.check_output(['readelf','-d',src],text=True)))
add('TRAILER!!!',b'',0)
out = io.BytesIO()
for index,(name,(mode,contents)) in enumerate(files.items(),1):
    fields = (index,mode,0,0,1,0,len(contents),0,0,0,0,len(name.encode())+1,0)
    out.write(b'070701'+b''.join(f'{v:08x}'.encode() for v in fields)+name.encode()+b'\0')
    out.write(b'\0'*(-out.tell()%4));out.write(contents);out.write(b'\0'*(-out.tell()%4))
(output/'phones.img').write_bytes(gzip.compress(out.getvalue(),mtime=0))
