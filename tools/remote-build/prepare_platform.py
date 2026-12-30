#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Consolidate the public ARM64 release layers with a newly reviewed board kit, offline."""
import argparse
from contextlib import ExitStack
from hashlib import sha256
from pathlib import Path
import shutil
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


def prepare(directories, boards, target, *, iphone_candidate=None, iphone_credits=None):
    if iphone_credits is not None and iphone_candidate is None:
        raise ValueError('--iphone-credits requires --iphone-candidate')
    if target.exists() or target.is_symlink():
        raise ValueError(f'Use a new destination: {target}')
    paths = archives(directories)
    target.parent.mkdir(parents=True, exist_ok=True)
    with ExitStack() as stack, TemporaryDirectory(dir=target.parent) as temp:
        inputs, sources = layers(paths, boards, stack)
        if iphone_candidate is not None:
            # Only the opt-in path needs the iPhone checks and Python 3.11 Cargo reader.
            # No historical layer can run after this selection.
            import iphone_candidate as iphone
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
    cli.add_argument('--archives', action='append', type=Path, required=True,
                     help='Directory with historical release archives. Repeat to search several directories.')
    cli.add_argument('--boards', type=Path, required=True, help='Directory from engines/boards/kit.py export')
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
                iphone_credits=args.iphone_credits)
    except (OSError, BadZipFile, ValueError, subprocess.CalledProcessError) as error:
        cli.error(str(error))


if __name__ == '__main__':
    main()
