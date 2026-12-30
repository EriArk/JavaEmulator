#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Tie the Linux cross-build evidence to the exact files consumed by Android."""
import argparse
import json
from pathlib import Path
import re
import sys

import check
import configure

sys.path.insert(0, str(check.ENGINE))
import sources

REPORTS = ('packages.tsv', 'out/parent.o', 'out/compile_commands.json',
           'out/pmb-objects.tsv', 'out/pmb-commands.txt', 'out/pmb-inputs.txt',
           'out/pmb-targets.txt', 'out/pmb-dry-run.txt', 'out/pmb-link.json')
FORMAT = 'abyssme-pmb-linux-2'


def file_hash(path):
    if path.is_symlink() or not path.is_file() or not path.stat().st_size:
        raise ValueError(f'Expected a nonempty build output: {path}')
    return check.digest(path)


def files(stage):
    check.verify(stage)
    return {name.as_posix(): file_hash(stage / name) for name in sorted(check.staged_files(stage))}


def debian_packages(stage, packages=None):
    """Match each staged Debian library against the installed package inventory."""
    output = {}
    for line in (stage / check.INDEX).read_text().splitlines():
        name, _, package, version, source, revision, _ = line.split('\t')
        if name not in check.ALLOWED:
            continue
        if packages is not None and (package, version, source, revision) not in packages:
            raise ValueError(f'No matching binary and source package record for {name}')
        output[name] = dict(binary=package, version=version, source=source, sourceVersion=revision)
    return output


def validate(pin, image):
    if not re.fullmatch(r'[0-9a-f]{64}', pin) or not re.fullmatch(r'sha256:[0-9a-f]{64}', image):
        raise ValueError('Expected a pinned input kit and Linux image ID')


def receipt(work, pin, image):
    validate(pin, image)
    reports = {name: file_hash(work / name) for name in REPORTS}
    manifests = {key: file_hash(work / 'clean' / (key + '.tsv')) for key in sources.PINS}
    if manifests != sources.LOCK:
        raise ValueError('Siemens source selection changed in the cross build')
    out = (work / 'out').resolve()
    inputs = set((out / 'pmb-inputs.txt').read_text().splitlines())
    rows = configure.object_map((work / 'clean/qemu').resolve(), out, inputs)
    if configure.object_manifest(rows) != (out / 'pmb-objects.tsv').read_text():
        raise ValueError('Siemens object map differs from the compilation database')
    configure.check_link(json.loads((out / 'pmb-link.json').read_text()), inputs)
    stage = work / 'clean/stage'
    entries = files(stage)
    packages = {tuple(row.split('\t')) for row in (work / 'packages.tsv').read_text().splitlines()}
    return dict(format=FORMAT, sources=pin, image=image, manifests=manifests,
                reports=reports, stage=entries, libraries=debian_packages(stage, packages))


def verify(stage, report, pin):
    file_hash(report)
    data = json.loads(report.read_text())
    validate(pin, data['image'])
    if data['format'] != FORMAT or data['sources'] != pin or data['manifests'] != sources.LOCK:
        raise ValueError('Mismatched Siemens build inputs')
    if data['stage'] != files(stage) or data['libraries'] != debian_packages(stage):
        raise ValueError('Siemens stage differs from the Linux build record')
    reports = data['reports']
    if set(reports) != set(REPORTS) or any(not re.fullmatch(r'[0-9a-f]{64}', v) for v in reports.values()):
        raise ValueError('Incomplete Linux build evidence')
    print(f"Verified {len(data['stage'])} staged files and {len(data['libraries'])} library records")


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    commands = cli.add_subparsers(dest='command', required=True)
    create = commands.add_parser('create')
    create.add_argument('work', type=Path)
    create.add_argument('sha256')
    create.add_argument('image')
    confirm = commands.add_parser('verify')
    confirm.add_argument('stage', type=Path)
    confirm.add_argument('report', type=Path)
    confirm.add_argument('sha256')
    args = cli.parse_args()
    if args.command == 'create':
        data = receipt(args.work, args.sha256, args.image)
        with (args.work / 'PMB-BUILD.json').open('x') as out:
            json.dump(data, out, sort_keys=True, indent=2)
            out.write('\n')
    else:
        verify(args.stage, args.report, args.sha256)


if __name__ == '__main__':
    main()
