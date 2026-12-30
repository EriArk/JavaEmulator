#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare or verify the two native iPhone credits separately from the reviewed stage."""
import argparse
from hashlib import sha256
from pathlib import Path
import sys

from cargo_cache import checked

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'engines/iphone'))
import offline

PINS = Path(__file__).with_name('notice-inputs.sha256')
PREFIX = offline.check.PREFIX + 'assets/licenses/iphone/'
CREDITS = {
    'vendor/SDL/src/video/yuv2rgb/LICENSE': 'SDL-yuv2rgb.txt',
    'vendor/openal-soft/BSD-3Clause': 'OpenAL-Soft-BSD-3Clause.txt',
}


def regular(path):
    if path.resolve() != path.absolute() or not path.is_file():
        raise ValueError(f'Expected an unlinked regular credit file: {path}')
    return path.read_bytes()


def originals(checkout):
    """Select only the two original notices from the existing source pin list."""
    files = {}
    for line in regular(PINS).decode().splitlines():
        digest, name = line.split()
        if not name.startswith('source/'):
            continue
        relative = name.removeprefix('source/')
        if relative in CREDITS:
            filename = CREDITS[relative]
            if filename in files:
                raise ValueError(f'Duplicate notice pin: {name}')
            files[filename] = checked(regular(checkout / relative), digest, name)
    if files.keys() != set(CREDITS.values()):
        raise ValueError('Missing native iPhone notice pin')
    return files


def compare(bundle, expected):
    if bundle.resolve() != bundle.absolute() or not bundle.is_dir():
        raise ValueError(f'Expected a real credit bundle directory: {bundle}')
    if {p.name for p in bundle.iterdir()} != expected.keys():
        raise ValueError('Unexpected credit bundle inventory')
    for name, data in expected.items():
        if regular(bundle / name) != data:
            raise ValueError(f'Changed iPhone credit: {name}')
    return {PREFIX + name: data for name, data in expected.items()}


def verified_inputs(checkout, bundle, existing=()):
    """Return checked bytes keyed for prepare_platform.write, without modifying its inputs."""
    additions = compare(bundle, originals(checkout))
    occupied = {name.casefold() for name in existing}
    if any(name.casefold() in occupied for name in additions):
        raise ValueError('An iPhone credit would replace an existing input')
    return additions


def create(checkout, bundle):
    dest = bundle.resolve()
    build = ROOT / 'build'
    if (dest != bundle.absolute() or build not in dest.parents
            or dest.is_relative_to(checkout.resolve())):
        raise ValueError('Keep credits in a separate ignored build directory outside the checkout and stage')
    for parent in (dest, *dest.parents):
        if parent == build:
            break
        if (parent.name == 'assets' or (parent.name == 'iphone' and parent.parent.name == 'build')
                or (parent / 'assets/licenses/iphone').exists()):
            raise ValueError('Do not add a bundle to an iPhone stage or asset directory')
    files = originals(checkout)
    with offline.fresh(dest) as work:
        work.chmod(0o700)
        for name, data in files.items():
            with (work / name).open('xb') as out:
                out.write(data)
        return compare(work, files)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('create', 'verify'))
    parser.add_argument('checkout', type=Path, help='Patched touchHLE source root')
    parser.add_argument('bundle', type=Path, help='Separate credit directory, new for create')
    args = parser.parse_args()
    try:
        action = create if args.action == 'create' else verified_inputs
        for name, data in sorted(action(args.checkout, args.bundle).items()):
            print(sha256(data).hexdigest(), name, sep='  ')
    except (OSError, ValueError) as error:
        parser.error(str(error))
