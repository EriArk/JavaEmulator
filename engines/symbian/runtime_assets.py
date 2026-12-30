# SPDX-License-Identifier: GPL-3.0-only
"""Check the Symbian runtime assets after Android asset merging."""
from collections import Counter
from hashlib import sha256
from pathlib import Path
import sys
from zipfile import ZipFile


def verify(package):
    pins = Path(__file__).with_name('runtime-assets.sha256').read_text(encoding='utf-8')
    expected = {}
    for line in pins.splitlines():
        digest, path, origin = line.split('  ')
        if Path(path).name != Path(origin).name or 'assets/' + path in expected:
            raise ValueError(f'Invalid Symbian asset mapping: {path}')
        expected['assets/' + path] = digest
    if len(expected) != 48:
        raise ValueError('Review the Symbian asset inventory')
    # GeneralUser GS has its own packaging, source and licence checks.
    actual = Counter(name for name in package.namelist()
                     if name.startswith(('assets/patch/', 'assets/compat/', 'assets/resources/'))
                     and not name.endswith('/') and name != 'assets/resources/generaluser-gs.sf2')
    if actual != Counter(expected.keys()):
        missing = sorted(expected.keys() - actual.keys())
        extra = sorted(name for name, count in actual.items() if count != 1 or name not in expected)
        raise ValueError(f'Symbian asset inventory: {len(missing)} missing {missing[:3]}, '
                         f'{len(extra)} unexpected or duplicate {extra[:3]}')
    for name, digest in expected.items():
        if sha256(package.read(name)).hexdigest() != digest:
            raise ValueError(f'Changed Symbian asset: {name}')


if __name__ == '__main__':
    with ZipFile(sys.argv[1]) as apk:
        verify(apk)
    print('Verified all 48 Symbian runtime assets')
