#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the touchHLE 0.3.0 source archives. Download missing pins only on request."""
import argparse
from hashlib import sha256
from http.client import HTTPSConnection
from pathlib import Path
import tempfile
import tomllib

PINS = Path(__file__).with_name('cargo-inputs.sha256')
REGISTRY = 'registry+https://github.com/rust-lang/crates.io-index'
GIT = 'https://github.com/touchHLE/rust-sdl2'
TAG = 'touchHLE-3'
REV = 'b67f98fe6a147773b6f05d50ae775d9fe16561e7'
SDL = f'rust-sdl2-{REV}.tar.gz'
# GitHub's tarball digest is an extra pin. Cargo.lock records only the Git revision.
SDL_SHA256 = 'e9ffdf41e57b7a8f31f9bc6406784b196f8f7955ef8bf4e01eb7442da9920b45'


def checked(data, digest, name):
    if sha256(data).hexdigest() != digest:
        raise ValueError(f'SHA-256 mismatch for {name}')
    return data


def packages(root):
    inputs = {}
    for line in PINS.read_text().splitlines():
        digest, name = line.split()
        inputs[name] = checked((root / name).read_bytes(), digest, name)
    lock = tomllib.loads(inputs['Cargo.lock'].decode())
    return {(p['name'], p['version']): p for p in lock['package']}


def archives(locked):
    for (name, version), package in locked.items():
        source = package.get('source')
        if source == REGISTRY:
            filename = f'{name}-{version}.crate'
            yield filename, package['checksum'], f'static.crates.io/crates/{name}/{filename}'
        elif source and source != f'git+{GIT}?tag={TAG}#{REV}':
            raise ValueError(f'Unexpected source for {name} {version}')
    yield SDL, SDL_SHA256, f'codeload.github.com/touchHLE/rust-sdl2/tar.gz/{REV}'


def collect(locked, cache, local, fetch):
    if fetch or local:
        cache.mkdir(mode=0o700, parents=True, exist_ok=True)
    missing = []
    copied = downloaded = 0
    # One direct HTTPS connection at a time. Never follow redirects or run Cargo here.
    client = None
    try:
        for name, digest, url in archives(locked):
            dest = cache / name
            if dest.is_file():
                checked(dest.read_bytes(), digest, name)
                continue
            candidate = next((p / name for p in local if (p / name).is_file()), None)
            if candidate:
                data = candidate.read_bytes()
                copied += 1
            elif fetch:
                host, path = url.split('/', 1)
                if client is None or client.host != host:
                    if client:
                        client.close()
                    client = HTTPSConnection(host, timeout=30)
                client.request('GET', '/' + path)
                with client.getresponse() as response:
                    if response.status != 200:
                        raise OSError(f'GET {url} returned {response.status}')
                    data = response.read(8 * 1024 * 1024)
                downloaded += 1
            else:
                missing.append(name)
                continue
            checked(data, digest, name)
            with tempfile.NamedTemporaryFile(dir=cache) as tmp:
                tmp.write(data)
                tmp.flush()
                dest.hardlink_to(tmp.name)
    finally:
        if client:
            client.close()
    if missing:
        raise FileNotFoundError('Missing locked archives: ' + ', '.join(missing))
    count = sum(p.get('source') == REGISTRY for p in locked.values())
    print(f'Verified {count} crates and {SDL} ({copied} copied, {downloaded} downloaded)')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('touchhle', type=Path)
    parser.add_argument('cache', type=Path)
    parser.add_argument('--local', action='append', default=[], type=Path,
                        help='Directory of .crate files to read before any download')
    parser.add_argument('--fetch', action='store_true', help='Allow serial HTTPS GETs for missing pins')
    args = parser.parse_args()
    if args.cache.resolve().is_relative_to(args.touchhle.resolve()):
        parser.error('Keep the cache outside the touchHLE sources')
    collect(packages(args.touchhle), args.cache, args.local, args.fetch)
