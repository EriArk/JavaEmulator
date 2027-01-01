#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Stage or verify the offline joint ARM64 source supplement. Never export builder inputs or Git."""
import argparse
from contextlib import ExitStack
from hashlib import sha256
import json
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
# Historical internal pair, docs/checks/2026-12-30-joint-stage.md. Only the rebuild reads inputs.
BASE_INPUTS_SHA256 = '82a97f85649d8effee21eaf7e06287f01b1e01603a95cd3b31f00cdea40893e1'
# The two ZIPs from the same reviewed RC 15 iPhone selection.
IPHONE_PLATFORM = ('platform-sources.zip', '5304c2f647df69094691dee329d272d98358fb27e582a1799f3428d2a0e4a459', 1923)
IPHONE_INPUTS_SHA256 = 'fe0e09a7a8bedea442fe82e252b3bc93bc1c846c8c32a83e7495bb5ddc926862'
PORTABLE = ('portable-sources.zip', '580755369a8b54ad0a7ed74803484f2f222740852c2cdd745810a14864565fc5', 1636)
BETA2 = 'supplements/AbyssME-0.9.0-beta.2-platform-sources/'
OLD_VM = BETA2 + 'exen-vm.tar.gz'
OLD_SHA256 = '3b74ebe5b69a88b5ade480ddc7936fb4def9511032ea30d332a663b5de318e26'
# Only this touchHLE Cargo.lock entry needs '+' in the optional 16 KiB supplement.
# The historical archive predates it. Keep the lock checksum independent of the ZIP.
IPHONE_WASI = 'supplements/iphone-16k/cargo/wasi-0.11.1+wasi-snapshot-preview1.crate'
IPHONE_WASI_SHA256 = 'ccf3ec651a847eb01de73ccad15eb7d99f80485de043efb2f370cd654f4ea44b'
CORRECTION = 'JOINT-SOURCES.txt'
DEVICE_NAME = re.compile(r'con|nul|prn|aux|com[1-9]|lpt[1-9]', re.I)


def correction(revision, *, iphone_rebuild=False):
    platform = IPHONE_PLATFORM if iphone_rebuild else PLATFORM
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
{platform[0]}  {platform[1]}  ({platform[2]} files)
{PORTABLE[0]}  {PORTABLE[1]}  ({PORTABLE[2]} files)

Sole omission from the platform sources
{OLD_VM}
SHA-256 {OLD_SHA256}

Retained {platform[2] - 1} platform files and {PORTABLE[2]} portable files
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
    is_platform = pin in (PLATFORM, IPHONE_PLATFORM)
    roots = (*kit.SOURCE_ROOTS, 'supplements/') if is_platform else ('portable/',)
    for key in names:
        leaf = key.rsplit('/', 1)[-1].lower()
        if (not key.startswith(roots) or leaf in ('platform-inputs.zip', 'portable-kit.zip')
                or leaf.endswith(('.apk', '.so', '.dex', '.rom', '.uf2'))):
            raise ValueError(f'Unexpected source path in {name}: {key}')
    if is_platform and (OLD_VM not in names or BETA2 + 'README.txt' not in names):
        raise ValueError('Missing historical ExEn source or README')


def read_sources(stack, path, pin):
    name, checksum, _ = pin
    check_pin(path, checksum)
    archive = stack.enter_context(ZipFile(path))
    check_layout(path, archive, pin)
    is_platform = pin in (PLATFORM, IPHONE_PLATFORM)
    checked = kit.check_sources(path) if is_platform else cores.verify_zip(cores.selections(), path)
    # The public kit validator covers the board trees. Keep all historical
    # supplements opaque, including nested source archives larger than 150 MiB.
    expected = {key: sha256(data).hexdigest() for key, data in checked.items()}
    if is_platform:
        for entry in archive.infolist():
            if entry.filename.startswith('supplements/'):
                expected[entry.filename] = member_digest(archive, entry)
        if expected.pop(OLD_VM) != OLD_SHA256:
            raise ValueError('Wrong SHA-256 for the superseded ExEn source')
    members = {entry.filename: (archive, entry) for entry in archive.infolist() if entry.filename != OLD_VM}
    if expected.keys() != members.keys() or OLD_SHA256 in expected.values():
        raise ValueError(f'Unexpected source inventory or duplicate ExEn payload in {name}')
    return members, expected


def iphone_inputs(iphone, inputs, original):
    """Allow the two rebuilt libraries, the prescribed options edit and five new notices."""
    check_pin(inputs, IPHONE_INPUTS_SHA256)
    kit.check_paths(inputs, ('',))
    prefix = iphone.check.PREFIX
    changes = {prefix + name for name in iphone.check.OUTPUTS}
    with ZipFile(inputs) as data:
        iphone.platform.check_inputs(data)
        if set(data.namelist()) != original.keys() | iphone.CREDIT_INPUTS.keys():
            raise ValueError('Unexpected rebuilt platform input paths')
        payload = {entry.filename: member_digest(data, entry) for entry in data.infolist()}
        changed = {key for key, item in original.items() if payload[key] != member_digest(*item)}
        if changed != changes or any(payload[k] != v for k, v in iphone.CREDIT_INPUTS.items()):
            raise ValueError('Unexpected rebuilt platform inputs or iPhone notices')
        options = prefix + iphone.check.OPTIONS
        old, entry = original[options]
        iphone.check.check_options(old.read(entry), data.read(options))
    selected = {k: v for k, v in payload.items() if k.startswith(prefix)}
    if len(selected) != 48:
        raise ValueError('Expected 48 iPhone inputs including all five extra notices')
    return selected


def check_iphone_pair(stack, base, inputs, members, hashes):
    """Reconstruct the selector's inventory from the two independently pinned ZIPs."""
    import iphone_candidate as iphone

    original, sources = prepare_platform.premerged_pair(stack, base, BASE_INPUTS_SHA256, PLATFORM[1])
    selected = iphone_inputs(iphone, inputs, original)
    # Compare all retained members, including opaque historical supplements.
    retained = {key: value for key, value in hashes.items() if not key.startswith(iphone.PREFIX)}
    retained[OLD_VM] = OLD_SHA256
    if len(sources) != PLATFORM[2] or retained != {k: member_digest(*v) for k, v in sources.items()}:
        raise ValueError('Changed historical platform sources')

    extra = {k: v for k, v in hashes.items() if k.startswith(iphone.PREFIX)}
    report = extra.pop(iphone.REPORT, None)
    if iphone.BASE not in retained or IPHONE_WASI not in extra or report is None:
        raise ValueError('Missing iPhone base, WASI crate or inventory')
    archive, _ = members[iphone.REPORT]
    if any(iphone.PREFIX + name not in extra for name in iphone.RECIPE):
        raise ValueError('Missing iPhone recipe file')
    recipe = {name: archive.read(iphone.PREFIX + name) for name in iphone.RECIPE}
    if kit.runtime.digest(recipe) != iphone.RECIPE_SHA256:
        raise ValueError('Changed iPhone recipe')
    components = json.loads((iphone.ROOT / 'engines/symbian/source-lock.json').read_text())['components']
    boost, = [c for c in components if c['path'] == 'src/external/ext-boost']
    fixed = {**iphone.CREDIT_RECIPE, boost['archive']: boost['sha256'],
             'cargo/' + iphone.cargo_cache.SDL: iphone.cargo_cache.SDL_SHA256}
    fixed.update({'templates/' + k: v for k, v in iphone.offline.TEMPLATES.items()})
    if any(extra.get(iphone.PREFIX + k) != v for k, v in fixed.items()):
        raise ValueError('Changed iPhone credit tools, templates, Boost or rust-sdl2')
    crates = [k for k in extra if k.rpartition('/')[0] == iphone.PREFIX + 'cargo' and k.endswith('.crate')]
    if len(crates) != 132 or len(extra) != len(recipe) + len(fixed) + len(crates):
        raise ValueError('Unexpected iPhone source inventory')

    # Match iphone_candidate.record byte for byte, including the base and excluding
    # the inventory itself. This also rejects duplicate JSON keys and extra fields.
    review = {'checkout_sha256': iphone.CHECKOUT_SHA256, 'platform_inputs_sha256': IPHONE_INPUTS_SHA256,
              'inputs': selected, 'sources': {iphone.BASE: retained[iphone.BASE], **extra}}
    expected = (json.dumps(review, sort_keys=True, indent=2) + '\n').encode()
    if sha256(expected).hexdigest() != report:
        raise ValueError('iPhone inventory.json does not match the pinned pair')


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


def run(platform, portable, output, revision, *, verify=False, iphone_rebuild=None):
    selected = IPHONE_PLATFORM if iphone_rebuild is not None else PLATFORM
    note = correction(revision, iphone_rebuild=iphone_rebuild is not None)
    if platform.name != PLATFORM[0] or portable.name != PORTABLE[0]:
        raise ValueError(f'Expected {PLATFORM[0]} and {PORTABLE[0]}')
    if not verify and (output.exists() or output.is_symlink()):
        raise ValueError(f'Use a new output path: {output}')

    inputs = (platform, portable, output) if verify else (platform, portable)
    if iphone_rebuild is not None:
        if not all(re.fullmatch('[0-9a-f]{64}', pin) for pin in (selected[1], IPHONE_INPUTS_SHA256)):
            raise ValueError('RC 15 iPhone ZIP pins have not been reviewed')
        data = platform.with_name('platform-inputs.zip')
        inputs += (data, iphone_rebuild / data.name, iphone_rebuild / PLATFORM[0])
    stamps = {path: regular(path) for path in inputs}
    with ExitStack() as stack:
        files = {CORRECTION: note}
        expected = {CORRECTION: (len(note), sha256(note).hexdigest())}
        for path, pin in ((platform, selected), (portable, PORTABLE)):
            members, hashes = read_sources(stack, path, pin)
            if path == platform and iphone_rebuild is not None:
                check_iphone_pair(stack, iphone_rebuild, data, members, hashes)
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
    print(f'Verified {selected[2] - 1} platform + {PORTABLE[2]} portable + 1 correction = '
          f'{len(expected)} entries. Superseded ExEn archive absent.')
    print(receipt)


def main(argv=None):
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('action', choices=('stage', 'verify'))
    cli.add_argument('--revision', required=True, help='Full Git ID for the separate AbyssME sources')
    cli.add_argument('--iphone-rebuild', type=Path, metavar='BASE_DIR',
                     help='Select the RC 15 pair (inputs beside sources) and compare with the historical internal pair')
    cli.add_argument('platform', type=Path, help=PLATFORM[0])
    cli.add_argument('portable', type=Path, help=PORTABLE[0])
    cli.add_argument('output', type=Path, help='Joint source supplement ZIP')
    args = cli.parse_args(argv)
    try:
        run(args.platform, args.portable, args.output, args.revision, verify=args.action == 'verify',
            iphone_rebuild=args.iphone_rebuild)
    except (BadZipFile, OSError, ValueError) as exc:
        cli.error(str(exc))


if __name__ == '__main__':
    main()
