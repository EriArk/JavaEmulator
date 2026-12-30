#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Capture the final OSP and WinCE links while the drivers' temporary inputs still exist."""
import os
import json
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory

import ndk

TARGET = 'aarch64-linux-android'
CAPTURE = 'link-inputs.json'


def archive_resolver(work, rustlib, reduced):
    deps = work / 'target' / TARGET / 'release/deps'

    def resolve(path, toolchain, product):
        if path.is_relative_to(toolchain):
            return ndk.archive_name(path, toolchain, product)
        if ndk.INDIRECT[product][0] == 'cmake':
            key = path.relative_to(work).as_posix()
            if key in ndk.OSP_ARCHIVES:
                return 'bada/' + key, ndk.OSP_ARCHIVES[key]
        else:
            if path.parent == work / 'native':
                if path.name == 'libwince_sky.a':
                    return 'wince/native/' + path.name, 'sky'
                if path.name == 'libxmp-lite.a' and product == 'libabysspocketpc_portable.so':
                    return 'wince/native/' + path.name, 'libxmp-lite'
            match = re.fullmatch(r'lib([a-zA-Z0-9_]+)-[0-9a-f]+\.rlib', path.name)
            if match and path.parent == rustlib:
                return 'rustlib/' + path.name, 'rust/' + match[1]
            if match and path.parent == deps:
                return 'cargo/' + path.name, 'cargo/' + match[1]
            if (match and path.parent.parent == work / 'compiler-tmp'
                    and re.fullmatch('rustc[0-9a-zA-Z]+', path.parent.name)):
                # ThinLTO already consumed the Rust code. Only accept a
                # temporary archive traceable to one original dependency.
                parents = [(label, folder / path.name) for label, folder in [('cargo', deps), ('rustlib', rustlib)]
                           if (folder / path.name).is_file() and (folder / path.name).resolve().parent == folder]
                if len(parents) == 1:
                    label, original = parents[0]
                    key = 'rustc/' + path.name
                    if reduced.setdefault(key, (path, label, original))[0] == path:
                        return key, ('cargo/' if label == 'cargo' else 'rust/') + match[1]
        raise ValueError('Unrecognized project archive')
    return resolve


def bind_reduced_archives(archives, reduced, ar):
    """Verify the actual temporary members before rustc removes the files."""
    for key, (path, label, original) in reduced.items():
        def members(archive):
            return subprocess.check_output([ar, 't', archive], text=True).splitlines()

        names = members(path)
        available = members(original)
        if not names or len(names) != archives[key]['members'] or len(names) != len(set(names)):
            raise ValueError('Inconsistent temporary rlib')
        for name in names:
            if (not re.fullmatch(r'[a-zA-Z0-9_][a-zA-Z0-9_.+-]*', name) or available.count(name) != 1
                    or subprocess.check_output([ar, 'p', path, name]) != subprocess.check_output([ar, 'p', original, name])):
                raise ValueError('Temporary rlib member differs from its dependency')
        archives[key].update(source=label + '/' + original.name, sourceSha256=ndk.digest(original))


def capture(via, work, driver, args):
    if not os.environ.get('ABYSSME_NDK_REPORTS') or args.count('-o') != 1 or '-shared' not in args:
        raise ValueError('Expected one isolated shared-library link')
    names = [n for n, pair in ndk.INDIRECT.items() if pair == (via, driver.name)
             and '-Wl,-soname,' + n in args]
    if len(names) != 1:
        raise ValueError('Unexpected link target or driver')
    name = names[0]
    toolchain = ndk.check_ndk(Path(os.environ['ANDROID_NDK_HOME']).resolve(strict=True))
    if driver.parent.resolve() != toolchain / 'bin':
        raise ValueError('Driver and ANDROID_NDK_HOME disagree')
    binary = Path(args[args.index('-o') + 1])
    if (not binary.resolve().is_relative_to(work) or binary.exists() or binary.is_symlink()
            or (work / CAPTURE).exists()):
        raise ValueError('Expected a fresh product in the isolated work area')
    rustlib = None
    reduced = {}
    if via == 'rustc':
        # rustc can remove temporary inputs as soon as its linker returns.
        env = {k: v for k, v in os.environ.items() if k not in ('CARGO_MAKEFLAGS', 'MAKEFLAGS', 'MFLAGS')}
        path = subprocess.check_output(['rustc', '--print', 'target-libdir', '--target', TARGET], text=True, env=env)
        rustlib = Path(path.strip()).resolve(strict=True)
    with TemporaryDirectory(dir=work) as temporary:
        data = ndk.traced_link(driver, args, toolchain, Path(temporary) / 'stats', name,
                               resolve_archive=archive_resolver(work, rustlib, reduced))
    bind_reduced_archives(data['archives'], reduced, toolchain / 'bin/llvm-ar')
    ndk.write_json(work / CAPTURE, dict(product=name, via=via, driver=driver.name,
                                       unstrippedSha256=ndk.digest(binary), **data))


def finish(work, original, stripped):
    """Tie the compiler's output to the input of llvm-strip and the actual packaged library."""
    data = json.loads((work / CAPTURE).read_bytes())
    name = data.pop('product')
    if (name != stripped.name or name not in ndk.INDIRECT or original.is_symlink() or stripped.is_symlink()
            or not original.resolve().is_relative_to(work) or not stripped.resolve().is_relative_to(work)
            or data['unstrippedSha256'] != ndk.digest(original)):
        raise ValueError('The original link and strip input differ')
    data['sha256'] = ndk.digest(stripped)
    if not ndk.valid_product(name, data):
        raise ValueError('Incomplete indirect link inventory')
    ndk.write_json(Path(os.environ['ABYSSME_NDK_REPORTS']) / (name + '.json'), data)


if __name__ == '__main__':
    action, root, *rest = sys.argv[1:]
    base = Path(root).resolve(strict=True)
    if action == 'finish':
        finish(base, *map(Path, rest))
    elif action in ('cmake', 'rustc'):
        try:
            capture(action, base, Path(rest[0]), rest[1:])
        except ndk.LinkInventoryError as error:
            print(error, file=sys.stderr, flush=True)
            sys.exit(1)
    else:
        sys.exit('Expected cmake, rustc or finish')
