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
from zipfile import is_zipfile

from joint_apk import APP_ID, validate as validate_android

RUNNER = 'tools/remote-build/run.sh'
ARCHIVES = ('platform-inputs.zip', 'platform-sources.zip', 'portable-kit.zip', 'app.bundle')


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
    with dest.open('xb') as data:
        remote(host, REMOTE_ROOT + 'f="$root/out/$1/$2"; [[ -f "$f" && ! -L "$f" ]]; cat "$f"',
               run, name, stdin=subprocess.DEVNULL, stdout=data, check=True)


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
    require(re.fullmatch(r'[A-Za-z0-9_.-]+\.apk', info['apk']) and re.fullmatch('[0-9a-f]{64}', info['sha256']),
            'Invalid APK descriptor')
    require((evidence / 'SHA256SUMS.txt').read_text().splitlines() == [info['sha256'] + '  ' + info['apk']],
            'Unexpected APK digest list')
    return info


def build(args, repo, evidence, artifacts):
    os.nice(15)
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
    last = (evidence / 'runner.log').read_text(errors='replace').splitlines()[-1]
    match = re.fullmatch(r'Artifacts: .+/out/(\d{8}T\d{6}Z-' + revision[:12] + '-debug-joint)', last)
    require(match, 'Builder did not return the requested run')
    run = match[1]
    for name in ('BUILD-INFO.json', 'SHA256SUMS.txt', 'JOINT-CHECKOUT.txt', 'NDK-LINKS.json', 'IMAGE-ID.txt'):
        fetch(args.host, run, name, evidence / name)
    info = verify_receipts(evidence, base, revision, pins)
    candidate = Path.cwd() / 'candidate.apk'
    fetch(args.host, run, info['apk'], candidate)
    require(candidate.stat().st_size == info['size'] and digest(candidate) == info['sha256'],
            'Downloaded APK does not match the build report')
    candidate.rename(artifacts / info['apk'])
    print('Verified remote debug APK', info['apk'], info['sha256'])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--host', default='abyssdeck-server')
    parser.add_argument('--base', required=True, help='Full public parent SHA')
    parser.add_argument('--revision', required=True, help='Full reviewed HEAD SHA')
    parser.add_argument('--pair', type=Path, required=True)
    parser.add_argument('--kit', type=Path, required=True)
    parser.add_argument('--pins', nargs=3, required=True, metavar=('INPUTS', 'SOURCES', 'KIT'))
    args = parser.parse_args()
    if str(Path.cwd()) != os.getenv('ABYSSME_WORK_DIR'):
        parser.error('Invoke through tools/remote-build/test-build.py')
    try:
        build(args, *(Path(os.environ[key]) for key in ('ABYSSME_REPO', 'ABYSSME_EVIDENCE', 'ABYSSME_ARTIFACTS')))
    except (OSError, ValueError, KeyError, IndexError, subprocess.CalledProcessError) as exc:
        parser.error(str(exc))


if __name__ == '__main__':
    main()
