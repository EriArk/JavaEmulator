#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Package the isolated Linux process or verify its exact pre-merge stage."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
ENGINE = ROOT / 'engines/pmb887x/portable'
LOADER = 'ld-linux-aarch64.so.1'
RUNNER = 'qemu-system-arm'
PARENT = 'parent'
LIBS = Path('jniLibs/arm64-v8a')
NOTICES = Path('assets/licenses/pmb887x')
INDEX = NOTICES / 'runtime.tsv'
MAPPING = Path('assets/pmb887x/libraries')
SYSTEM = Path('/usr/lib/aarch64-linux-gnu')
MARKER = b'abyssme_pmb_external_rom_v1'
STICKER = 'b1f629890f5638dc659f81d73248fc51b9cb272abbeec9811a7797424cf6cc0e'
ALLOWED = {
    LOADER, 'libc.so.6', 'libm.so.6', 'libgcc_s.so.1', 'libstdc++.so.6', 'libz.so.1',
    'libglib-2.0.so.0', 'libgmodule-2.0.so.0', 'libgobject-2.0.so.0', 'libgio-2.0.so.0',
    'libpcre2-8.so.0', 'libffi.so.8', 'libfdt.so.1', 'libpixman-1.so.0', 'libgmp.so.10',
    'libmount.so.1', 'libblkid.so.1', 'libselinux.so.1', 'libatomic.so.1',
}


def library(name):
    if name == RUNNER:
        return 'libpmb_portable_run.so'
    if name != PARENT and name not in ALLOWED:
        raise ValueError(f'Unexpected dependency {name}')
    return 'libpmb_portable_' + re.sub('[^a-zA-Z0-9]', '_', name) + '.so'


def mapping(names):
    return ''.join(f'{name}={library(name)}\n' for name in sorted(names) if name != PARENT)


def digest(path):
    with path.open('rb') as stream:
        result = sha256()
        for data in iter(lambda: stream.read(1 << 20), b''):
            result.update(data)
        return result.hexdigest()


def staged_files(folder):
    if folder.is_symlink() or not folder.is_dir():
        raise ValueError(f'Missing or linked stage {folder}')
    result = set()
    for path in folder.rglob('*'):
        if path.is_symlink() or not (path.is_file() or path.is_dir()):
            raise ValueError(f'Unexpected file type {path}')
        if path.is_file():
            result.add(path.relative_to(folder))
    return result


def assets(folder):
    art = ROOT / 'design-concepts/platform-stickers/pmb.webp'
    if art.is_symlink() or digest(art) != STICKER:
        raise ValueError('Check the Siemens S65 sticker and credit')
    expected = set()
    for line in (ENGINE / 'assets.sha256').read_text().splitlines():
        sha, name = line.split('  ')
        path = Path('assets') / name
        if digest(folder / path) != sha:
            raise ValueError(f'Wrong asset or notice {name}')
        expected.add(path)
    return expected


def elf(name, report):
    kind = 'EXEC' if name == PARENT else 'DYN'
    if not (re.search(r'Class:\s+ELF64\b', report)
            and re.search(r'Machine:\s+AArch64\b', report)
            and re.search(r'Type:\s+' + kind + r'\b', report)):
        raise ValueError(f'Wrong ELF type or architecture for {name}')
    loads = [line.split() for line in report.splitlines() if line.lstrip().startswith('LOAD ')]
    if any('W' in ''.join(row[6:-1]) and 'E' in ''.join(row[6:-1]) for row in loads):
        raise ValueError(f'Writable executable segment in {name}')
    align = [int(row[-1], 0) for row in loads]
    if not align or any(a < 16384 or a & (a - 1) for a in align):
        raise ValueError(f'Invalid ARM64 LOAD alignment for {name}')
    if any(tag in report for tag in ('(RPATH)', '(RUNPATH)', '(TEXTREL)')):
        raise ValueError(f'Unexpected library path in {name}')
    needed = set(re.findall(r'\(NEEDED\).*?\[([^\]]+)\]', report))
    if needed - ALLOWED or len(needed) != report.count('(NEEDED)'):
        raise ValueError(f'Unexpected dependencies in {name} {needed - ALLOWED}')
    interp = re.findall(r'Requesting program interpreter: ([^\]]+)\]', report)
    if name == RUNNER and (interp != ['/lib/' + LOADER] or 'libc.so.6' not in needed):
        raise ValueError('Expected the Linux ARM64 QEMU executable')
    if name == PARENT and (needed or interp):
        raise ValueError('Expected a static parent process')
    if name in ALLOWED and f'Library soname: [{name}]' not in report:
        raise ValueError(f'Wrong shared object for {name}')
    return needed


def inspect(name, path, readelf="readelf"):
    report = subprocess.check_output([readelf, '-W', '-h', '-l', '-d', path],
                                     env=dict(os.environ, LC_ALL='C'), text=True)
    if name == RUNNER:
        data = path.read_bytes()
        if MARKER not in data or b'ABYSSME_PMB_ROM_DIR' not in data or b'PMB887X_WAIT_FOR_SERIAL' in data:
            raise ValueError('Missing portable PMB887x loader or private executable')
    return elf(name, report)


def owner(path):
    # The cross build uses Debian multiarch system libraries from the pinned snapshot.
    packages = subprocess.check_output(['dpkg-query', '-S', path.resolve()], text=True).splitlines()
    if len(packages) != 1:
        raise ValueError(f'Ambiguous package for {path}')
    package = packages[0].split(': ', 1)[0]
    if not package.endswith(':arm64'):
        raise ValueError(f'Wrong multiarch package {package}')
    fmt = '${Version}\t${source:Package}\t${source:Version}'
    details = subprocess.check_output(['dpkg-query', '-W', '-f=' + fmt, package], text=True)
    credit = Path('/usr/share/doc') / package.split(':')[0] / 'copyright'
    return package + '\t' + details, credit.read_bytes()


def pack(folder, runner, parent):
    if staged_files(folder) != assets(folder):
        raise ValueError('Start with a fresh, verified asset stage')
    (folder / LIBS).mkdir(parents=True)
    (folder / NOTICES / 'debian').mkdir()
    pending = {RUNNER: runner, PARENT: parent, LOADER: SYSTEM / LOADER}
    records = {}
    while pending:
        name, src = pending.popitem()
        if name in records:
            continue
        target = folder / LIBS / library(name)
        subprocess.run(['aarch64-linux-gnu-strip', '--strip-unneeded', '-o', target, src], check=True)
        for dep in inspect(name, target):
            pending[dep] = SYSTEM / dep
        details = '-\t-\t-\t-\t-'
        if name in ALLOWED:
            metadata, notice = owner(src)
            (folder / NOTICES / 'debian' / (name + '.txt')).write_bytes(notice)
            details = metadata + '\t' + sha256(notice).hexdigest()
        records[name] = f'{name}\t{digest(target)}\t{details}\n'
    (folder / MAPPING).write_text(mapping(records))
    (folder / INDEX).write_text(''.join(records[n] for n in sorted(records)))


def verify(folder, readelf="readelf"):
    found = staged_files(folder)
    expected = assets(folder) | {INDEX, MAPPING}
    graph = {}
    for line in (folder / INDEX).read_text().splitlines():
        name, sha, package, version, source, revision, credit = line.split('\t')
        binary = LIBS / library(name)
        if name in graph or binary in expected or digest(folder / binary) != sha:
            raise ValueError(f'Duplicate or modified library {name}')
        expected.add(binary)
        if name in ALLOWED:
            notice = NOTICES / 'debian' / (name + '.txt')
            if (not re.fullmatch(r'[a-z0-9.+-]+:arm64', package) or not version or not revision
                    or not re.fullmatch(r'[a-z0-9.+-]+', source) or (folder / notice).stat().st_size < 100
                    or digest(folder / notice) != credit):
                raise ValueError(f'Missing runtime provenance for {name}')
            expected.add(notice)
        elif [package, version, source, revision, credit] != ['-'] * 5:
            raise ValueError(f'Unexpected program provenance for {name}')
        graph[name] = inspect(name, folder / binary, readelf)
    if (folder / MAPPING).read_text() != mapping(graph):
        raise ValueError('Unexpected PMB887x runtime mapping')
    reachable = {RUNNER, PARENT, LOADER}
    pending = list(reachable)
    while pending:
        name = pending.pop()
        if name not in graph:
            raise ValueError(f'Missing runtime file {name}')
        pending.extend(graph[name] - reachable)
        reachable.update(graph[name])
    if reachable != set(graph) or found != expected:
        raise ValueError(f'Unexpected PMB887x files {found ^ expected}, libraries {set(graph) ^ reachable}')
    return len(graph), len(found) - len(graph)


def apk_files(folder, readelf='readelf'):
    """Return the verified multi-library closure using the names AGP must publish."""
    verify(folder, readelf)
    return {path.as_posix().replace('jniLibs/', 'lib/', 1): (folder / path).read_bytes()
            for path in staged_files(folder)}


def check_apk(archive, files):
    """The only allowed phone inputs are the exact stage and tracked photograph."""
    selected = f'lib/arm64-v8a/{library(RUNNER)}' in files
    stickers = []
    for item in archive.infolist():
        if item.is_dir():
            continue
        path = item.filename.casefold()
        leaf = path.rsplit('/', 1)[-1]
        if leaf.split('.', 1)[0] == 'sticker_pmb887x':
            stickers.append(item)
        if (selected and item.filename in files and
                (path.startswith(('assets/pmb887x/', 'assets/licenses/pmb887x/')) or
                 leaf.startswith('libpmb_portable_'))):
            continue
        if (path.startswith(('assets/pmb887x/', 'assets/licenses/pmb887x', 'assets/siemens/'))
                or leaf.startswith(('libpmb_', 'libpmb887', 'libqemu-system-arm'))
                or leaf.endswith(('.brom', '.drom', '.prom', '.cfi-otp0', '.cfi-otp1', '.cfi-efa'))
                or re.fullmatch(r'(?:pmb887[56].*|fullflash|flash[0-9]*|dsp[-_].*)\.(?:bin|rom|zip)', leaf)
                or leaf in {'qemu-system-arm', 'ld-linux-aarch64.so.1'}):
            raise ValueError(f'Unexpected Siemens input {item.filename}')
    if not selected and not stickers:
        return
    if (not selected or len(stickers) != 1
            or not re.fullmatch(r'res/drawable[^/]*/sticker_pmb887x\.webp', stickers[0].filename)
            or sha256(archive.read(stickers[0])).hexdigest() != STICKER):
        raise ValueError('Missing, changed or unexpected Siemens sticker')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder', type=Path)
    parser.add_argument('--pack', nargs=2, type=Path, metavar=('QEMU', 'PARENT'))
    args = parser.parse_args()
    if args.pack:
        pack(args.folder, *args.pack)
    binaries, files = verify(args.folder)
    print(f'Checked {binaries} ARM64 binaries and {files} assets')
