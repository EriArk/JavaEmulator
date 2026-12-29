#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Restore a reviewed ARM64 platform pair in a fresh builder checkout."""
from hashlib import sha256
from pathlib import Path
import shutil
import stat
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[2]
KIT = ROOT / 'engines/boards/kit.py'
sys.path.insert(0, str(KIT.parent))
import kit

# Only staged roots consumed by the public bridges. Peer sources, Gradle
# outputs and private variants must never come from the platform archive.
REQUIRED = {
    *(f'{name}/jniLibs' for name in (
        'arduboy bbk brew casio coolbar cybiko dingoo exen gamate gamewatch iphone lavax '
        'megaduck mythroad-public nspire palm piece pokitto snowfish spmp8000 supervision wipi wqx'
    ).split()),
    *(f'{name}/assets' for name in (
        'bbk brew espboy exen flash gamebuino gnex iphone lavax makecode mythroad-public palm '
        'picopad portfolio rp2040-boot thumby thumby-color webos wqx zune'
    ).split()),
    'bada/jni', 'iphone/sdl-java', 'newton-public/jni', 'psion/epoc-jni',
    'coolbar/publicAssets', 'snowfish/publicAssets', 'spmp8000/publicAssets',
}
# The Nspire bridge also accepts assets, but its notice is in the checkout.
ALLOWED = REQUIRED | {'nspire/assets'}
PICOPAD = {'build/picopad/assets/picopad/' + name: digest for digest, name in (
    row.split() for row in (ROOT / 'engines/picopad/runtime-files.sha256').read_text().splitlines())}


def check_pin(path, expected):
    digest = sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    if digest.hexdigest() != expected:
        raise ValueError(f'SHA-256 mismatch for {path.name}')


def check_inputs(archive):
    """Check the set of inputs before writing anything to the application tree."""
    found = set()
    pico = set()
    for entry in archive.infolist():
        name = entry.filename
        if not name.startswith('build/') or ':' in name:
            raise ValueError(f'Unexpected platform input: {name}')
        if entry.is_dir():
            continue
        parts = name.split('/')
        stage = '/'.join(parts[1:3])
        if (len(parts) < 4 or stage not in ALLOWED or
                stat.S_IFMT(entry.external_attr >> 16) not in (0, stat.S_IFREG)):
            raise ValueError(f'Unexpected platform input: {name}')
        if stage == 'picopad/assets':
            if name not in PICOPAD or sha256(archive.read(entry)).hexdigest() != PICOPAD[name]:
                raise ValueError(f'Unexpected PicoPad runtime: {name}')
            pico.add(name)
        if entry.file_size:
            found.add(stage)
    if REQUIRED - found:
        raise ValueError('Missing platform inputs: ' + ', '.join(sorted(REQUIRED - found)))
    if PICOPAD.keys() != pico:
        raise ValueError('Missing PicoPad runtime or sounds')


def restore(directory, inputs_pin, sources_pin, root=ROOT):
    build = root / 'build'
    if build.exists() or build.is_symlink():
        raise ValueError(f'Refusing to overlay {build}')
    inputs = directory / 'platform-inputs.zip'
    sources = directory / 'platform-sources.zip'
    check_pin(inputs, inputs_pin)
    check_pin(sources, sources_pin)
    subprocess.run([sys.executable, '-B', KIT, 'verify', '--inputs', inputs, '--sources', sources],
                   check=True)
    # Apply the kit's collision and link checks to every extracted member.
    kit.check_paths(inputs, ('',))
    with ZipFile(inputs) as archive, TemporaryDirectory(dir=root) as temp:
        check_inputs(archive)
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            dest = Path(temp) / entry.filename
            dest.parent.mkdir(parents=True, exist_ok=True)
            with archive.open(entry) as src, dest.open('xb') as out:
                shutil.copyfileobj(src, out)
        (Path(temp) / 'build').rename(build)


if __name__ == '__main__':
    try:
        restore(Path(sys.argv[1]), sys.argv[2], sys.argv[3])
    except (BadZipFile, OSError, ValueError, subprocess.CalledProcessError) as exc:
        sys.exit(str(exc))
