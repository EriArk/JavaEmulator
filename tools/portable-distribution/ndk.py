#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inventory the direct Android Clang links in the isolated portable debug build."""
from collections import Counter
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
NDK = '28.2.13676358'
TOOLCHAIN = 'toolchains/llvm/prebuilt/linux-x86_64'
DRIVERS = {'aarch64-linux-android29-clang', 'aarch64-linux-android29-clang++'}
RUNTIMES = {
    'libclang_rt.builtins-aarch64-android.a': 'compiler-rt',
    'libc++_static.a': 'libcxx',
    'libc++abi.a': 'libcxxabi',
    'libunwind.a': 'libunwind',
}
OTHER_LINKS = {'bada', 'pocketpc', 'gizmondo'}  # CMake and rustc


def digest(path):
    with path.open('rb') as stream:
        result = sha256()
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            result.update(block)
        return result.hexdigest()


def check_ndk(ndk):
    properties = (ndk / 'source.properties').read_text()
    if re.findall(r'(?m)^Pkg\.Revision[ \t]*=[ \t]*(\S+)[ \t]*$', properties) != [NDK]:
        raise ValueError(f'Expected NDK {NDK}')
    return ndk / TOOLCHAIN


def archive_name(file, toolchain, product):
    if file.is_relative_to(toolchain) and file.name in RUNTIMES:
        return file.relative_to(toolchain).as_posix(), RUNTIMES[file.name]
    if product == 'libdidj_run.so' and file.name == 'libGL.a':
        # Didj compiles gl4es under its own temporary tree before invoking Clang.
        path = file.relative_to((ROOT / 'build').resolve())
        if re.fullmatch(r'\.didj-portable\.\w+/prepared/sources/gl4es/lib/libGL\.a', path.as_posix()):
            return 'didj/gl4es/lib/libGL.a', 'gl4es'
    raise ValueError(f'Unexpected static archive for {product}: {file}')


def inventory(toolchain, product, stats, trace):
    """Join LLD archive counts to member names. Repeated -l options can report the same file twice."""
    rows = stats.splitlines()
    if not rows or rows[0] != 'members\textracted\tarchive':
        raise ValueError('Missing LLD archive statistics')
    counts = Counter()
    archives = {}
    for row in rows[1:]:
        size, used, name = row.split('\t')
        file = Path(name).resolve(strict=True)
        key, component = archive_name(file, toolchain, product)
        if not 0 <= int(used) <= int(size) or not file.is_file():
            raise ValueError(f'Invalid archive row: {row}')
        if key not in archives:
            archives[key] = dict(component=component, sha256=digest(file), members=int(size), extracted=[])
        if archives[key]['members'] != int(size):
            raise ValueError(f'Inconsistent archive size: {key}')
        counts[key] += int(used)

    ndk_files = {}
    objects = []
    for line in trace.splitlines():
        member = re.fullmatch(r'(.+\.a)\(([^()/\\\t]+)\)', line)
        if member:
            key, _ = archive_name(Path(member[1]).resolve(strict=True), toolchain, product)
            if key not in archives:
                raise ValueError(f'Archive missing from LLD statistics: {key}')
            archives[key]['extracted'].append(member[2])
            continue
        file = Path(line).resolve()
        if file.is_relative_to(toolchain) and file.suffix in ('.o', '.so'):
            ndk_files[file.relative_to(toolchain).as_posix()] = digest(file)
        elif file.suffix == '.o' and not file.name.startswith('crt'):
            # The driver may already have removed temporary objects compiled in this invocation.
            objects.append(file.name)
        else:
            raise ValueError(f'Unexpected link input: {line}')
    for key, entry in archives.items():
        if counts[key] != len(entry['extracted']):
            raise ValueError(f'Incomplete archive member trace: {key}')
    if not objects or not any(name.endswith('.o') for name in ndk_files):
        raise ValueError('Missing direct or NDK startup objects')
    return dict(archives=archives, ndkInputs=ndk_files, objects=objects)


def write_json(dest, fields):
    with dest.open('x', encoding='utf-8') as stream:
        json.dump(fields, stream, sort_keys=True, indent=2)
        stream.write('\n')


def link(driver, args):
    if driver.name not in DRIVERS or args[-2] != '-o' or args.count('-o') != 1:
        raise ValueError('Expected a single Android Clang link ending in -o OUTPUT')
    binary = Path(args[-1])
    log = os.environ.get('ABYSSME_NDK_REPORTS')
    if not log:
        subprocess.run([driver, *args], check=True)
    else:
        toolchain = check_ndk(Path(os.environ['ANDROID_NDK_HOME']).resolve(strict=True))
        if driver.parent.resolve() != toolchain / 'bin':
            raise ValueError('Driver and ANDROID_NDK_HOME disagree')
        receipt = Path(log) / (binary.name + '.json')
        if receipt.exists() or binary.exists() or binary.is_symlink():
            raise ValueError(f'Refusing a repeated Android link for {binary.name}')
        with TemporaryDirectory() as work:
            stats = Path(work) / 'stats'
            trace = subprocess.run([driver, '-Xlinker', '--trace', '-Xlinker', '--print-archive-stats=' + str(stats),
                                    *args], stdout=subprocess.PIPE, check=True, text=True).stdout
            inputs = inventory(toolchain, binary.name, stats.read_text(), trace)
    subprocess.run([driver.parent / 'llvm-strip', '--strip-unneeded', binary], check=True)
    if log:
        write_json(receipt, dict(driver=driver.name, sha256=digest(binary), **inputs))


def llvm_notices(license_root, pins, notice):
    """All four grants are assembled by the GEOS recipe in this joint debug target."""
    expected = {}
    for component in sorted(set(RUNTIMES.values())):
        relative = f'llvm/{component}/LICENSE.TXT'
        path = license_root / relative
        grant = path.read_bytes()
        if (sha256(grant).hexdigest() != pins[relative] or
                relative.encode() + b'\n' + grant.replace(b'\r\n', b'\n') not in notice):
            raise ValueError(f'Missing or stale LLVM terms: {component}')
        expected[component] = pins[relative]
    return expected


def packaged_links(reports, names, apk):
    if reports.is_symlink() or {p.name for p in reports.iterdir()} != {lib + '.json' for lib in names}:
        raise ValueError('Unexpected direct link inventory')
    products = {}
    for name in sorted(names):
        record = reports / (name + '.json')
        if record.is_symlink() or not record.is_file():
            raise ValueError(f'Invalid report for {name}')
        fields = json.loads(record.read_bytes())
        path = 'lib/arm64-v8a/' + name
        if (fields['driver'] not in DRIVERS or not fields['objects'] or not fields['ndkInputs']
                or apk.namelist().count(path) != 1 or sha256(apk.read(path)).hexdigest() != fields['sha256']):
            raise ValueError(f'APK and direct link do not match for {name}')
        products[name] = fields
    return products


def verify(source, dest, kit):
    sys.path.insert(0, str(ROOT / 'tools'))
    import portable_cores as cores
    toolchain = check_ndk(Path(os.environ['ANDROID_NDK_HOME']).resolve(strict=True))
    direct = set(cores.selections()) - cores.JAVA_ONLY - OTHER_LINKS
    with ZipFile(source) as apk:
        products = packaged_links(ROOT / 'build/ndk-links', {cores.library(c) for c in direct}, apk)
        notice = 'assets/licenses/nokiageos-portable.txt'
        grants = llvm_notices(ROOT / 'build/portable/nokiageos', cores.geos_inputs.manifest(), apk.read(notice))
    tools = {tool: digest(toolchain / 'bin' / tool) for tool in ('clang', 'ld.lld', 'llvm-strip')}
    write_json(dest, dict(ndk=NDK, tools=tools, products=products, apkSha256=digest(source),
                          portableKitSha256=kit, notice=notice, grants=grants, separate=sorted(OTHER_LINKS)))


if __name__ == '__main__':
    if sys.argv[1] == 'verify':
        verify(Path(sys.argv[2]), Path(sys.argv[3]), sys.argv[4])
    else:
        link(Path(sys.argv[1]), sys.argv[2:])
