#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Offline staging and checks for the public ARM64 set plus the shared portable debug modules."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

import portable_kit
import prepare_platform
import restore_platform as platform
import verify_platform
from portable_kit import cores, kit
import portable_matrix
import platform_catalogue as catalogue

sys.path.insert(0, str(catalogue.ROOT / 'engines/symbian'))
import runtime_assets

# Only these prior ExEn outputs leave the temporary public stage. Keep all
# unrelated engines. Require a new review if the pinned layer changes shape.
REPLACED = {
    prepare_platform.EXEN_INPUT: prepare_platform.EXEN_SHA256,
    'build/exen/assets/licenses/exen/Handyplay-AGPL-3.0.txt':
        '0d96a4ff68ad6d4b6f1f30f713b18d5184912ba8dd389f86aa7710db079abcb0',
}
# libabyssbadarar belongs to the BlackBerry RAR importer alongside BREW.
# libabysstama is built by the public Tamagotchi bridge, independently of MAME.
# Verify the exact packaged versions and notices from ARM64 RC 11.
# The Zodiac player excludes Palm payloads. WP7 excludes foreign DLLs. Only
# the checked Palm bridge and the locked Symbian patch set qualify here.
def companion_pins(path=Path(__file__).with_name('joint-public.sha256')):
    result = {}
    for line in path.read_text(encoding='ascii').splitlines():
        digest, name = line.split()
        if (name in result or len(digest) != 64 or any(c not in '0123456789abcdef' for c in digest) or
                not name.startswith(('assets/licenses/', 'assets/palm/', 'assets/patch/', 'lib/arm64-v8a/'))):
            raise ValueError(f'Invalid joint component pin {name}')
        result[name] = digest
    if len(result) != 34:
        raise ValueError('Review the public companion inventory')
    return result


COMPANIONS = companion_pins()
# The public importer is stripped during Android packaging. Its input is
# independently pinned so a wrong provider fails before native compilation.
RAR_PATH = 'build/bada/jni/arm64-v8a/libabyssbadarar.so'
RAR_INPUT_SHA256 = 'b6457607f56fef775e0337ab2ab8024754cc4306068f3edca5bb4fea4a04d991'


def check_rar(data):
    if data is None or sha256(data).hexdigest() != RAR_INPUT_SHA256:
        raise ValueError('Missing or changed public BlackBerry RAR importer')


def check_replaced(files):
    if {name: sha256(data).hexdigest() for name, data in files.items()} != REPLACED:
        raise ValueError('Unexpected prior ExEn inputs')


def restore(directory, inputs_pin, sources_pin, portable, portable_pin, root=platform.ROOT):
    """Both restorers require an empty build directory. Join only their verified private scratch trees."""
    target = root / 'build'
    if target.exists() or target.is_symlink():
        raise ValueError(f'Refusing to overlay {target}')
    with TemporaryDirectory(dir=root) as tmp:
        public = Path(tmp) / 'base'
        extra = Path(tmp) / 'extra'
        public.mkdir()
        extra.mkdir()
        platform.restore(directory, inputs_pin, sources_pin, public)
        importer = public / RAR_PATH
        check_rar(importer.read_bytes() if importer.is_file() and not importer.is_symlink() else None)
        portable_kit.restore(portable, portable_pin, extra)
        main = public / 'build'
        incoming = extra / 'build'
        check_replaced({'build/exen/' + k: v for k, v in cores.read_tree(main / 'exen').items()})
        if {p.name for p in incoming.iterdir()} != {'rp2040-boot', 'portable'}:
            raise ValueError('Unexpected portable stage roots')
        assets = main / 'rp2040-boot/assets'
        portable_assets = incoming / 'rp2040-boot/assets'
        guest = cores.guest_files(cores.read_tree(portable_assets))
        shared = cores.read_tree(assets)
        # Only the portable kit requires PicoSystem. A public kit may omit
        # that one file. Both Thumby files must always match byte for byte.
        pico = 'rp2040/guest.rom'
        if shared != guest:
            if shared != {k: v for k, v in guest.items() if k != pico}:
                raise ValueError('The two reviewed RP2040 input sets differ')
            (portable_assets / pico).rename(assets / pico)
        if (main / 'portable').exists() or (main / 'portable').is_symlink():
            raise ValueError('Unexpected portable source tree in public inputs')
        (main / 'exen').rename(public / 'prior-exen')
        (incoming / 'portable').rename(main / 'portable')
        main.rename(target)


def configured_ids(config, candidate=None):
    if candidate not in (None, 'public', 'tester'):
        raise ValueError('Unknown candidate')
    tester = candidate == 'tester'
    report = portable_matrix.matrix(config=config, include_pmb=tester)
    published = json.loads((catalogue.ROOT / catalogue.CATALOGUE / 'published.json').read_text(encoding='utf-8'))
    expected = catalogue.inventory(published, 'arm64')
    if tester:
        expected.update(report['separate_candidates'])
    flags = catalogue.config_flags(config)
    # Shelf IDs alone cannot distinguish the OSP-only player or EPOC from SIBO.
    for name, wanted in [('JOINT_PREVIEW', candidate is None), ('PMB887X_PROBE', tester), ('BADA_OSP', True),
                         ('BADA_MARMALADE', False), ('PSION_SIBO', False)]:
        if flags.get(name) is not wanted:
            raise ValueError(f'Expected {name}={wanted} in joint build')
    _, actual = catalogue.registry(flags)
    catalogue.check_ids(expected, actual, 'Joint public and portable selection')
    return expected


def check_config(config):
    return len(configured_ids(config))


def provider_classes(enabled, directory=catalogue.ROOT / catalogue.JAVA / 'catalog'):
    """Find the exact reflective package providers for the enabled debug shelves."""
    # Java, Mophun, Symbian/N-Gage and the Java phone profiles use other importers.
    external = set(enabled) - {1, 2, 3, 4, 33, 34, 50, 51}
    source = (directory / 'ExternalLibrary.java').read_text(encoding='utf-8')
    routes = {}
    for cases, name in re.findall(
            r'^[ \t]*((?:case\s+[\w.]+\s*:\s*)+)provider\s*=\s*'
            r'"io\.github\.eriark\.abyssme\.([\w.$]+)"\s*;\s*break\s*;', source, re.MULTILINE):
        for key in re.findall(r'case\s+([\w.]+)\s*:', cases):
            if not key.isdecimal():
                symbol = re.fullmatch(r'(\w+)\.(\w+)', key)
                if not symbol:
                    raise ValueError(f'Unsupported package provider key {key}')
                data = (directory / (symbol[1] + '.java')).read_text(encoding='utf-8')
                values = re.findall(rf'\b{symbol[2]}\s*=\s*(\d+)\s*[,;]', data)
                if len(values) != 1:
                    raise ValueError(f'Unresolved package provider key {key}')
                key = values[0]
            number = int(key)
            if number in routes:
                raise ValueError(f'Duplicate package provider for shelf {number}')
            routes[number] = name.replace('.', '/')
    missing = sorted(external - routes.keys())
    if missing:
        raise ValueError(f'No package provider mapping for shelves {missing}')
    # Dingoo and Gemei deliberately share one implementation.
    return {routes[number] for number in external}


def public_companions(package):
    files = {}
    names = package.namelist()
    for name, pin in COMPANIONS.items():
        if names.count(name) != 1 or sha256(data := package.read(name)).hexdigest() != pin:
            raise ValueError(f'Missing or changed public component {name}')
        files[name] = data
    return files


def check_patch_sources(engine, files, root=catalogue.ROOT):
    symbian = root / 'engines/symbian'
    pin = json.loads((symbian / 'source-lock.json').read_text(encoding='utf-8'))['eka2l1']
    if (engine / 'ABYSS_REVISION').read_text(encoding='ascii').strip() != pin:
        raise ValueError('Unexpected Symbian source revision')
    # Compare the original files in the locked source checkout. The Gradle
    # asset directory is populated by the native build and is not an origin.
    upstream = engine / 'src/patch'
    expected = {name.removeprefix('assets/patch/'): data for name, data in files.items()
                if name.startswith('assets/patch/')}
    origins = {name: upstream / name.split('_')[0] / 'group' / name for name in expected}
    if set(upstream.glob('*/group/*.dll')) != set(origins.values()):
        raise ValueError('Unexpected Symbian patch inventory')
    for name, data in expected.items():
        source = origins[name]
        if name in ('scdv_general.dll', 'scdv_v81a.dll'):
            source = symbian / 'scdv/patch' / name
        if source.is_symlink() or source.read_bytes() != data:
            raise ValueError(f'Symbian patch differs from its source {name}')


class Retained:
    """View of the pinned platform archive with the two reviewed ExEn files removed."""

    def __init__(self, archive):
        self.read = archive.read
        old = {}
        self.entries = []
        for entry in archive.infolist():
            if entry.filename.startswith('build/exen/') and not entry.is_dir():
                old[entry.filename] = archive.read(entry)
            else:
                self.entries.append(entry)
        check_replaced(old)
        check_rar(archive.read(RAR_PATH) if RAR_PATH in archive.namelist() else None)

    def infolist(self):
        return self.entries


def check_tester_feed(package, candidate, expected=None):
    """Do not echo a private address, even on an invalid package."""
    path = 'assets/tester-feed.txt'
    entries = [e for e in package.infolist() if e.filename == path]
    if not entries and expected is None:
        return
    if candidate != 'tester' or len(entries) != 1 or not 1 <= entries[0].file_size <= 2048:
        raise ValueError('Missing or unexpected private tester feed')
    raw = package.read(entries[0])
    if expected is not None and raw != expected:
        raise ValueError('Private tester feed differs from the reviewed input')
    # Match the single HTTPS share file used for tester distribution.
    if not re.fullmatch(rb'https://cloud\.abysstail\.art/index\.php/s/[a-zA-Z0-9]+/download(?:\r?\n)?', raw):
        raise ValueError('Invalid private tester feed address')


def verify(inputs, inputs_pin, apk, config, symbian, readelf=None, strict_16k=False, components=(),
           candidate=None):
    enabled = configured_ids(config.read_text(encoding='utf-8'), candidate)
    providers = provider_classes(enabled)
    platform.check_pin(inputs, inputs_pin)
    kit.check_paths(inputs, ('',))
    kit.check_paths(apk, ('assets/', 'lib/'))
    kit.check_inputs(inputs)
    with ZipFile(inputs) as stage, ZipFile(apk) as package:
        check_tester_feed(package, candidate)
        platform.check_inputs(stage)
        retained = Retained(stage)
        verify_platform.compare(retained, package, strict_16k)
        verify_platform.check_genres(package)
        runtime_assets.verify(package)
        companions = public_companions(package)
    check_patch_sources(symbian, companions)
    kit.check_apk(apk, picosystem=True)
    files = cores.staged(cores.selections() + ([cores.PMB] if candidate == 'tester' else []), readelf)
    if files.keys() & companions.keys():
        raise ValueError('Portable stage overlaps retained public components')
    cores.check_apk(apk, {**files, **companions}, mixed=False, providers=providers.union(components),
                    optimized=candidate == 'public')
    print(f'Joint input and package checks passed for {len(enabled)} configured shelves and '
          f'{len(providers)} provider classes. No device or release acceptance.')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    commands = cli.add_subparsers(dest='action', required=True)
    stage = commands.add_parser('restore')
    stage.add_argument('directory', type=Path, help='Directory with the pinned public platform pair')
    stage.add_argument('inputs_sha256')
    stage.add_argument('sources_sha256')
    stage.add_argument('portable', type=Path)
    stage.add_argument('portable_sha256')
    check = commands.add_parser('verify')
    check.add_argument('--inputs', type=Path, required=True)
    check.add_argument('--inputs-sha256', required=True)
    check.add_argument('--apk', type=Path, required=True)
    check.add_argument('--config', type=Path, required=True)
    check.add_argument('--symbian', type=Path, required=True)
    check.add_argument('--component', action='append', default=[], help='Required manifest class in the AbyssME DEX namespace')
    check.add_argument('--candidate', choices=('public', 'tester'))
    check.add_argument('--readelf')
    check.add_argument('--strict-16k', action='store_true')
    args = cli.parse_args()
    try:
        if args.action == 'restore':
            restore(args.directory, args.inputs_sha256, args.sources_sha256, args.portable, args.portable_sha256)
        else:
            verify(args.inputs, args.inputs_sha256, args.apk, args.config, args.symbian, args.readelf, args.strict_16k,
                   args.component, args.candidate)
    except (BadZipFile, OSError, ValueError, subprocess.CalledProcessError) as exc:
        cli.error(str(exc))
