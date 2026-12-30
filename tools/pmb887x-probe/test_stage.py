#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the package gate with generated metadata, never cross-built objects."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import sys
import tempfile
from unittest.mock import patch

import check

sys.path.insert(0, str(check.ENGINE))
import sources
import receipt


def reject(action):
    try:
        action()
    except (OSError, ValueError):
        return
    raise AssertionError('Invalid input passed verification')


def report(name, needed=()):
    kind = 'EXEC' if name == check.PARENT else 'DYN'
    result = f'Class: ELF64\nMachine: AArch64\nType: {kind}\n  LOAD 0 0 0 0 0 R E 0x10000\n'
    if name == check.RUNNER:
        result += '[Requesting program interpreter: /lib/ld-linux-aarch64.so.1]\n'
    if name in check.ALLOWED:
        result += f'(SONAME) Library soname: [{name}]\n'
    return result + ''.join(f'(NEEDED) Shared library: [{dep}]\n' for dep in needed)


def exercise_receipt(stage):
    """Use the reduced interface manifests and small synthetic build reports."""
    work = stage.parents[1]
    for name in receipt.REPORTS:
        (work / name).parent.mkdir(exist_ok=True, parents=True)
        (work / name).write_text('synthetic build report\n')
    (work / 'out/pmb-inputs.txt').write_text('main.o\n')
    (work / 'out/compile_commands.json').write_text(json.dumps([{
        'directory': str(work.resolve() / 'out'), 'file': '../clean/qemu/system/main.c', 'output': 'main.o'}]))
    (work / 'out/pmb-objects.tsv').write_text('system/main.c\tmain.o\n')
    (work / 'out/pmb-link.json').write_text(json.dumps({
        'qemu-system-arm': 'gcc -o qemu-system-arm main.o -Wl,-z,max-page-size=65536'}))
    packages = work / 'packages.tsv'
    packages.write_text('libc6:arm64\t1\tglibc\t1\n')
    reports = work / 'PMB-BUILD.json'
    locks = {k: check.digest(work / 'clean' / (k + '.tsv')) for k in sources.PINS}
    pin, image = 'a' * 64, 'sha256:' + 'b' * 64
    # The small q.tsv is deliberately not accepted as the full build.
    reject(lambda: receipt.receipt(work, pin, image))
    with patch.object(sources, 'LOCK', locks):
        data = receipt.receipt(work, pin, image)
        link = work / 'out/pmb-link.json'
        assert data['reports']['out/pmb-link.json'] == check.digest(link)
        reports.write_text(json.dumps(data))
        receipt.verify(stage, reports, pin)
        reports.write_text(json.dumps({**data, 'format': 'abyssme-pmb-linux-1'}))
        reject(lambda: receipt.verify(stage, reports, pin))
        incomplete = dict(data['reports'])
        del incomplete['out/pmb-link.json']
        reports.write_text(json.dumps({**data, 'reports': incomplete}))
        reject(lambda: receipt.verify(stage, reports, pin))
        for path, old, new in [(link, 'main.o', 'extra.o'),
                               (work / 'out/pmb-objects.tsv', 'main.c', 'stale.c')]:
            original = path.read_text()
            path.write_text(original.replace(old, new))
            reject(lambda: receipt.receipt(work, pin, image))
            path.write_text(original)
        db = work / 'out/compile_commands.json'
        original = db.read_text()
        db.write_text(json.dumps(json.loads(original) * 2))
        reject(lambda: receipt.receipt(work, pin, image))
        db.write_text(original)
        reports.write_text(json.dumps(data))
        reject(lambda: receipt.verify(stage, reports, 'b' * 64))
        for name in ('stage', 'libraries', 'reports', 'manifests'):
            reports.write_text(json.dumps({**data, name: {}}))
            reject(lambda: receipt.verify(stage, reports, pin))
        packages.write_text('libc6:arm64\t1\tglibc\t2\n')
        reject(lambda: receipt.receipt(work, pin, image))
        (work / 'out/parent.o').unlink()
        reject(lambda: receipt.receipt(work, pin, image))
    print('Simulated Linux build record accepted, 13 provenance mismatches refused')


def test(folder):
    runner, loader, parent = check.RUNNER, check.LOADER, check.PARENT
    libc = 'libc.so.6'
    descriptions = {runner: report(runner, [libc]), loader: report(loader),
                    parent: report(parent), libc: report(libc, [loader])}
    reports = {check.library(name): text for name, text in descriptions.items()}

    def fake_readelf(args, **kwargs):
        assert args[0] == 'readelf'
        return reports[args[-1].name]

    def strip(args, **kwargs):
        assert args[:3] == ['aarch64-linux-gnu-strip', '--strip-unneeded', '-o']
        if args[-1].name == runner:
            args[-2].write_bytes(check.MARKER + b'\0ABYSSME_PMB_ROM_DIR\0')
        else:
            args[-2].write_bytes(b'stand-in')

    def verify():
        assert check.verify(folder) == (4, 45)

    with patch.object(check.subprocess, 'check_output', fake_readelf), \
            patch.object(check.subprocess, 'run', strip), \
            patch.object(check, 'owner', return_value=('libc6:arm64\t1\tglibc\t1', b'notice ' * 20)):
        check.pack(folder, Path(runner), Path(parent))
        verify()
        exercise_receipt(folder)
        packaged = check.apk_files(folder)
        assert len(packaged) == 49 and {f'lib/arm64-v8a/{n}' for n in reports} <= packaged.keys()
        assert all(n.startswith(('assets/', 'lib/arm64-v8a/')) for n in packaged)
        reject(lambda: check.pack(folder, Path(runner), Path(parent)))
        for extra in ['assets/pmb887x/reference.properties', 'assets/licenses/pmb887x.txt',
                      'assets/pmb887x/0602.prom', 'jniLibs/arm64-v8a/libpmb_qemu_system_arm.so']:
            path = folder / extra
            path.write_bytes(b'unexpected')
            reject(verify)
            path.unlink()
        binary = folder / check.LIBS / check.library(runner)
        extra = folder / 'assets/linked'
        extra.symlink_to(binary)
        reject(verify)
        extra.unlink()
        for part in [check.MAPPING, check.INDEX, check.NOTICES / 'NOTICE.txt', 'assets/pmb887x/roms.properties',
                     check.NOTICES / 'debian/libc.so.6.txt', 'assets/pmb887x/board/siemens-cx70.toml',
                     check.LIBS / check.library(libc), check.LIBS / check.library(runner)]:
            path = folder / part
            original = path.read_bytes()
            path.write_bytes(original + b'modified')
            reject(verify)
            path.write_bytes(original)
        # Even a newly indexed private executable must fail.
        index = folder / check.INDEX
        old = binary.read_bytes()
        listing = index.read_text()
        for private in (b'old', old + b'PMB887X_WAIT_FOR_SERIAL'):
            binary.write_bytes(private)
            index.write_text(listing.replace(sha256(old).hexdigest(), sha256(private).hexdigest()))
            reject(verify)
        binary.write_bytes(old)
        index.write_text(listing)
        for name, before, after in [
                (runner, 'AArch64', 'x86_64'), (runner, '0x10000', '0x1000'), (runner, 'ELF64', 'ELF32'),
                (parent, 'EXEC', 'DYN'), (libc, libc, 'unexpected'), (runner, 'DYN', 'DYN\n(RUNPATH)'),
                (runner, ' R E ', ' RWE '), (loader, 'DYN', 'DYN\n(TEXTREL)'),
                (runner, '/lib/', '/other/'), (runner, libc, '../extra'), (runner, 'DYN', 'DYN\n(NEEDED) [libz.so.1]')]:
            reports[check.library(name)] = descriptions[name].replace(before, after)
            reject(verify)
            reports[check.library(name)] = descriptions[name]
    print('Generated readelf reports and stage passed, 27 invalid stage cases refused')


def main(cache):
    plan = sources.inventory(cache, False)
    assert sum(len(rows) for rows in plan.values()) == 6954
    qemu = {name for name, *_ in plan['q']}
    assert {'linux-user/include/host/aarch64/host-signal.h', 'common-user/host/aarch64/safe-syscall.inc.S',
            'linux-headers/asm-arm64/kvm.h', 'tests/docker/docker.py'} <= qemu
    assert {'python/VERSION', 'rust/Kconfig', 'rust/hw/Kconfig',
            'rust/hw/char/Kconfig', 'rust/hw/timer/Kconfig'} <= qemu
    cores = cache / 'q/target/xtensa/cores.list'
    assert all('target/xtensa/' + name in qemu for name in cores.read_text().splitlines())
    for path in sources.EXCLUDED | {'pc-bios/bios.bin', 'pc-bios/edk2-arm-code.fd.bz2', 'roms/submodule'}:
        assert not sources.select('q', path)
    assert not sources.select('b', 'rom/dsp/0602-data-rom.bin')
    assert not sources.select('b', 'boot/fixture.bin')
    with tempfile.TemporaryDirectory(dir=cache.resolve().parent) as tmp:
        root = Path(tmp)
        # Exercise upstream drift, file corruption and no-follow behavior in isolation.
        data = json.loads((cache / 'qtree.json').read_bytes())
        first = next(entry for entry in data['tree'] if entry['path'] == 'configure')
        first['sha'] = '0' * 40
        (root / 'qtree.json').write_text(json.dumps(data))
        reject(lambda: sources.inventory(root, False))
        row = next(r for r in plan['q'] if r[0] == 'configure')
        (root / 'q').mkdir()
        changed = root / 'q/configure'
        changed.write_bytes(b'changed')
        reject(lambda: sources.read_source(root, 'q', row, False))
        changed.unlink()
        changed.symlink_to(cache.resolve() / 'q/configure')
        reject(lambda: sources.read_source(root, 'q', row, False))
        sources.prepare(cache, root / 'clean', plan, interfaces=True)
        for name in ('meson.build', 'ui/meson.build', sources.PMB + 'meson.build'):
            data = (root / 'clean/qemu' / name).read_text()
            assert data.startswith('# AbyssME 2026-12-30') and data.count('# AbyssME 2026-12-30') == 1
        test(root / 'clean/stage')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('cache', type=Path)
    main(parser.parse_args().cache)
