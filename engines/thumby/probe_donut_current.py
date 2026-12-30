#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Opt-in Linux check of Donut Clicker 2.5 on two cold boots of the current Thumby host."""
import argparse
from base64 import b64decode
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from tempfile import NamedTemporaryFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
BUILD = ROOT / 'build'
sys.path.insert(0, str(HERE.parent / 'boards'))
import kit
from thumby import prepare

GAME = 'archive/games/donut-clicker/DonutClicker.py'
ROM = 'rp2040/thumby.rom'
UF2 = 'thumby/firmware/micropython.uf2'


def read(path):
    if path.resolve(strict=True) != path or not path.is_file():
        raise ValueError(f'Expected a regular checkout file at {path}')
    return path.read_bytes()


def check_catalogue(work, game, license_text, assets):
    packages = ROOT / 'archive/packages'
    envelope = json.loads(read(packages / 'catalogue.signed.json'))
    payload = b64decode(envelope['payload'], validate=True)
    key = packages / 'catalogue-key.der'
    if (sha256(read(key)).hexdigest() != envelope['key'] or
            envelope['key'] != '8fe5ce7b4e4a69e1b73cad9ef6013d9aca23e4bed1282a280d6e628491af89a4' or
            payload != read(packages / 'baseline.json')):
        raise ValueError('Unexpected catalogue key or payload')
    with NamedTemporaryFile(dir=work) as signature:
        signature.write(b64decode(envelope['signature'], validate=True))
        signature.flush()
        subprocess.run(['openssl', 'dgst', '-sha256', '-keyform', 'DER', '-verify', key,
                        '-signature', signature.name], input=payload, check=True)
    catalogue = json.loads(payload)
    entry, = (g for g in catalogue['games'] if g['id'] == 'beepydev.donut-clicker')
    if ((entry['version'], entry['platform'], entry['license']) != ('2.5', 30, 'CC BY-SA 4.0')
            or not license_text.startswith(entry['notice'].encode())):
        raise ValueError('Unexpected Donut Clicker edition or credit')
    guests = {r['asset']: r for r in catalogue['systemResources'] if r['platform'] == 30}
    for name, data, record in [(GAME, game, entry), (ROM, assets[ROM], guests[ROM]),
                               (UF2, assets[UF2], guests[UF2])]:
        digest = sha256(data).hexdigest()
        if (len(data), digest) != (record['size'], record['sha256']):
            raise ValueError(f'Catalogue mismatch for {name}')
        print(name, len(data), digest)


def checked_files(work):
    # Select only the production files. Never discover games, overrides or flash on disk.
    names = ['thumby/lib.json', *prepare.LICENSES.values()]
    names.extend('thumby/lib/' + name for name in prepare.LIB)
    names.extend('thumby/rp2040/' + unit[:-3] + '.js' for unit in prepare.UNITS
                 if unit not in ('clock/clock.ts', 'clock/mock-clock.ts'))
    names.extend(name for name in prepare.DEPENDENCIES if not name.startswith('rp2040/'))
    assets = {name: read(BUILD / 'thumby/assets' / name) for name in names}
    kit.check_module('thumby', assets)
    assets[ROM] = read(BUILD / 'rp2040-boot/assets' / ROM)
    game = read(ROOT / GAME)
    credit = read((ROOT / GAME).with_name('LICENSE'))
    check_catalogue(work, game, credit, assets)
    worker = 'thumby/runtime.js'
    assets[worker] = read(prepare.HOST / worker)
    print(worker, sha256(assets[worker]).hexdigest(), flush=True)
    # The existing harness locates its game relative to the module. Freeze the checked bytes.
    files = {'assets/' + name: data for name, data in assets.items()}
    files.update({GAME: game, 'archive/games/donut-clicker/LICENSE': credit,
                  'engines/thumby/test-donut.mjs': read(HERE / 'test-donut.mjs')})
    return files


def check_save(disk):
    if disk.resolve(strict=True) != disk:
        raise ValueError('Expected the generated flash directory')
    sectors = {}
    for path in disk.iterdir():
        data = read(path)
        if not path.name.isdecimal() or int(path.name) >= 352 or len(data) != 4096:
            raise ValueError(f'Unexpected generated sector {path.name}')
        sectors[path.name] = data
    # The game calls save() twice. Look for the second JSON object before booting again.
    for name, data in sectors.items():
        for raw in re.findall(rb'\{[^{}]*\}', data):
            if b'"donutsBackup"' in raw:
                record = json.loads(raw)
                if record['donuts'] == record['donutsBackup'] == 1:
                    print(f'{len(sectors)} sectors, donuts = donutsBackup = 1 in {name}', flush=True)
                    return prepare.digest(sectors)
    raise ValueError('Missing completed Donut Clicker autosave')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('phase', choices=('inputs', 'create', 'restore'))
    parser.add_argument('work', type=Path, help='Private donut-* directory under build/, empty for create')
    args = parser.parse_args()
    work = args.work.resolve(strict=True)
    if BUILD not in work.parents or not work.name.startswith('donut-') or work != args.work.absolute():
        parser.error('Use a private donut-* directory under build/')
    if args.phase == 'create' and any(work.iterdir()):
        parser.error('Create needs an empty directory')
    files = checked_files(work)
    if args.phase == 'inputs':
        return
    if args.phase == 'create':
        prepare.write(work, files)
    else:
        for name, data in files.items():
            if read(work / name) != data:
                raise ValueError(f'Input changed between boots: {name}')
        print('Flash before restart', check_save(work / 'disk'), flush=True)

    # Use the phase interface, bypassing the RC 11 migration setup.
    subprocess.run(['node', '--single-threaded', '--v8-pool-size=1', '--max-old-space-size=128',
                    'engines/thumby/test-donut.mjs', 'assets', 'assets', 'disk', args.phase],
                   cwd=work, env={'PATH': os.environ['PATH'], 'TMPDIR': str(work)}, check=True)
    print('Flash after', args.phase, check_save(work / 'disk'))


if __name__ == '__main__':
    main()
