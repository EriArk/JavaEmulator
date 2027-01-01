#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a public ARM64 platform pair from release layers or a pinned iPhone rebuild base."""
import argparse
from contextlib import ExitStack
from hashlib import sha256
from pathlib import Path
import shutil
import stat
import subprocess
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZIP_DEFLATED, ZIP_STORED, ZipFile, ZipInfo

import restore_platform as platform
from restore_platform import kit

LOCK = Path(__file__).with_name('platform-archives.sha256')
BOARD_ROOTS = tuple('build/' + name + '/' for name in kit.COMPANIONS)
PICO_ROOT = 'engines/picopad/assets/'
# The selected board sources already provide these old Color distributions.
OLD_COLOR = ('FastNoiseLite-', 'bm8563-', 'cglm-', 'micropython-', 'tiny-game-engine-')
EXEN = 'lib/arm64-v8a/libabyssexen.so'
EXEN_INPUT = 'build/exen/jniLibs/' + EXEN.removeprefix('lib/')
EXEN_SHA256 = 'c490fb5dfa1a490e18441ef9dfe3a99a8f2bfaa8808baa94024d87eb27f43c80'


def archives(directories):
    """Read the release layers in the order recorded by the maintainer."""
    result = []
    seen = set()
    for line in LOCK.read_text().splitlines():
        digest, name = line.split()
        if name.casefold() in seen or Path(name).name != name or '\\' in name:
            raise ValueError(f'Duplicate or unsafe archive pin {name}')
        seen.add(name.casefold())
        files = [d / name for d in directories if (d / name).is_file()]
        if len(files) != 1:
            raise ValueError(f'Provide exactly one {name}')
        platform.check_pin(files[0], digest)
        result.append(files[0])
    return result


def layers(paths, boards, stack):
    # Preserve complete archives for unrelated platforms, including their
    # original filenames and checksums. GNEX has sources and inputs together.
    inputs = {}
    sources = {}
    for path in paths:
        name = path.name
        if name == 'AbyssME-1.0.0-rc.11.apk':
            # The Beta 2 layer predates the ExEn audio fix. Use just the
            # public library from the pinned package, never its other assets.
            kit.check_paths(path, ('lib/',))
            with ZipFile(path) as apk:
                if EXEN not in apk.namelist() or EXEN_INPUT not in inputs:
                    raise ValueError('Missing ExEn input or reference library')
                current = apk.read(EXEN)
            if sha256(current).hexdigest() != EXEN_SHA256:
                raise ValueError('Unexpected ExEn reference library')
            inputs[EXEN_INPUT] = current
            continue
        gnex = name.endswith('-gnex.zip')
        source = name.endswith('-sources.zip')
        if source and name != 'AbyssME-0.9.0-beta.2-platform-sources.zip':
            sources['supplements/' + name] = path
            continue
        kit.check_paths(path, ('',))
        archive = stack.enter_context(ZipFile(path))
        destinations = set()
        for entry in archive.infolist():
            key = entry.filename
            if entry.is_dir():
                continue
            if source or gnex and not key.startswith('build/'):
                if not source or not key.startswith(OLD_COLOR):
                    sources['supplements/' + path.stem + '/' + key] = (archive, entry)
                continue
            if key.startswith(BOARD_ROOTS):
                continue
            if key.startswith(PICO_ROOT):
                key = 'build/picopad/assets/' + key[len(PICO_ROOT):]
            if not key.startswith('build/'):
                raise ValueError(f'Unexpected {name} path {key}')
            if key.casefold() in destinations:
                raise ValueError(f'Duplicate destination in {name}: {key}')
            destinations.add(key.casefold())
            # Only pinned release archives participate in overlay order.
            inputs[key] = (archive, entry)

    # Select verified members only, even if supplied a full distribution.
    inputs.update(kit.check_inputs(boards / 'board-inputs.zip'))
    sources.update(kit.check_sources(boards / 'board-sources.zip'))
    return inputs, sources


def premerged_pair(stack, directory, inputs_sha256, sources_sha256):
    """Keep both pinned ZIPs open for the selector and the streaming writers."""
    data = Path(directory) / 'platform-inputs.zip'
    code = Path(directory) / 'platform-sources.zip'
    for path, pin in ((data, inputs_sha256), (code, sources_sha256)):
        if path.is_symlink() or not path.is_file():
            raise ValueError(f'Expected a regular platform archive: {path}')
        platform.check_pin(path, pin)

    def members(path):
        # Check the full namespace before a dict can hide a duplicate or case alias.
        kit.check_paths(path, ('',))
        archive = stack.enter_context(ZipFile(path))
        files = {}
        for entry in archive.infolist():
            if (entry.is_dir() or ':' in entry.filename or
                    stat.S_IFMT(entry.external_attr >> 16) not in (0, stat.S_IFREG)):
                raise ValueError(f'Unexpected platform member in {path.name}: {entry.filename}')
            files[entry.filename] = (archive, entry)
        if path == data:
            platform.check_inputs(archive)
        return files

    return members(data), members(code)


def write(path, files):
    with ZipFile(path, 'x') as out:
        for name, value in sorted(files.items()):
            member = ZipInfo(name)
            member.create_system = 3
            member.external_attr = 0o100644 << 16
            if isinstance(value, bytes):
                out.writestr(member, value, compress_type=ZIP_DEFLATED, compresslevel=9)
                continue
            member.compress_type = ZIP_STORED if name.endswith(('.zip', '.gz', '.xz', '.jar')) else ZIP_DEFLATED
            stream = value.open('rb') if isinstance(value, Path) else value[0].open(value[1])
            with stream as src, out.open(member, 'w') as dest:
                shutil.copyfileobj(src, dest, 1024 * 1024)
    kit.check_paths(path, ('',))
    with path.open('rb') as stream:
        digest = sha256()
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return f'{digest.hexdigest()}  {path.name}'


def prepare(directories, boards, target, *, iphone_candidate=None, iphone_credits=None, premerged=None):
    if iphone_credits is not None and iphone_candidate is None:
        raise ValueError('--iphone-credits requires --iphone-candidate')
    if target.exists() or target.is_symlink():
        raise ValueError(f'Use a new destination: {target}')
    with ExitStack() as stack:
        if premerged is None:
            if not directories or boards is None:
                raise ValueError('Provide --archives and --boards together')
            inputs, sources = layers(archives(directories), boards, stack)
        else:
            if directories or boards is not None:
                raise ValueError('--premerged cannot be combined with --archives or --boards')
            if iphone_candidate is None:
                raise ValueError('--premerged requires --iphone-candidate')
            inputs, sources = premerged_pair(stack, *premerged)
        target.parent.mkdir(parents=True, exist_ok=True)
        temp = stack.enter_context(TemporaryDirectory(dir=target.parent))
        if iphone_candidate is not None:
            # Only the opt-in path needs the iPhone checks and Python 3.11 Cargo reader.
            # No historical layer can run after this selection.
            import iphone_candidate as iphone
            if premerged is not None and any((name.casefold() + '/').startswith(iphone.PREFIX) for name in sources):
                raise ValueError('Premerged pair already contains the iPhone 16 KiB supplement')
            review = iphone.select(inputs, sources, Path(temp) / 'iphone', *iphone_candidate,
                                   credit_bundle=iphone_credits)
        work = Path(temp) / 'pair'
        work.mkdir()
        data = work / 'platform-inputs.zip'
        code = work / 'platform-sources.zip'
        sums = [write(data, inputs)]
        with ZipFile(data) as archive:
            platform.check_inputs(archive)
        kit.check_inputs(data)
        if iphone_candidate is not None:
            source_pins = iphone.record(review, sources, data, sums[0].split()[0])
        sums.append(write(code, sources))
        kit.check_sources(code)
        if iphone_candidate is not None:
            iphone.verify(code, source_pins)
        (work / 'SHA256SUMS').write_bytes(('\n'.join(sums) + '\n').encode())
        work.rename(target)
    print(f'Prepared {len(inputs)} platform inputs and {len(sources)} source entries.')
    print(*sums, sep='\n')


def main(argv=None):
    cli = argparse.ArgumentParser(description=__doc__)
    base = cli.add_mutually_exclusive_group(required=True)
    base.add_argument('--archives', action='append', type=Path,
                      help='Directory with historical release archives. Repeat to search several directories.')
    base.add_argument('--premerged', nargs=3, metavar=('DIR', 'INPUTS_SHA256', 'SOURCES_SHA256'),
                      help='Use a reviewed platform pair for --iphone-candidate without reloading layers')
    cli.add_argument('--boards', type=Path, help='Directory from engines/boards/kit.py export (with --archives)')
    cli.add_argument('--iphone-candidate', type=Path, nargs=4,
                     metavar=('STAGE', 'CHECKOUT', 'BOOST_ZIP', 'CARGO_ARCHIVES'),
                     help='Select a separate offline.py build/iphone tree and its verified build sources')
    cli.add_argument('--iphone-credits', type=Path, metavar='BUNDLE',
                     help='Include the two-file SDL/OpenAL bundle and derive three GL notices '
                          'from the locked Cargo archives supplied to --iphone-candidate')
    cli.add_argument('output', type=Path)
    args = cli.parse_args(argv)
    try:
        prepare(args.archives, args.boards, args.output, iphone_candidate=args.iphone_candidate,
                iphone_credits=args.iphone_credits, premerged=args.premerged)
    except (OSError, BadZipFile, ValueError, subprocess.CalledProcessError) as error:
        cli.error(str(error))


if __name__ == '__main__':
    main()
