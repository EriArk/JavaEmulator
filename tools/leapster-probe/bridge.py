#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the Leapster bridge and an optional Linux JNI link. No network or APK."""
from hashlib import sha256
from pathlib import Path
import re
import runpy
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
ENGINE = ROOT / 'engines/gameking'
PORT = ENGINE / 'portable'
BRIDGE = ENGINE / 'bridge'
PUBLIC = BRIDGE / 'src/portable'
ASSETS = BRIDGE / 'src/main/assets'
HOST = ENGINE / 'host/io/github/eriark/abyssme/gameking'
ANDROID = '{http://schemas.android.com/apk/res/android}'


def verify_manifest():
    app = ET.parse(PUBLIC / 'AndroidManifest.xml').getroot().find('application')
    activities = {item.get(ANDROID + 'name'): item for item in app.findall('activity')}
    leap = activities['io.github.eriark.abyssme.gameking.LeapsterActivity']
    assert leap.get(ANDROID + 'process') == ':leapster'
    assert leap.get(ANDROID + 'exported') == 'false' and not leap.findall('intent-filter')
    launcher = activities['ru.playsoftware.j2meloader.MainActivity']
    filters = [f for f in launcher.findall('intent-filter')
               if any(d.get(ANDROID + 'pathSuffix') for d in f.findall('data'))]
    assert len(filters) == 2
    for intent in filters:
        assert any(a.get(ANDROID + 'name') == 'android.intent.action.VIEW' for a in intent.findall('action'))
        paths = {d.get(ANDROID + 'pathSuffix'): d.get(ANDROID + 'pathPattern') for d in intent.findall('data')}
        for ext in ('.bin', '.BIN', '.leapster', '.LEAPSTER'):
            assert paths[ext] == '.*' + ext
    print('PASS private activity and both launcher path filters')


def verify_assets(sources):
    # Recheck the offline inventory before reading any third-party notices.
    prepare = runpy.run_path(str(PORT / 'prepare.py'))
    for name, expected in prepare['HASHES'].items():
        assert sha256((sources / name).read_bytes()).hexdigest() == expected, name
    gradle = (BRIDGE / 'build.gradle').read_text()
    listing = ASSETS / 'leapster-cart-crcs.txt'
    ids = listing.read_text(encoding='ascii').splitlines()
    assert len(ids) == 136 and ids == sorted(set(ids)) and all(re.fullmatch('[a-f0-9]{8}', i) for i in ids)
    assert re.search(r"include [^\n]*'leapster-cart-crcs\.txt'", gradle)
    art = PUBLIC / 'assets/licenses/gameking-art.txt'
    assert art.read_bytes().endswith(b'\n\n' + (PORT / 'leapster/ART.txt').read_bytes())
    sticker = ROOT / 'design-concepts/platform-stickers/leapster.webp'
    assert "'leapster.webp': '" + sha256(sticker.read_bytes()).hexdigest() + "'" in gradle
    scratch = ROOT / 'build/continuation-leapster'
    scratch.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=scratch) as work:
        notice = Path(work) / 'gameking-portable.txt'
        prepare['notices'](sources, notice)
        assert notice.read_bytes().count((PORT / 'leapster/NOTICE.txt').read_bytes().rstrip()) == 1
        for path in (notice, art, listing, sticker):
            digest = sha256(path.read_bytes()).hexdigest()
            assert gradle.count(digest) == 1, path
            print(digest, path.name)
    print('PASS', len(prepare['HASHES']), 'offline inputs, combined notices, 136 CRCs and sticker')


def verify_jni(library):
    names = set(re.findall(r'native \w+ (\w+)\(', (HOST / 'PocketCore.java').read_text()))
    exports = subprocess.check_output(['nm', '-D', '--defined-only', library], text=True)
    prefix = 'Java_io_github_eriark_abyssme_gameking_PocketCore_'
    assert names == set(re.findall(prefix + r'(\w+)', exports)) and 'error' in names and 'pen' in names
    print('PASS', len(names), 'PocketCore JNI methods')


if __name__ == '__main__':
    if not __debug__ or len(sys.argv) not in (2, 3):
        raise SystemExit('Use python3 -B bridge.py <local source inventory> [host JNI library]')
    verify_manifest()
    verify_assets(Path(sys.argv[1]))
    if len(sys.argv) == 3:
        verify_jni(sys.argv[2])
