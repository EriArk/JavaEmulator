#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Stage or verify the offline joint ARM64 source supplement. No builder inputs or Git export."""
import argparse
from contextlib import ExitStack
from hashlib import sha256
import os
from pathlib import Path
import re
import stat
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'remote-build'))
import prepare_platform
from portable_kit import cores, kit
from restore_platform import check_pin

PLATFORM = ('platform-sources.zip', 'fb5bcad91a9b56f749a8d4928dfadd37a11ce2da15458539e59a06096b95c546', 1767)
PORTABLE = ('portable-sources.zip', '580755369a8b54ad0a7ed74803484f2f222740852c2cdd745810a14864565fc5', 1636)
BETA2 = 'supplements/AbyssME-0.9.0-beta.2-platform-sources/'
OLD_VM = BETA2 + 'exen-vm.tar.gz'
OLD_SHA256 = '3b74ebe5b69a88b5ade480ddc7936fb4def9511032ea30d332a663b5de318e26'
# Only this touchHLE Cargo.lock entry needs '+' in the optional 16 KiB supplement.
# The current platform archive predates it. Keep the lock checksum independent of the ZIP.
IPHONE_WASI = 'supplements/iphone-16k/cargo/wasi-0.11.1+wasi-snapshot-preview1.crate'
IPHONE_WASI_SHA256 = 'ccf3ec651a847eb01de73ccad15eb7d99f80485de043efb2f370cd654f4ea44b'
CORRECTION = 'JOINT-SOURCES.txt'
DEVICE_NAME = re.compile(r'con|nul|prn|aux|com[1-9]|lpt[1-9]', re.I)


def correction(revision):
    if not re.fullmatch('[0-9a-f]{40}', revision) or revision == '0' * 40:
        raise ValueError('Supply the full selected AbyssME Git revision')
    return f"""AbyssME joint ARM64 source supplement

Selected AbyssME Git revision {revision}

ExEn correction for the joint selection only
The Handyplay instructions in the historical file
{BETA2}README.txt
do not apply to this selection. The original README and component notices
are preserved. The old public build still needs its original sources.

For the independent ExEn player use the separate AbyssME Git sources at
the revision above. See engines/exen/portable/ (including notice.txt and
build-android.sh), engines/exen/host/, engines/exen/bridge/ and LICENSE.
The independent implementation is GPL-3.0-only. Third-party terms are unchanged.

Input archives and SHA-256
{PLATFORM[0]}  {PLATFORM[1]}  ({PLATFORM[2]} files)
{PORTABLE[0]}  {PORTABLE[1]}  ({PORTABLE[2]} files)

Sole omission from the platform sources
{OLD_VM}
SHA-256 {OLD_SHA256}

Retained {PLATFORM[2] - 1} platform files and {PORTABLE[2]} portable files
at their original paths. This note is the only addition.

This supplement does not include the Git checkout or the complete Symbian
source bundle. The selected revision is supplied by the maintainer.
Source completeness and permission to distribute require separate review.
""".encode('ascii')


def digest(stream):
    result = sha256()
    for block in iter(lambda: stream.read(1024 * 1024), b''):
        result.update(block)
    return result.hexdigest()


def member_digest(archive, entry):
    with archive.open(entry) as stream:
        checksum = digest(stream)
    if entry.filename == IPHONE_WASI and checksum != IPHONE_WASI_SHA256:
        raise ValueError(f'Wrong Cargo.lock SHA-256 for {entry.filename}')
    return checksum


def regular(path):
    info = path.lstat()
    if not stat.S_ISREG(info.st_mode):
        raise ValueError(f'Expected a regular file: {path}')
    return info.st_dev, info.st_ino, info.st_size, info.st_mtime_ns, info.st_ctime_ns


def check_entries(path, archive):
    # Apply the board kit's duplicate, alias and file/directory checks to all roots.
    kit.check_paths(path, ('',))
    for entry in archive.infolist():
        name = entry.filename
        if (entry.is_dir() or not stat.S_ISREG(entry.external_attr >> 16)
                or entry.external_attr & 0x18 or entry.flag_bits & 1
                or entry.orig_filename != name
                or (name != IPHONE_WASI and not re.fullmatch(r'[a-zA-Z0-9_./-]+', name))
                or any(part.endswith('.') or DEVICE_NAME.fullmatch(part.split('.')[0]) for part in name.split('/'))):
            raise ValueError(f'Unsafe or non-regular ZIP member: {name!r}')


def check_layout(path, archive, pin):
    name, _, count = pin
    check_entries(path, archive)
    names = archive.namelist()
    if len(names) != count:
        raise ValueError(f'Expected {count} entries in {name}')
    roots = (*kit.SOURCE_ROOTS, 'supplements/') if pin == PLATFORM else ('portable/',)
    for key in names:
        leaf = key.rsplit('/', 1)[-1].lower()
        if (not key.startswith(roots) or leaf in ('platform-inputs.zip', 'portable-kit.zip')
                or leaf.endswith(('.apk', '.so', '.dex', '.rom', '.uf2'))):
            raise ValueError(f'Unexpected source path in {name}: {key}')
    if pin == PLATFORM and (OLD_VM not in names or BETA2 + 'README.txt' not in names):
        raise ValueError('Missing historical ExEn source or README')


def read_sources(stack, path, pin):
    name, checksum, _ = pin
    check_pin(path, checksum)
    archive = stack.enter_context(ZipFile(path))
    check_layout(path, archive, pin)
    checked = kit.check_sources(path) if pin == PLATFORM else cores.verify_zip(cores.selections(), path)
    # The public kit validator covers the board trees. Keep all historical
    # supplements opaque, including nested source archives larger than 150 MiB.
    expected = {key: sha256(data).hexdigest() for key, data in checked.items()}
    if pin == PLATFORM:
        for entry in archive.infolist():
            if entry.filename.startswith('supplements/'):
                expected[entry.filename] = member_digest(archive, entry)
        if expected.pop(OLD_VM) != OLD_SHA256:
            raise ValueError('Wrong SHA-256 for the superseded ExEn source')
    members = {entry.filename: (archive, entry) for entry in archive.infolist() if entry.filename != OLD_VM}
    if expected.keys() != members.keys() or OLD_SHA256 in expected.values():
        raise ValueError(f'Unexpected source inventory or duplicate ExEn payload in {name}')
    return members, expected


def verify_output(path, expected):
    """Compare every entry with the inventory derived from the pinned inputs."""
    with ZipFile(path) as archive:
        check_entries(path, archive)
        names = archive.namelist()
        found = set(names)
        if found != expected.keys():
            missing = sorted(expected.keys() - found)
            extra = sorted(found - expected.keys())
            raise ValueError(f'Joint source paths differ: missing {missing[:3]}, unexpected {extra[:3]}')
        if names != sorted(expected):
            raise ValueError('Expected sorted joint source entries')
        for entry in archive.infolist():
            size, checksum = expected[entry.filename]
            if entry.file_size != size or member_digest(archive, entry) != checksum:
                raise ValueError(f'Joint source mismatch: {entry.filename}')


def run(platform, portable, output, revision, *, verify=False):
    note = correction(revision)
    if platform.name != PLATFORM[0] or portable.name != PORTABLE[0]:
        raise ValueError(f'Expected {PLATFORM[0]} and {PORTABLE[0]}')
    if not verify and (output.exists() or output.is_symlink()):
        raise ValueError(f'Use a new output path: {output}')

    inputs = (platform, portable, output) if verify else (platform, portable)
    stamps = {path: regular(path) for path in inputs}
    with ExitStack() as stack:
        files = {CORRECTION: note}
        expected = {CORRECTION: (len(note), sha256(note).hexdigest())}
        for path, pin in ((platform, PLATFORM), (portable, PORTABLE)):
            members, hashes = read_sources(stack, path, pin)
            if files.keys() & members.keys():
                raise ValueError('Overlapping source paths')
            files.update(members)
            expected.update({key: (entry.file_size, hashes[key]) for key, (_, entry) in members.items()})

        if verify:
            verify_output(output, expected)
            with output.open('rb') as stream:
                receipt = f'{digest(stream)}  {output.name}'
        else:
            output.parent.mkdir(parents=True, exist_ok=True)
            temp = stack.enter_context(TemporaryDirectory(dir=output.parent))
            staged = Path(temp) / output.name
            receipt = prepare_platform.write(staged, files)
            verify_output(staged, expected)
        if any(regular(path) != stamp for path, stamp in stamps.items()):
            raise ValueError('Archive changed during verification')
        if not verify:
            os.link(staged, output)  # Never overwrite a file created during staging.
    print(f'Verified {PLATFORM[2] - 1} platform + {PORTABLE[2]} portable + 1 correction = '
          f'{len(expected)} entries. Superseded ExEn archive absent.')
    print(receipt)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('action', choices=('stage', 'verify'))
    cli.add_argument('--revision', required=True, help='Full Git ID for the separate AbyssME sources')
    cli.add_argument('platform', type=Path, help=PLATFORM[0])
    cli.add_argument('portable', type=Path, help=PORTABLE[0])
    cli.add_argument('output', type=Path, help='Joint source supplement ZIP')
    args = cli.parse_args()
    try:
        run(args.platform, args.portable, args.output, args.revision, verify=args.action == 'verify')
    except (BadZipFile, OSError, ValueError) as exc:
        cli.error(str(exc))
