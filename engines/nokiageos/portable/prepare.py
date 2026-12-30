#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline source selection and preparation for the Nokia Communicator runner."""
import argparse
import base64
from hashlib import sha256
from pathlib import Path
import re
import tarfile
if __package__:
    from . import origin, plan
    from .selection import ARM_CO, COMMON, COMMON_FILES, DOS, METADATA, STAMP, check_upstream, clean
else:
    import origin
    import plan
    from selection import ARM_CO, COMMON, COMMON_FILES, DOS, METADATA, STAMP, check_upstream, clean

PINS = origin.PINS

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
LLVM = '97a699bf4812a18fb657c2779f5296a4ab2694d2'


def manifest(filename='sources.sha256'):
    result = {}
    for line in (HERE / filename).read_text('ascii').splitlines():
        digest, path = line.split('  ')
        if not re.fullmatch(r'[0-9a-f]{64}', digest) or path in result or (
                not re.fullmatch(r'[A-Za-z0-9_+./-]+', path) or
                any(p in ('', '.', '..') for p in path.split('/')) or
                path.split('/')[0] not in (*PINS, 'llvm')):
            raise ValueError(f'Invalid source entry {line}')
        result[path] = digest
    return result


def empty(directory):
    if directory.is_symlink() or (directory.exists() and any(directory.iterdir())):
        raise ValueError(f'Use a new or empty directory for {directory}')
    directory.mkdir(parents=True, exist_ok=True)


def store(root, name, data, hashes):
    if sha256(data).hexdigest() != hashes[name]:
        raise ValueError(f'Wrong source digest for {name}')
    path = root / name
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open('xb') as out:
        out.write(data)


def select(archives, output):
    empty(output)
    hashes = manifest()
    changed = manifest('upstream.sha256')
    if set(changed) - set(hashes) != METADATA:
        raise ValueError('Incomplete upstream provenance manifest')
    original = {**hashes, **changed}
    metadata = {}
    seen = set()
    for project, revision in PINS.items():
        entries = origin.tree(project, archives)
        prefix = f'{project}-{revision}/'
        with tarfile.open(archives / (project + '.tar.gz'), mode='r|gz') as source:
            for entry in source:
                if not entry.name.startswith(prefix):
                    continue
                name = project + '/' + entry.name[len(prefix):]
                if name not in original:
                    continue
                if not entry.isfile() or entry.size > 2 ** 21 or name in seen:
                    raise ValueError(f'Unexpected source type or size for {name}')
                seen.add(name)
                data = source.extractfile(entry).read()
                if (sha256(data).hexdigest() != original[name] or
                        entries.get(entry.name[len(prefix):]) != ('100644', origin.git_id('blob', data))):
                    raise ValueError(f'Unexpected upstream object at {name}')
                if name in METADATA:
                    metadata[name] = data
                else:
                    selected = clean(name, data)
                    if (selected != data) != (name in changed):
                        raise ValueError(f'Check source filtering for {name}')
                    store(output, name, selected, hashes)
    if seen != {path for path in original if not path.startswith('llvm/')}:
        raise ValueError('Incomplete upstream archives')
    check_upstream(metadata, hashes)
    print(f'Checked {len(seen)} upstream blobs, including {len(metadata)} audit inputs')
    for name in hashes:
        if name.startswith('llvm/'):
            encoded = archives / (name.split('/')[1] + '.license64')
            store(output, name, base64.b64decode(encoded.read_bytes().strip(), validate=True), hashes)
    verify(output)


def verify(directory):
    if directory.is_symlink() or not directory.is_dir():
        raise ValueError(f'Missing or linked source directory {directory}')
    hashes = manifest()
    if {p for p in hashes if p.startswith(COMMON)} != COMMON_FILES:
        raise ValueError('Unexpected common library inventory')
    changes = manifest('upstream.sha256')
    seen = set()
    for path in directory.rglob('*'):
        name = path.relative_to(directory).as_posix()
        if path.is_symlink():
            raise ValueError(f'Source link {name}')
        if path.is_dir():
            continue
        if name not in hashes or not path.is_file():
            raise ValueError(f'Unexpected or changed source {name}')
        data = path.read_bytes()
        if b'\0' in data or sha256(data).hexdigest() != hashes[name]:
            raise ValueError(f'Unexpected or changed source {name}')
        if name.startswith(DOS) and name not in {DOS + x for x in ('AUTHORS', 'THANKS', 'COPYING')}:
            if (not name.endswith(('.cpp', '.h')) or b'either version 2' not in data[:1200]
                    or b'any later version' not in data[:1200] or b'The DOSBox Team' not in data[:1200]
                    or (name in changes) != data.startswith(STAMP.encode('ascii'))):
                raise ValueError(f'Review DOSBox terms or change marker in {name}')
        seen.add(name)
    if seen != hashes.keys():
        raise ValueError(f'Missing sources {sorted(hashes.keys() - seen)}')
    print(f'Checked {len(seen)} Nokia Communicator source and notice files')


def notice(source):
    parts = [(HERE / 'NOTICE.txt').read_text('utf-8')]
    for name in ['dosbox-svn/AUTHORS', 'dosbox-svn/THANKS', 'dosbox-svn/COPYING']:
        parts.append(name + '\n' + (source / name).read_text('latin-1'))
    for name in manifest():
        if name.startswith('libretro-common/'):
            header = (source / name).read_text('utf-8').split('*/', 1)[0]
            if 'Permission is hereby granted' not in header and 'public domain' not in header:
                raise ValueError(f'Check the license of {name}')
            parts.append(name + '\n' + header + '*/')
        elif name.startswith('llvm/'):
            parts.append(name + '\n' + (source / name).read_text('utf-8'))
    parts.append((ROOT / 'LICENSE').read_text('utf-8'))
    return ('\n\n'.join(parts) + '\n').encode('utf-8')


def replace(path, before, after):
    data = path.read_text('utf-8')
    if data.count(before) != 1:
        raise ValueError(f'Check source change in {path}')
    if not data.startswith(STAMP):
        data = STAMP + data
    path.write_text(data.replace(before, after), encoding='utf-8')


def prepare(source, output):
    verify(source)
    empty(output)
    for name, digest in manifest().items():
        store(output, name, (source / name).read_bytes(), {name: digest})
    dos = output / 'dosbox-svn'
    disk = dos / 'src/ints/bios_disk.cpp'
    # Report a failed transfer to the guest and keep writes inside the mounted geometry.
    for action in ('READ', 'WRITE'):
        seek = f'if (last_action=={action} || bytenum!=current_fpos) fseek(diskimg,bytenum,SEEK_SET);'
        replace(disk, seek, 'if (sectnum >= heads * cylinders * sectors) return 0x04;\n'
                f'\tif ((last_action=={action} || bytenum!=current_fpos) && '
                'fseek(diskimg,bytenum,SEEK_SET)) return 0x04;')
    replace(disk, 'last_action=READ;\n\n\treturn 0x00;', 'last_action=READ;\n\treturn ret==sector_size ? 0 : 4;')
    replace(disk, 'return ((ret>0)?0x00:0x05);', 'return ret==sector_size && fflush(diskimg)==0 ? 0 : 5;')
    # Use the guest's typematic settings and leave an active repeat untouched.
    tick = 'static void KEYBOARD_TickHandler(void) {'
    replace(dos / 'src/hardware/keyboard.cpp', tick, '''// AbyssME 2026-12-30
void GeosResumeRepeat(KBD_KEYS key) {
    if (keyb.repeat.key == KBD_NONE) {
        keyb.repeat.key = key;
        keyb.repeat.wait = keyb.repeat.pause;
    }
}

''' + tick)
    # Keep the nonvolatile lower halves of v8-v15 across AAPCS64 coroutine switches.
    co = output / ARM_CO
    replace(co, 'ptr[0]  = 0;', 'memset(ptr + 22, 0, 8 * sizeof(*ptr));\n   ptr[0]  = 0;')
    for insn, reg in [('stp', 1), ('ldp', 0)]:
        line = f'      "  {insn} x8,  x9,  [x{reg}]\\n"'
        extra = ''.join(f'      "  {insn} d{n}, d{n+1}, [x{reg}, #{176 + 8*(n-8)}]\\n"\n'
                        for n in range(8, 16, 2))
        replace(co, line, extra + line)
    plan.write_plans(output, manifest())
    (output / 'nokiageos-portable.txt').write_bytes(notice(source))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=['select', 'verify', 'prepare', 'urls'])
    parser.add_argument('source', nargs='?', type=Path)
    parser.add_argument('output', nargs='?', type=Path)
    args = parser.parse_args()
    if args.action == 'urls':
        for name, revision in PINS.items():
            print(f'{name}.tar.gz https://codeload.github.com/libretro/{name}/tar.gz/{revision}')
            api = f'https://api.github.com/repos/libretro/{name}/git'
            print(f'{name}.commit.json {api}/commits/{revision}')
            print(f'{name}.tree.json {api}/trees/{revision}?recursive=1')
        for component in ['compiler-rt', 'libcxx', 'libcxxabi', 'libunwind']:
            print(f'{component}.license64 https://android.googlesource.com/toolchain/llvm-project/'
                  f'+/{LLVM}/{component}/LICENSE.TXT?format=TEXT')
    elif args.source is None or (args.action != 'verify' and args.output is None):
        parser.error('Supply a source and, except for verify, a fresh output folder')
    elif args.action == 'select':
        select(args.source, args.output)
    elif args.action == 'verify':
        verify(args.source)
    else:
        prepare(args.source, args.output)


if __name__ == '__main__':
    main()
