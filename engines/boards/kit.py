#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Assemble and check the ESPboy and Thumby portions of an ARM64 platform kit."""
import argparse
from hashlib import sha256
from pathlib import Path
from stat import S_ISLNK
import sys
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from zipfile import BadZipFile, ZIP_DEFLATED, ZipFile, ZipInfo

import runtime
import support

sys.path.insert(0, str(runtime.ROOT / 'engines'))
from thumby import prepare as original

# Only companions here. Native modules and RP2040js use their own review pins.
COMPANIONS = {
    'espboy': '09f634f5d825e727616535dcdcf75e3de0f8fc466b5d65c6b06e75079bbbaca8',
    'thumby-color': 'b440d41343fdc2c2ced7bb6780bf66cfdcfae11138f0bef4b29fbcb3ad1eab54',
    'thumby': '646c220b0758a2a6603999482ff52eef34135a70adf1f7eeb59bfe33a9d4e29e',
    'rp2040-boot': '2c38039c6d7b86e22f66902dfc205294a68a66558a12622ff0f22070b342ce78',
}
PICOSYSTEM = '424025ac8f22c269e77ce60465360df5fa4ae728a2bc49711232c68fd380d750'
GPL = 'assets/licenses/GPL-3.0.txt'
INPUT_ROOTS = tuple(f'build/{name}/' for name in COMPANIONS)
SOURCE_ROOTS = ('boards/', 'board-support/', 'thumby-editor/')
PACKAGED = {
    'espboy': ('espboy/', 'licenses/espboy-', 'boards/esp/'),
    'thumby-color': ('color/', 'licenses/color-', 'licenses/thumby-color-', 'boards/pico/'),
    'thumby': ('thumby/', 'licenses/thumby-'),
    'rp2040-boot': ('rp2040/',),
}


def check_paths(path, roots, *, excluded=()):
    # The extractor and the verifier must see the same files. Reject aliases
    # before matching prefixes, including paths which cross into a board root.
    seen = set()
    files = set()
    directories = set()
    with ZipFile(path) as archive:
        for entry in archive.infolist():
            name = entry.filename
            if ('\\' in name or '\0' in entry.orig_filename or
                    any(part in ('', '.', '..') for part in name.removesuffix('/').split('/'))):
                raise ValueError(f'Unsafe archive path {name}')
            key = name.casefold()
            # Both ZIPs can also contain other platforms. Reject only board
            # trees that belong in the other ZIP or the local build cache.
            if key.startswith(excluded):
                raise ValueError(f'Unexpected board directory in {path}: {name}')
            stem = key.removesuffix('/')
            # An entry named "boards" also affects "boards/esp/". Check
            # parent paths without folding unrelated Android resource names.
            parent = any(root.startswith(stem + '/') for root in roots)
            if not key.startswith(roots) and not parent:
                continue
            if ((not name.startswith(roots) and not (parent and name == key))
                    or stem in seen or S_ISLNK(entry.external_attr >> 16)):
                raise ValueError(f'Duplicate or linked archive entry {name}')
            seen.add(stem)
            (directories if entry.is_dir() else files).add(stem)
            parts = stem.split('/')
            directories.update('/'.join(parts[:i]) for i in range(1, len(parts)))
    conflicts = directories & files
    if conflicts:
        raise ValueError(f'Archive path used as both file and directory {min(conflicts)}')


def check_module(module, files, apk=False):
    pending = files.copy()
    if module == 'thumby':
        original.verify_runtime({k: pending.pop(k) for k in files if original.selected(k)})
    if module == 'rp2040-boot' and not apk:
        # The separately staged PicoSystem guest is not part of the public APK.
        other = pending.pop('rp2040/guest.rom', None)
        if other is not None and sha256(other).hexdigest() != PICOSYSTEM:
            raise ValueError('Unexpected PicoSystem guest')
    for board, owner in runtime.MODULES.items():
        if module == owner:
            prefix = f'boards/{board}/'
            runtime.validate_payload(board, {k[len(prefix):]: pending.pop(k) for k in files
                                             if k.startswith(prefix)})
    if runtime.digest(pending) != COMPANIONS[module]:
        raise ValueError(f'{module}: missing, changed or unexpected companion assets or notices')


def gpl_text():
    data = (runtime.ROOT / 'app/src/main' / GPL).read_bytes()
    if not data or data != (runtime.ROOT / 'LICENSE').read_bytes():
        raise ValueError('Packaged GPL text differs from the project license')
    return data


def host_assets():
    # Android merges these source directories with the generated assets.
    # Comparing the archive with an unchecked checkout could accept a cached
    # editor build or a missing notice on both sides of the comparison.
    hosts = {
        'thumby': (original.HOST, {
            'thumby/index.html', 'thumby/runtime.js', 'licenses/thumby-art.txt',
            'licenses/thumby-runtime.txt', 'licenses/thumby-re15.txt'}),
        'espboy': (runtime.ROOT / 'engines/espboy/assets', {
            'espboy/index.html', 'espboy/display.js', 'espboy/player.js', 'licenses/espboy-art.txt'}),
        'thumby-color': (runtime.ROOT / 'engines/thumby/color/assets', {
            'color/index.html', 'color/guest-fs.js', 'color/screen.js', 'color/worker.js',
            'licenses/thumby-color-art.txt'}),
    }
    result = {}
    for module, (root, expected) in hosts.items():
        files = {}
        for path in root.rglob('*'):
            name = path.relative_to(root).as_posix()
            if path.is_symlink() or (not path.is_dir() and name not in expected):
                raise ValueError(f'{module}: unexpected host asset {name}')
            if path.is_file() and path.stat().st_size:
                files[name] = path.read_bytes()
        if missing := expected - files.keys():
            raise ValueError(f'{module}: missing or empty host asset {min(missing)}')
        result[module] = files
    return result


def check_apk(path, *, picosystem=False):
    hosts = host_assets()
    check_paths(path, tuple('assets/' + root for group in PACKAGED.values() for root in group)
                + ('assets/boards/', 'assets/webgames/', 'assets/licenses/'))
    with ZipFile(path) as archive:
        if GPL not in archive.namelist() or archive.read(GPL) != gpl_text():
            raise ValueError(f'{path}: missing or changed {GPL}')
    runtime.verify(SimpleNamespace(board=None, apk=path, inputs=None, sources=None))
    original.verify(path)
    groups = {name: {} for name in PACKAGED}
    prefixes = tuple(p for group in PACKAGED.values() for p in group)
    for name, data in original.read(path, 'assets/', lambda k: k.startswith(prefixes)).items():
        owner = next(m for m, p in PACKAGED.items() if name.startswith(p))
        groups[owner][name] = data
    for module, host in hosts.items():
        for name, data in host.items():
            if groups[module].pop(name, None) != data:
                raise ValueError(f'{path}: missing or stale {name}')
    if picosystem:
        # Only an explicitly combined debug package may add this third RP2040 file.
        guest = groups['rp2040-boot'].pop('rp2040/guest.rom', None)
        if not guest or sha256(guest).hexdigest() != PICOSYSTEM:
            raise ValueError('Missing or changed PicoSystem guest in joint package')
    for module, files in groups.items():
        check_module(module, files, apk=True)


def check_inputs(path=None):
    """Read the full generated asset roots, including files ignored by an Android Sync task."""
    runtime.common_scripts()
    host_assets()
    if path:
        check_paths(path, INPUT_ROOTS, excluded=SOURCE_ROOTS + ('build/boards/',))
    inputs = {}
    for module in COMPANIONS:
        prefix = f'build/{module}/assets/'
        if path:
            entries = runtime.read_zip(path, f'build/{module}/')
            if any(not name.startswith('assets/') for name in entries):
                raise ValueError(f'Unexpected input outside {prefix}')
            files = {name[7:]: data for name, data in entries.items()}
        else:
            files = runtime.read_tree(runtime.BUILD / module / 'assets')
        check_module(module, files)
        inputs.update({prefix + name: data for name, data in files.items()})
    return inputs


def check_sources(path=None):
    sources = {}
    if path:
        check_paths(path, SOURCE_ROOTS, excluded=INPUT_ROOTS + ('build/boards/',))
    for board in runtime.MODULES:
        prefix = f'boards/{board}/'
        files = runtime.read_zip(path, prefix) if path else runtime.read_tree(runtime.SOURCES / board)
        runtime.validate_sources(board, files)
        sources.update({prefix + name: data for name, data in files.items()})
    for group in support.REVISIONS:
        prefix = f'board-support/{group}/'
        files = (runtime.read_zip(path, prefix) if path else
                 runtime.read_tree(runtime.BUILD / 'boards/support' / group))
        support.validate(group, files)
        sources.update({prefix + name: data for name, data in files.items()})
    editor = path or runtime.BUILD / 'thumby/sources/thumby-editor'
    original.verify_sources(editor)
    prefix = 'thumby-editor/'
    files = original.read(editor, prefix if path else '')
    sources.update({prefix + name: data for name, data in files.items()})
    # Keep the pinned TinyCircuits tree pristine. Ship the scheduler's
    # additional terms alongside it, including in the standalone source ZIP.
    notice = 'board-support/' + runtime.TIMEOUT_NOTICE
    sources[notice] = runtime.common_scripts()[runtime.TIMEOUT_NOTICE]
    if path:
        with ZipFile(path) as archive:
            if notice not in archive.namelist() or archive.read(notice) != sources[notice]:
                raise ValueError(f'Missing or changed {notice}')
            for name in archive.namelist():
                if (not name.endswith('/') and name.startswith(('boards/', 'board-support/'))
                        and name not in sources):
                    raise ValueError(f'Unexpected board source {name}')
    return sources


def write_zip(path, files):
    with ZipFile(path, 'x') as archive:
        for name, data in sorted(files.items()):
            entry = ZipInfo(name)
            entry.create_system = 3
            entry.external_attr = 0o100644 << 16
            archive.writestr(entry, data, compress_type=ZIP_DEFLATED, compresslevel=9)


def export(dest):
    inputs = check_inputs()
    sources = check_sources()
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists():
        raise ValueError(f'Use a new output directory: {dest}')
    with TemporaryDirectory(dir=dest.parent) as temp:
        work = Path(temp) / 'kit'
        work.mkdir()
        for kind, files, check in [('inputs', inputs, check_inputs), ('sources', sources, check_sources)]:
            path = work / f'board-{kind}.zip'
            write_zip(path, files)
            if check(path) != files:
                raise ValueError(f'Archive round trip failed for {path}')
            print(f'{sha256(path.read_bytes()).hexdigest()}  {path.name} ({len(files)} files)')
        work.rename(dest)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    sub = cli.add_subparsers(dest='command', required=True)
    sub.add_parser('export').add_argument('dest', type=Path)
    verify = sub.add_parser('verify')
    verify.add_argument('--apk', type=Path)
    verify.add_argument('--picosystem', action='store_true')
    verify.add_argument('--inputs', type=Path)
    verify.add_argument('--sources', type=Path)
    args = cli.parse_args()
    try:
        if args.command == 'export':
            export(args.dest)
            return
        if bool(args.inputs) != bool(args.sources):
            cli.error('Supply both --inputs and --sources')
        if args.apk:
            check_apk(args.apk, picosystem=args.picosystem)
        if args.inputs:
            check_inputs(args.inputs)
            check_sources(args.sources)
        elif not args.apk:
            check_inputs()
        print('Verified ESPboy and both Thumby runtime sets and notices')
    except (ValueError, OSError, BadZipFile) as exc:
        cli.error(str(exc))


if __name__ == '__main__':
    main()
