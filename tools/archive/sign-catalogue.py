#!/usr/bin/env python3
"""Sign a reviewed AbyssME catalogue with an offline RSA key. Does not publish it."""
import argparse
import base64
import hashlib
import json
import os
from pathlib import Path
import re
import struct
import subprocess
import tempfile
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[2]
PINNED_KEY = ROOT / 'archive/packages/catalogue-key.der'
# Android checks both the package and APK certificate before displaying an offer.
PUBLIC_APKS = {
    'io.github.eriark.abyssme.app': 'a4db12b2733b127ce29b935de77a644f3a471dc861dcdac358082662f91e11f3',
}
TESTER_APKS = {
    'io.github.eriark.abyssme.app.dingoocheck.debug': '423f8da5052f68305da02b329b7b67aafb8294bcdd08c6c1f4997a9779bca2db',
}


def encode(data):
    return base64.b64encode(data).decode('ascii')


def check_catalogue(catalogue, *, tester=False):
    taxonomy = ROOT / "design-concepts/game-genre-taxonomy.json"
    ids = [tag["id"] for group in json.loads(taxonomy.read_bytes())["groups"] for tag in [group, *group["genres"]]]
    if len(ids) != len(set(ids)):
        raise ValueError("Duplicate genre ID")
    if catalogue.get("schemaVersion") != 1 or type(catalogue.get("version")) is not int or catalogue["version"] < 1:
        raise ValueError("Unsupported catalogue schema or revision")
    if tester and (catalogue.get('games') != [] or catalogue.get('museum')
                   or catalogue.get('systemResources') or not isinstance(catalogue.get('updates'), list)):
        raise ValueError('A tester feed requires an updates list and no archive content')
    seen = set()
    for game in catalogue['games']:
        package = game['id']
        tags = game.get('genres')
        if not isinstance(tags, list) or not tags or len(set(tags)) != len(tags) or not set(tags).issubset(ids):
            raise ValueError(f'{package}: review genre IDs before signing')
        if package in seen or not re.fullmatch(r'[a-z0-9]+(?:[.-][a-z0-9]+)*', package):
            raise ValueError(f'Invalid or duplicate package {package}')
        seen.add(package)
        if game.get('delivery') != 'remote':
            raise ValueError(f'Invalid delivery mode for {package}')
        if 'thumbnail' in game:
            thumbnail = game['thumbnail']
            raw = base64.b64decode(thumbnail, validate=True)
            if (len(thumbnail) > 16384 or len(raw) < 24 or
                    not raw.startswith(b'\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR') or
                    not all(0 < n <= 192 for n in struct.unpack('>II', raw[16:24]))):
                raise ValueError(f'Invalid thumbnail for {package}')
        if 'frames' in game:
            frames = game['frames']
            if not isinstance(frames, list) or not 2 <= len(frames) <= 8 or 'thumbnail' not in game:
                raise ValueError(f'Invalid gallery for {package}')
            for frame in frames:
                check_https(frame['url'])
                if (type(frame['size']) is not int or not 0 < frame['size'] <= 1048576
                        or not re.fullmatch(r'[0-9a-f]{64}', frame['sha256'])):
                    raise ValueError(f'Invalid gallery frame for {package}')
        for field in ['version', 'author', 'license', 'notice', 'title']:
            if not isinstance(game[field], str) or not game[field].strip():
                raise ValueError(f'Missing {field} for {package}')
        for field in ['url', 'source']:
            check_https(game[field])
        if (type(game['size']) is not int or game['size'] <= 0 or
                not re.fullmatch(r'[0-9a-f]{64}', game['sha256']) or
                not re.fullmatch(r'[a-zA-Z0-9_-][a-zA-Z0-9_.-]*', game['file']) or
                type(game['platform']) is not int or game['platform'] < 1):
            raise ValueError(f'Invalid artifact in {package}')


    exhibit_ids = set()
    for exhibit in catalogue.get('museum', []):
        name = exhibit['id']
        if (not re.fullmatch(r'[a-z0-9]+(?:-[a-z0-9]+)*', name) or name in exhibit_ids
                or not exhibit['title'].strip() or type(exhibit['size']) is not int
                or not 0 < exhibit['size'] <= 2 * 1024 * 1024 or not re.fullmatch(r'[0-9a-f]{64}', exhibit['sha256'])):
            raise ValueError(f'Invalid exhibit update {name}')
        exhibit_ids.add(name)
        check_https(exhibit['url'])

    resource_ids = set()
    for system in catalogue.get('systemResources', []):
        name = system['id']
        if name in resource_ids or not re.fullmatch(r'[a-z0-9]+(?:[.-][a-z0-9]+)*', name):
            raise ValueError(f'Invalid resource ID {name}')
        resource_ids.add(name)
        if (not system['license'].strip() or type(system['platform']) is not int or system['platform'] < 1
                or type(system['size']) is not int or system['size'] < 1
                or not re.fullmatch(r'[0-9a-f]{64}', system['sha256'])):
            raise ValueError(f'Invalid system resource {name}')
        for field in ('asset', 'override'):
            if not re.fullmatch(r'[a-zA-Z0-9_-][a-zA-Z0-9_.-]*(?:/[a-zA-Z0-9_-][a-zA-Z0-9_.-]*)+', system[field]):
                raise ValueError(f'Invalid {field} in {name}')
        check_https(system['source'])
    variants = set()
    channel = 'tester' if tester else 'public'
    certificates = TESTER_APKS if tester else PUBLIC_APKS
    for update in catalogue.get('updates', []):
        variant = tuple(update[k] for k in ('channel', 'package', 'abi', 'versionCode'))
        if update['channel'] != channel or certificates.get(update['package']) != update['certificate']:
            raise ValueError(f'Unexpected update channel, package or APK signer for {channel} feed')
        if (variant in variants
                or update['abi'] not in ('arm64-v8a', 'armeabi-v7a')
                or not re.fullmatch(r'[a-z][a-z0-9_]*(?:\.[a-z][a-z0-9_]*)+', update['package'])
                or not all(re.fullmatch(r'[0-9a-f]{64}', update[k]) for k in ('sha256', 'certificate'))
                or not all(type(update[k]) is int and update[k] > 0 for k in ('minSdk', 'versionCode', 'size'))
                or not update['version'].strip()):
            raise ValueError(f'Invalid update {variant}')
        variants.add(variant)
        check_https(update['url'])
        check_https(update['notes'])


def check_https(value):
    address = urlparse(value)
    if address.scheme != 'https' or not address.hostname or address.username is not None or address.password is not None:
        raise ValueError('Expected an HTTPS address without credentials')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('catalogue', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--key', type=Path, required=True)
    parser.add_argument('--pass-file', type=Path, help='Read the encrypted key passphrase from this file')
    parser.add_argument('--tester', action='store_true', help='Sign the independent private tester feed')
    args = parser.parse_args()
    raw = args.catalogue.read_bytes()
    check_catalogue(json.loads(raw), tester=args.tester)
    unlock = ['-passin', 'file:' + str(args.pass_file)] if args.pass_file else []
    public = subprocess.check_output(['openssl', 'pkey', '-in', args.key, *unlock, '-pubout', '-outform', 'DER'])
    if public != PINNED_KEY.read_bytes():
        parser.error('The catalogue signing key does not match the public key trusted by the app')
    signature = subprocess.check_output(['openssl', 'dgst', '-sha256', '-sign', args.key, *unlock], input=raw)
    envelope = dict(key=hashlib.sha256(public).hexdigest(), payload=encode(raw), signature=encode(signature))
    tmp = None
    try:
        with tempfile.NamedTemporaryFile(dir=args.output.parent, delete=False, mode='w') as out:
            tmp = out.name
            json.dump(envelope, out, separators=(',', ':'))
            out.write('\n')
        if Path(tmp).stat().st_size > 4 * 1024 * 1024:
            raise ValueError('Signed envelope exceeds Android catalogue limit')
        os.replace(tmp, args.output)
    finally:
        if tmp:
            Path(tmp).unlink(missing_ok=True)


if __name__ == '__main__':
    main()
