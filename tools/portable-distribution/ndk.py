#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inventory Android Clang links in the isolated portable debug build."""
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
OSP_ARCHIVES = {
    'libosp_machine.a': 'osp',
    'dynarmic/src/dynarmic/libdynarmic.a': 'dynarmic',
    'dynarmic/externals/mcl/src/libmcl.a': 'mcl',
    'dynarmic/externals/fmt/libfmt.a': 'fmt',
}

INDIRECT = {
    'libabyssbada_osp.so': ('cmake', 'clang++'),
    'libabysspocketpc_portable.so': ('rustc', 'aarch64-linux-android29-clang'),
    'libabyssgizmondo_portable.so': ('rustc', 'aarch64-linux-android29-clang'),
}


class LinkInventoryError(ValueError):
    """A bounded diagnostic safe to print before the link workspace disappears."""


def _input_label(value):
    # Treat LLD text as untrusted. Never echo a path, command, or arbitrary malformed row.
    name = value.rsplit('/', 1)[-1]
    if len(name) <= 80 and re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_.+-]*\.(?:a|rlib|o|bc|lds?|so(?:\.[0-9]+)*)', name):
        return name
    return f'<redacted:{len(value)} chars>'


def _rejected_trace_label(line):
    # An unsupported member spelling can still identify a useful archive.
    prefix, marker, tail = line.rpartition('.a(')
    if marker:
        length = len(tail.removesuffix(')'))
        return f"{_input_label(prefix + '.a')} malformed_member_chars={length}"
    return _input_label(line)


def _count(value):
    # Bound even a sum larger than Python's integer-to-string conversion limit.
    return str(value) if abs(value) < 10**9 else '<large>'


def _failure(product, reason, stats_lines='?', trace_lines='?', detail=''):
    message = (f'NDK link product={_input_label(product)}: {reason} '
               f'stats_lines={stats_lines} trace_lines={trace_lines} {detail}')
    return LinkInventoryError(message.rstrip()[:480])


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


def inventory(toolchain, product, stats, trace, *, resolve_archive=archive_name):
    """Join LLD archive counts to member names. Repeated -l options can report the same file twice."""
    rows = stats.splitlines()
    lines = trace.splitlines()

    def failure(reason, detail):
        return _failure(product, reason, len(rows), len(lines), detail)

    def archive(name, position, evidence):
        try:
            file = Path(name).resolve(strict=True)
            key, component = resolve_archive(file, toolchain, product)
            return file, key, component
        except (OSError, RuntimeError, ValueError) as exc:
            reason = 'Unexpected static archive' if isinstance(exc, ValueError) else 'Cannot resolve archive'
            raise failure(reason, f'{position} input={_input_label(name)} {evidence}') from None

    if not rows or rows[0] != 'members\textracted\tarchive':
        raise failure('Missing LLD archive statistics', 'stats[1] expected=members/extracted/archive')
    counts = Counter()
    archives = {}
    for index, row in enumerate(rows[1:], 2):
        position = f'stats[{index}]'
        fields = row.split('\t')
        if len(fields) != 3:
            detail = f'{position} fields={len(fields)} chars={len(row)}'
            if len(fields) >= 3:
                detail += ' input=' + _input_label(fields[2])
            raise failure('Invalid archive row', detail)
        size, used, name = fields
        try:
            size, used = int(size), int(used)
        except ValueError:
            raise failure('Invalid archive counts', f'{position} input={_input_label(name)}') from None
        evidence = f'members={_count(size)} extracted={_count(used)}'
        file, key, component = archive(name, position, evidence)
        try:
            if not 0 <= used <= size or not file.is_file():
                raise failure('Invalid archive row', f'{position} input={_input_label(name)} {evidence}')
            if key not in archives:
                archives[key] = dict(component=component, sha256=digest(file), members=size, extracted=[])
        except OSError:
            raise failure('Cannot read archive', f'{position} input={_input_label(name)} {evidence}') from None
        if archives[key]['members'] != size:
            raise failure('Inconsistent archive size', f'{position} input={_input_label(name)} {evidence}')
        counts[key] += used

    ndk_files = {}
    objects = []
    for index, line in enumerate(lines, 1):
        position = f'trace[{index}]'
        member = re.fullmatch(r'(.+\.(?:a|rlib))\(([^()/\\\t]+)\)', line)
        if member:
            evidence = 'member=' + _input_label(member[2])
            _, key, _ = archive(member[1], position, evidence)
            if key not in archives:
                raise failure('Archive missing from LLD statistics',
                              f'{position} input={_input_label(key)} {evidence}')
            archives[key]['extracted'].append(member[2])
            continue
        try:
            file = Path(line).resolve()
            if file.is_relative_to(toolchain) and file.suffix in ('.o', '.so'):
                ndk_files[file.relative_to(toolchain).as_posix()] = digest(file)
                continue
        except (OSError, RuntimeError, ValueError):
            raise failure('Cannot read link input', f'{position} input={_rejected_trace_label(line)}') from None
        if file.suffix == '.o' and not file.name.startswith('crt'):
            # The driver may already have removed temporary objects compiled in this invocation.
            objects.append(file.name)
        else:
            raise failure('Unexpected link input', f'{position} input={_rejected_trace_label(line)}')
    for key, entry in archives.items():
        traced = len(entry['extracted'])
        if counts[key] != traced:
            detail = f'input={_input_label(key)} extracted={_count(counts[key])} traced={traced}'
            raise failure('Incomplete archive member trace', detail)
    if not objects or not any(name.endswith('.o') for name in ndk_files):
        startup = sum(name.endswith('.o') for name in ndk_files)
        raise failure('Missing direct or NDK startup objects', f'direct={len(objects)} startup={startup}')
    return dict(archives=archives, ndkInputs=ndk_files, objects=objects)


def write_json(dest, fields):
    with dest.open('x', encoding='utf-8') as stream:
        json.dump(fields, stream, sort_keys=True, indent=2)
        stream.write('\n')


def traced_link(driver, args, toolchain, stats, product, *, resolve_archive=archive_name):
    try:
        trace = subprocess.run([driver, '-Xlinker', '--trace', '-Xlinker', '--print-archive-stats=' + str(stats),
                                *args], stdout=subprocess.PIPE, check=True, text=True).stdout
    except UnicodeDecodeError as exc:
        try:
            size = stats.stat().st_size
        except OSError:
            size = '?'
        detail = f'trace_offset={exc.start} stats_bytes={size}'
        raise _failure(product, 'Cannot decode LLD trace', detail=detail) from None
    try:
        rows = stats.read_text()
    except (OSError, UnicodeDecodeError):
        raise _failure(product, 'Cannot read LLD statistics', trace_lines=len(trace.splitlines())) from None
    return inventory(toolchain, product, rows, trace, resolve_archive=resolve_archive)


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
            try:
                inputs = traced_link(driver, args, toolchain, Path(work) / 'stats', binary.name)
            except LinkInventoryError as error:
                print(error, file=sys.stderr, flush=True)
                raise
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


def project_component(via, product, key):
    if via == 'cmake' and key.startswith('bada/'):
        return OSP_ARCHIVES.get(key.removeprefix('bada/'))
    if via == 'rustc':
        if key == 'wince/native/libwince_sky.a':
            return 'sky'
        if key == 'wince/native/libxmp-lite.a' and product == 'libabysspocketpc_portable.so':
            return 'libxmp-lite'
        match = re.fullmatch(r'(rustlib|cargo)/lib([a-zA-Z0-9_]+)-[0-9a-f]+\.rlib', key)
        if match:
            return ('cargo/' if match[1] == 'cargo' else 'rust/') + match[2]
    return RUNTIMES.get(Path(key).name)


def valid_product(name, fields):
    if not (fields.get('ndkInputs') and fields.get('objects')
            and re.fullmatch('[0-9a-f]{64}', fields.get('sha256', ''))):
        return False
    if name not in INDIRECT:
        return fields.get('driver') in DRIVERS and 'via' not in fields
    via = fields.get('via')
    if ((via, fields.get('driver')) != INDIRECT[name]
            or not re.fullmatch('[0-9a-f]{64}', fields.get('unstrippedSha256', ''))):
        return False
    archives = fields.get('archives', {})
    if not isinstance(archives, dict) or not archives:
        return False
    for key, entry in archives.items():
        if (key.startswith('/') or '..' in key.split('/') or not entry.get('component')
                or not re.fullmatch('[0-9a-f]{64}', entry.get('sha256', ''))
                or not isinstance(entry.get('members'), int) or entry['members'] < 0
                or not isinstance(entry.get('extracted'), list)):
            return False
        origin = key
        if key.startswith('rustc/'):
            lib = key.removeprefix('rustc/')
            origin = entry.get('source')
            if (via != 'rustc' or origin not in ('cargo/' + lib, 'rustlib/' + lib)
                    or not re.fullmatch('[0-9a-f]{64}', entry.get('sourceSha256', ''))):
                return False
        if project_component(via, name, origin) != entry['component']:
            return False
    if via == 'cmake':
        return all('bada/' + lib in archives for lib in OSP_ARCHIVES) and all(
            archives['bada/' + lib]['extracted'] for lib in ('libosp_machine.a', 'dynarmic/src/dynarmic/libdynarmic.a'))
    # The CPU is either a direct native archive or bundled into pocket-cpu.
    return any(a['component'] in ('sky', 'cargo/pocket_cpu') and a['extracted'] for a in archives.values())


def packaged_links(reports, names, apk):
    if reports.is_symlink() or {p.name for p in reports.iterdir()} != {lib + '.json' for lib in names}:
        raise ValueError('Unexpected native link inventory')
    products = {}
    for name in sorted(names):
        record = reports / (name + '.json')
        if record.is_symlink() or not record.is_file():
            raise ValueError(f'Invalid report for {name}')
        fields = json.loads(record.read_bytes())
        path = 'lib/arm64-v8a/' + name
        if (not valid_product(name, fields)
                or apk.namelist().count(path) != 1 or sha256(apk.read(path)).hexdigest() != fields['sha256']):
            raise ValueError(f'APK and native link do not match for {name}')
        products[name] = fields
    return products


def verify(source, dest, kit):
    sys.path.insert(0, str(ROOT / 'tools'))
    import portable_cores as cores
    toolchain = check_ndk(Path(os.environ['ANDROID_NDK_HOME']).resolve(strict=True))
    native = set(cores.selections()) - cores.JAVA_ONLY
    with ZipFile(source) as apk:
        products = packaged_links(ROOT / 'build/ndk-links', {cores.library(c) for c in native}, apk)
        notice = 'assets/licenses/nokiageos-portable.txt'
        grants = llvm_notices(ROOT / 'build/portable/nokiageos', cores.geos_inputs.manifest(), apk.read(notice))
    tools = {tool: digest(toolchain / 'bin' / tool) for tool in ('clang', 'ld.lld', 'llvm-strip', 'llvm-ar')}
    write_json(dest, dict(ndk=NDK, tools=tools, products=products, apkSha256=digest(source),
                          portableKitSha256=kit, notice=notice, grants=grants, separate=[]))


if __name__ == '__main__':
    if sys.argv[1] == 'verify':
        verify(Path(sys.argv[2]), Path(sys.argv[3]), sys.argv[4])
    else:
        try:
            link(Path(sys.argv[1]), sys.argv[2:])
        except LinkInventoryError:
            # The bounded message was already flushed while the workspace existed.
            sys.exit(1)
