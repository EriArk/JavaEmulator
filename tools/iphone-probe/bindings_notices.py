#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Recover the inline GL and GLES credits from two local, locked touchHLE crates."""
import argparse
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import tarfile

from cargo_cache import REGISTRY, checked, packages
import credits
from offline import fresh

# Half-open byte ranges in the original archive members. Keep the Rust comment
# markers, the XML provenance paragraph and each final LF.
SLICES = {
    ('khronos_api', '3.1.0'): {
        'api/xml/gl.xml': (64, 1035, 'Khronos-GL-registry.txt',
                           'a09477db54103cef8f5c3bc9c6b4f64c746cd153c50160278f77c4a2a01bc681'),
    },
    ('gl_generator', '0.14.0'): {
        'generators/global_gen.rs': (0, 621, 'gl-rs-2015.txt',
                                     '7eb15307bafc2e83b48490a5a4f1024f860d00c98b173fb5b8fa11e4e6692a31'),
        'registry/mod.rs': (0, 626, 'gl-rs-2015-2016.txt',
                            'b185f94aadadfc7d2ddcb32b94c39d84e38cbcef2d8b6ee603ad4d0072802d94'),
    },
}


def originals(checkout, cache):
    locked = packages(checkout)
    lines = credits.regular(credits.PINS).decode().splitlines()
    pins = {name: digest for digest, name in map(str.split, lines)}
    for name in ('src/gles/gl_bindings/build.rs', 'src/gles/gl_bindings/lib.rs'):
        checked(credits.regular(checkout / name), pins['source/' + name], name)

    files = {}
    for key, slices in SLICES.items():
        stem = '-'.join(key)
        package = locked[key]
        if package['source'] != REGISTRY:
            raise ValueError(f'Unexpected source for {stem}')
        path = cache / (stem + '.crate')
        data = checked(credits.regular(path), package['checksum'], path.name)
        wanted = {stem + '/' + name: spec for name, spec in slices.items()}
        with tarfile.open(fileobj=BytesIO(data), mode='r|gz') as archive:
            for member in archive:
                if member.name not in wanted:
                    continue
                if not member.isfile():
                    raise ValueError(f'Expected a regular file: {member.name}')
                start, end, name, digest = wanted.pop(member.name)
                with archive.extractfile(member) as stream:
                    files[name] = checked(stream.read(end)[start:], digest, member.name)
                if not wanted:
                    break
        if wanted:
            raise ValueError(f'Missing binding sources: {sorted(wanted)}')
    return files


def create(checkout, cache, output):
    dest = output.resolve()
    if (dest != output.absolute() or credits.ROOT / 'build' not in dest.parents
            or any(dest.is_relative_to(p.resolve()) for p in (checkout, cache))
            or 'assets' in dest.parts):
        raise ValueError('Keep binding notices under build/ and separate from the inputs and assets')
    files = originals(checkout, cache)
    with fresh(dest) as work:
        work.chmod(0o700)
        for name, data in files.items():
            with (work / name).open('xb') as out:
                out.write(data)
        credits.compare(work, files)
    return files


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('checkout', type=Path, help='Repaired touchHLE source root')
    parser.add_argument('cache', type=Path, help='Directory containing the original .crate archives')
    parser.add_argument('output', type=Path, help='Fresh private directory under build/')
    args = parser.parse_args()
    try:
        for name, data in sorted(create(args.checkout, args.cache, args.output).items()):
            print(sha256(data).hexdigest(), name, sep='  ')
    except (KeyError, OSError, ValueError, tarfile.TarError) as error:
        parser.error(str(error))
