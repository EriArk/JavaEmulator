#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run a committed, unpublished ARM64 joint debug build on the maintainer's Linux builder."""
import argparse
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import shlex
import subprocess
from zipfile import BadZipFile, ZipFile, is_zipfile

from joint_apk import APP_ID, validate as validate_android

RUNNER = 'tools/remote-build/run.sh'
ARCHIVES = ('platform-inputs.zip', 'platform-sources.zip', 'portable-kit.zip', 'app.bundle')
RECEIPTS = ('BUILD-INFO.json', 'IMAGE-ID.txt', 'JOINT-CHECKOUT.txt', 'NDK-LINKS.json', 'SHA256SUMS.txt')
TRANSFER = 'JOINT-TRANSFER.json'


def require(ok, message):
    if not ok:
        raise ValueError(message)


def digest(path):
    result = sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1 << 20), b''):
            result.update(block)
    return result.hexdigest()


def git(repo, *args):
    return subprocess.check_output(['git', '--no-replace-objects', '-C', repo, *args])


def make_delta(repo, base, revision, dest):
    """Export only committed objects newer than the reviewed public prerequisite."""
    for pin in (base, revision):
        require(re.fullmatch('[0-9a-f]{40}', pin), 'Expected two full Git revisions')
    require(base != revision and git(repo, 'rev-parse', 'HEAD').decode().strip() == revision,
            'Use the current committed HEAD and its public ancestor')
    git(repo, 'merge-base', '--is-ancestor', base, revision)
    require(not dest.exists() and not dest.is_symlink(), 'Expected a new bundle path')
    git(repo, '-c', 'pack.threads=1', '-c', 'pack.window=0', '-c', 'pack.compression=1',
        'bundle', 'create', str(dest.absolute()), 'HEAD', '^' + base)
    heads = git(repo, 'bundle', 'list-heads', str(dest.absolute())).decode().splitlines()
    require(heads == [revision + ' HEAD'], 'Bundle and requested checkout differ')
    return digest(dest)


def remote(host, script, *args, **options):
    require(re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_.-]*', host), 'Expected a configured SSH alias')
    return subprocess.run(['ssh', '-T', '-oBatchMode=yes', '-oStrictHostKeyChecking=yes',
                           '-oForwardAgent=no', '-oForwardX11=no', '-oClearAllForwardings=yes',
                           '-oConnectTimeout=15', '-oServerAliveInterval=30', host,
                           shlex.join(['bash', '-ec', script, 'joint', *args])], **options)


# Use the same build account and configured root for upload, checkout and fetch.
REMOTE_ROOT = r'''
set -u
umask 077
root="${ABYSSME_BUILD_ROOT:-"$HOME/abyssme-build"}"
[[ ! -L "$root" ]] || exit 2
root=$(realpath -m "$root")
[[ "$root" != / && "$root" != "$HOME" ]] || exit 2
'''

# A failed transfer leaves no selectable archive. A second attempt never
# overwrites a prior input with different bytes at the same revision.
STAGE = REMOTE_ROOT + r'''
dir="$root/sources/joint/$1"
[[ ! -L "$root/sources" && ! -L "$root/sources/joint" && ! -L "$dir" ]] || exit 2
mkdir -p "$dir"
dst="$dir/$2"
if [[ -e "$dst" || -L "$dst" ]]; then
    [[ -f "$dst" && ! -L "$dst" && $(sha256sum <"$dst") == "$3  -" ]] || exit 2
    exit 0
fi
[[ "$4" == send ]] || exit 44
tmp=$(mktemp "$dir/.input.XXXXXXXX")
trap 'rm -f -- "$tmp"' EXIT
cat >"$tmp"
[[ $(sha256sum <"$tmp") == "$3  -" ]] || exit 2
ln "$tmp" "$dst"
'''


def stage(host, revision, name, file, pin):
    require(name in ARCHIVES and re.fullmatch('[0-9a-f]{40}', revision) and
            re.fullmatch('[0-9a-f]{64}', pin), 'Invalid input destination or digest')
    require(file.is_file() and not file.is_symlink(), f'Expected a regular file for {name}')
    result = remote(host, STAGE, revision, name, pin, 'check', stdin=subprocess.DEVNULL)
    if result.returncode == 44:
        with file.open('rb') as data:
            remote(host, STAGE, revision, name, pin, 'send', stdin=data, check=True)
    else:
        result.check_returncode()


def fetch(host, run, name, dest):
    require(re.fullmatch(r'[A-Za-z0-9_.-]+', name) and name not in ('.', '..'), 'Invalid artifact name')
    require(re.fullmatch(r'\d{8}T\d{6}Z-[a-f0-9]{12}-debug-joint', run), 'Unexpected output directory')
    script = REMOTE_ROOT + r'''
dir="$root/out/$1"
[[ ! -L "$root/out" && ! -L "$dir" && -f "$dir/$2" && ! -L "$dir/$2" ]] || exit 2
cat "$dir/$2"
'''
    with dest.open('xb') as data:
        remote(host, script, run, name, stdin=subprocess.DEVNULL, stdout=data, check=True)


def native_contract():
    from portable_kit import cores
    from importlib import import_module
    recipe = import_module('portable-distribution.ndk')
    direct = set(cores.selections()) - cores.JAVA_ONLY - recipe.OTHER_LINKS
    libraries = {cores.library(core) for core in direct}
    pins = cores.geos_inputs.manifest()
    grants = {n: pins[f'llvm/{n}/LICENSE.TXT'] for n in set(recipe.RUNTIMES.values())}
    require(len(libraries) == 14 and len(grants) == 4, 'Review the joint link inventory')
    return libraries, grants, recipe


def verify_native_receipt(ndk):
    libraries, grants, recipe = native_contract()
    require(ndk['separate'] == sorted(recipe.OTHER_LINKS) and
            ndk['notice'] == 'assets/licenses/nokiageos-portable.txt' and ndk['grants'] == grants,
            'Unexpected native component selection or LLVM grants')
    require(set(ndk['tools']) == {'clang', 'ld.lld', 'llvm-strip'} and
            all(re.fullmatch('[0-9a-f]{64}', v) for v in ndk['tools'].values()),
            'Incomplete native toolchain receipt')
    require(set(ndk['products']) == libraries, 'Unexpected direct link products')
    for name, record in ndk['products'].items():
        require(record['driver'] in recipe.DRIVERS and record['objects'] and record['ndkInputs']
                and re.fullmatch('[0-9a-f]{64}', record['sha256']), f'Incomplete link report for {name}')


def verify_download(path, info, evidence):
    require(path.stat().st_size == info['size'] and digest(path) == info['sha256'],
            'Downloaded APK does not match the build report')
    raw = (evidence / 'NDK-LINKS.json').read_bytes()
    require(sha256(raw).hexdigest() == info['ndkLinksSha256'], 'Changed native receipt during transfer')
    report = json.loads(raw)
    with ZipFile(path) as apk:
        names = apk.namelist()
        require(names.count(report['notice']) == 1, 'Missing or duplicate native runtime notices')
        for name, record in report['products'].items():
            entry = 'lib/arm64-v8a/' + name
            require(names.count(entry) == 1, f'Missing or duplicate native library {name}')
            value = sha256()
            with apk.open(entry) as stream:
                for block in iter(lambda: stream.read(1 << 20), b''):
                    value.update(block)
            require(value.hexdigest() == record['sha256'], f'Downloaded library differs from link report: {name}')


def verify_receipts(evidence, base, revision, pins):
    checkout = (evidence / 'JOINT-CHECKOUT.txt').read_text().split()
    require(checkout == [base, revision, pins[-1]], 'Unexpected builder checkout')
    info = json.loads((evidence / 'BUILD-INFO.json').read_bytes())
    expected = dict(revision=revision, target='joint', mode='debug', applicationId=APP_ID,
                    platformInputsSha256=pins[0], platformSourcesSha256=pins[1], portableKitSha256=pins[2])
    require(all(info[k] == v for k, v in expected.items()), 'Unexpected APK origin')
    require(info['production_signed'] is False and info['device_tested'] is False,
            'Unexpected signing or device claim')
    validate_android(info['android'], info['versionCode'], info['version'])
    tests = info['tests']
    require(tests['tests'] > 0 and tests['failures'] == tests['errors'] == 0, 'Builder unit tests failed')
    links = evidence / 'NDK-LINKS.json'
    ndk = json.loads(links.read_bytes())
    require(digest(links) == info['ndkLinksSha256'] and ndk['portableKitSha256'] == pins[2] and
            ndk['apkSha256'] == info['sha256'] and ndk['ndk'] == '28.2.13676358',
            'Unexpected NDK link receipt')
    verify_native_receipt(ndk)
    require(re.fullmatch(r'[A-Za-z0-9_.-]+\.apk', info['apk']) and re.fullmatch('[0-9a-f]{64}', info['sha256']),
            'Invalid APK descriptor')
    require((evidence / 'SHA256SUMS.txt').read_text().splitlines() == [info['sha256'] + '  ' + info['apk']],
            'Unexpected APK digest list')
    return info


def build(args, repo, evidence, artifacts):
    base, revision = args.base, args.revision
    bundle = Path.cwd() / 'app.bundle'
    paths = [args.pair / name for name in ARCHIVES[:2]] + [args.kit, bundle]
    for file, expected in zip(paths[:3], args.pins):
        require(file.is_file() and not file.is_symlink() and is_zipfile(file) and digest(file) == expected,
                f'Unverified local input {file.name}')
    pins = [*args.pins, make_delta(repo, base, revision, bundle)]
    for name, path, pin in zip(ARCHIVES, paths, pins):
        print('Checking', name, pin, flush=True)
        stage(args.host, revision, name, path, pin)
    script = git(repo, 'show', revision + ':' + RUNNER)
    command = 'export ABYSSME_JOINT_BASE=$1 ABYSSME_JOINT_SHA256=$2; shift 2; exec bash -s -- "$@"'
    # A dedicated script from the pinned revision avoids changing the shared server runner.
    with (evidence / 'runner.log').open('xb') as output:
        remote(args.host, command, base, pins[-1], revision, 'debug', 'joint', *pins[:3],
               input=script, stdout=output, stderr=subprocess.STDOUT, check=True)
    ticket = completed_run(args.host, base, revision, pins, evidence / 'runner.log')
    download(args.host, ticket, evidence, artifacts)


def completed_run(host, base, revision, pins, log):
    lines = log.read_text(errors='replace').splitlines()
    require(len(lines) >= 2, 'Missing joint build result')
    summary = re.fullmatch(r'Joint receipts: ([0-9a-f]{64})', lines[-2])
    path = re.fullmatch(r'Artifacts: .+/out/([^/]+)', lines[-1])
    require(summary and path, 'Builder did not return a completed joint run')
    return dict(host=host, base=base, revision=revision, run=path[1], pins=pins, receiptsSha256=summary[1])


def download(host, ticket, evidence, artifacts):
    """Collect a completed run without ever invoking its upload or build steps."""
    base, revision, run, pins = (ticket[k] for k in ('base', 'revision', 'run', 'pins'))
    require(host == ticket['host'] and re.fullmatch(r'[A-Za-z0-9_][A-Za-z0-9_.-]*', host),
            'Use the original builder alias')
    require(base != revision and all(re.fullmatch('[0-9a-f]{40}', v) for v in (base, revision)) and
            re.fullmatch(r'\d{8}T\d{6}Z-' + revision[:12] + '-debug-joint', run),
            'Unexpected joint build revision or run')
    require(isinstance(pins, list) and len(pins) == 4 and
            all(re.fullmatch('[0-9a-f]{64}', v) for v in [*pins, ticket['receiptsSha256']]),
            'Invalid joint build digests')
    # The launcher retains evidence but discards temporary and partial artifacts.
    with (evidence / TRANSFER).open('x') as out:
        json.dump(ticket, out, indent=2)
        out.write('\n')
    summary = sha256()
    for name in RECEIPTS:
        dest = evidence / name
        fetch(host, run, name, dest)
        summary.update(f'{digest(dest)}  {name}\n'.encode('ascii'))
    require(summary.hexdigest() == ticket['receiptsSha256'], 'Changed build receipts since completion')
    info = verify_receipts(evidence, base, revision, pins)
    candidate = Path.cwd() / 'candidate.apk'
    fetch(host, run, info['apk'], candidate)
    verify_download(candidate, info, evidence)
    candidate.rename(artifacts / info['apk'])
    print('Verified remote debug APK', info['apk'], info['sha256'])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--host', default='abyssdeck-server')
    parser.add_argument('--resume', type=Path, help='Download only, using the saved JOINT-TRANSFER.json')
    parser.add_argument('--base', help='Full public parent SHA')
    parser.add_argument('--revision', help='Full reviewed HEAD SHA')
    parser.add_argument('--pair', type=Path)
    parser.add_argument('--kit', type=Path)
    parser.add_argument('--pins', nargs=3, metavar=('INPUTS', 'SOURCES', 'KIT'))
    args = parser.parse_args()
    if str(Path.cwd()) != os.getenv('ABYSSME_WORK_DIR'):
        parser.error('Invoke through tools/remote-build/test-build.py')
    build_options = (args.base, args.revision, args.pair, args.kit, args.pins)
    if args.resume and any(v is not None for v in build_options):
        parser.error('--resume accepts only --host and the saved transfer file')
    if not args.resume and not all(build_options):
        parser.error('a new build requires --base, --revision, --pair, --kit and --pins')
    try:
        os.nice(15)
        evidence = Path(os.environ['ABYSSME_EVIDENCE'])
        artifacts = Path(os.environ['ABYSSME_ARTIFACTS'])
        if args.resume:
            require(args.resume.is_file() and not args.resume.is_symlink(), 'Expected a regular transfer file')
            download(args.host, json.loads(args.resume.read_bytes()), evidence, artifacts)
        else:
            build(args, Path(os.environ['ABYSSME_REPO']), evidence, artifacts)
    except (OSError, BadZipFile, ValueError, TypeError, KeyError, IndexError, subprocess.CalledProcessError) as exc:
        parser.error(str(exc))


if __name__ == '__main__':
    main()
