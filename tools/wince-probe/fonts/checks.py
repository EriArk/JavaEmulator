#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise rejection paths with verified local inputs and disposable mutations."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

import verify


def reject(reason, check, *args):
    try:
        check(*args)
    except ValueError as exc:
        if reason not in str(exc):
            raise
        return
    raise AssertionError(f'{check.__name__} did not reject {reason}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('kit', type=Path)
    parser.add_argument('references', type=Path)
    parser.add_argument('materials', type=Path)
    parser.add_argument('notice', type=Path)
    args = parser.parse_args()
    fonts = verify.kit_fonts(args.kit)
    verify.compare('encoded character counts', verify.check_metadata(fonts), (846, 835))
    verify.check_references(args.references, fonts)
    verify.check_materials(args.materials, fonts)
    verify.check_notice(args.notice, fonts)

    scratch = Path(__file__).resolve().parents[3] / 'build/continuation-wince'
    scratch.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=scratch, prefix='font-check-') as tmp:
        root = Path(tmp)
        folder = root / verify.FONTS
        folder.mkdir(parents=True)
        renderer = verify.KERNEL + 'src/text.rs'
        (root / renderer).parent.mkdir()
        (root / renderer).write_bytes((args.kit / renderer).read_bytes())
        for name, data in fonts.items():
            (folder / name).write_bytes(data)
        for name in verify.WINE_SOURCE:
            (root / name).parent.mkdir(parents=True, exist_ok=True)
            (root / name).write_bytes((args.kit / name).read_bytes())
        verify.kit_fonts(root)
        for name in verify.WINE_SOURCE:
            data = (root / name).read_bytes()
            (root / name).write_bytes(data[:-1])
            reject('SHA-256 mismatch', verify.kit_fonts, root)
            (root / name).write_bytes(data)
        for name in ('WineTahoma.ttf', 'WineTahoma-Bold.sfd', 'LICENSE-Liberation.txt'):
            (folder / name).write_bytes(fonts[name][:-1])
            reject('SHA-256 mismatch', verify.kit_fonts, root)
            (folder / name).write_bytes(fonts[name])
        extra = folder / 'extra.ttf'
        extra.write_bytes(b'')
        reject('Unexpected font inventory', verify.kit_fonts, root)
        extra.unlink()
        (folder / 'README.txt').unlink()
        reject('Unexpected font inventory', verify.kit_fonts, root)
        bad = root / 'bad'
        bad.write_bytes(b'invalid')
        reject('SHA-256 mismatch', verify.check_debian, bad, fonts)
        reject('SHA-256 mismatch', verify.check_notice, bad, fonts)

    swapped = {**fonts, 'LiberationSans-Bold.ttf': fonts['LiberationSans-Regular.ttf']}
    reject('LiberationSans-Bold.ttf', verify.check_debian, args.references / 'liberation.deb', swapped)
    wrong = {**fonts, 'WineTahoma-Bold.sfd': fonts['WineTahoma-Regular.sfd']}
    reject('tahomabd.sfd', verify.check_references, args.references, wrong)
    altered = {**fonts, 'LICENSE-Bitstream-Vera.txt': b'incomplete'}
    reject('Bitstream Vera grant', verify.check_materials, args.materials, altered)
    reject('one complete notice', verify.check_notice, args.notice, altered)
    bold = fonts['WineTahoma-Bold.sfd']
    changed = bold.replace(b'Width: 1304\n', b'Width: 1303\n', 1)
    reject('advance mismatch', verify.check_metadata, {**fonts, 'WineTahoma-Bold.sfd': changed})
    changed = bold.replace(b'either version 2.1', b'changed grant')
    reject('Wine attribution', verify.check_metadata, {**fonts, 'WineTahoma-Bold.sfd': changed})
    print('Verified originals and rejected 15 invalid cases')


if __name__ == '__main__':
    main()
