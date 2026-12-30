#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build verified native archives or an isolated ARM64 JNI library on the builder."""
import argparse
import os
from pathlib import Path
import re
import shlex
import shutil
import struct
import subprocess
import sys

if __package__:
    from .prepare import HERE
    from .wince_sources import TARGET, restore, verify
    from .workspace import SHELF, exports
else:
    from prepare import HERE
    from wince_sources import TARGET, restore, verify
    from workspace import SHELF, exports

ABI = 'arm64-v8a'
ALLOWED = {'libc.so', 'libdl.so', 'liblog.so', 'libm.so'}


def library(profile):
    return f'libabyss{SHELF[profile]}_portable.so'


def link_launcher(work, cc, reporter):
    # The final cargo rustc target alone gets this launcher. Leave build scripts,
    # dependency crates and the host linker under Cargo's ordinary selection.
    launcher = work / 'aarch64-linux-android29-clang'
    command = shlex.join([sys.executable, '-B', str(reporter), 'rustc', str(work), cc])
    with launcher.open('x', encoding='utf-8') as stream:
        stream.write('#!/bin/sh\nexec ' + command + ' "$@"\n')
    launcher.chmod(0o700)
    return ['-C', 'linker=' + str(launcher)]


def native(profile, sources, out, cc, ar, android):
    out.mkdir(parents=True, exist_ok=False)
    flags = ['-fPIC', '-fwrapv', '-O2' if android else '-O0']
    subprocess.run([cc, *flags, '-std=c11', '-pthread', '-isystem', sources / 'sky/src',
                    '-c', HERE / 'sky.c', '-o', out / 'sky.o'], check=True)
    subprocess.run([ar, 'rcs', out / 'libwince_sky.a', out / 'sky.o'], check=True)
    if profile == 'pc':
        xmp = sources / 'xmp'
        objects = []
        # The lite wrappers select the upstream MOD, S3M, XM and IT subset.
        makefile = (xmp / 'src/lite/Makefile').read_text()
        wrappers = sorted(re.findall(r'\b(lite-\w+)\.o\b', makefile))
        if wrappers != sorted(p.stem for p in (xmp / 'src/lite').glob('lite-*.c')):
            raise ValueError('libxmp-lite source list differs from its Makefile')
        for stem in wrappers:
            obj = out / (stem + '.o')
            subprocess.run([cc, *flags, '-std=gnu11', '-DHAVE_MKSTEMP', '-DHAVE_FNMATCH',
                            '-DHAVE_DIRENT', '-DHAVE_POWF', '-DLIBXMP_CORE_PLAYER',
                            '-I', xmp / 'include', '-I', xmp / 'src',
                            '-c', xmp / 'src/lite' / (stem + '.c'), '-o', obj], check=True)
            objects.append(obj)
        subprocess.run([ar, 'rcs', out / 'libxmp-lite.a', *objects], check=True)


def check_elf(profile, path, readelf):
    with path.open('rb') as stream:
        header = stream.read(64)
    if (len(header) != 64 or header[:6] != b'\x7fELF\x02\x01' or
            struct.unpack_from('<HH', header, 16) != (3, 183)):
        raise ValueError('Expected a little-endian AArch64 shared object')
    report = subprocess.check_output([readelf, '-W', '-l', '-d', '--dyn-syms', path], text=True)
    check_report(profile, report)


def check_report(profile, report):
    alignments = [int(line.split()[-1], 0) for line in report.splitlines() if line.lstrip().startswith('LOAD ')]
    if not alignments or any(v < 16384 or v & (v - 1) for v in alignments):
        raise ValueError('Expected at least 16 KiB LOAD alignment')
    if re.findall(r'\(SONAME\)[^\n]*\[([^\]]+)\]', report) != [library(profile)]:
        raise ValueError('Unexpected portable SONAME')
    needed = set(re.findall(r'\(NEEDED\)[^\n]*\[([^\]]+)\]', report))
    allowed = ALLOWED | ({'libEGL.so'} if profile == 'giz' else set())
    if not needed or needed - allowed or re.search(r'(?i)\buc_\w+|unicorn|qemu', report):
        raise ValueError(f'Unexpected native dependency or symbol {needed}')
    names = {line.split()[-1].split('@')[0] for line in report.splitlines()
             if 'Java_' in line and 'UND' not in line and 'GLOBAL' in line and 'DEFAULT' in line and 'FUNC' in line}
    if names != exports(profile):
        raise ValueError(f'Unexpected JNI methods {names ^ exports(profile)}')


def android(profile, sources, work, stage):
    # Use a fresh work area and publish only after the ELF and notice checks.
    if stage.exists() or stage.is_symlink():
        raise ValueError(f'Refusing to overlay {stage}')
    tools = Path(os.environ['ANDROID_NDK_HOME']).resolve() / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
    cc = str(tools / 'aarch64-linux-android29-clang')
    ar = str(tools / 'llvm-ar')
    restore(profile, sources, work)
    archive = work / 'native'
    native(profile, sources, archive, cc, ar, True)
    name = library(profile)
    env = {**os.environ, 'CARGO_HOME': str(work / 'cargo-home'), 'CARGO_TARGET_DIR': str(work / 'target'),
           'CARGO_BUILD_JOBS': '1', 'CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER': cc,
           'CC_aarch64_linux_android': cc, 'AR_aarch64_linux_android': ar,
           'ABYSS_SKY_LIB': str(archive), 'ABYSS_XMP_LIB': str(archive)}
    reporter = HERE.parents[1] / 'tools/portable-distribution/indirect.py'
    capture = os.environ.get('ABYSSME_NDK_REPORTS')
    launcher = link_launcher(work, cc, reporter) if capture else []
    if capture:
        # ThinLTO can hand the linker a temporary archive of the native
        # members of a dependency rlib. Keep those files in this build.
        (work / 'compiler-tmp').mkdir()
        env['TMPDIR'] = str(work / 'compiler-tmp')
    subprocess.run(['cargo', 'rustc', '--frozen', '-j1', '--release', '--target', TARGET, '--lib',
                    '-p', 'pocket-android-jni', '--no-default-features', '--features', 'sky',
                    '--', *launcher, '-C', 'link-arg=-Wl,-soname,' + name, '-C', 'link-arg=-Wl,-z,max-page-size=16384',
                    '-C', 'link-arg=-Wl,--no-undefined'], cwd=work / 'hle', env=env, check=True)
    binary = work / name
    original = work / 'target' / TARGET / 'release' / name
    subprocess.run([tools / 'llvm-strip', '--strip-unneeded', '-o', binary, original], check=True)
    check_elf(profile, binary, tools / 'llvm-readelf')
    if capture:
        subprocess.run([sys.executable, '-B', reporter, 'finish', work, original, binary], check=True)
    stage.mkdir(parents=True)
    abi = stage / 'jniLibs' / ABI
    licenses = stage / 'assets/licenses'
    abi.mkdir(parents=True)
    licenses.mkdir(parents=True)
    shutil.copyfile(binary, abi / name)
    notice = SHELF[profile] + '-portable.txt'
    shutil.copyfile(work / notice, licenses / notice)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    actions = cli.add_subparsers(dest='cmd', required=True)
    for command in ('native', 'android'):
        action = actions.add_parser(command)
        action.add_argument('profile', choices=SHELF)
        action.add_argument('sources', type=Path)
        action.add_argument('work', type=Path)
        if command == 'android':
            action.add_argument('stage', type=Path)
    args = cli.parse_args()
    if args.cmd == 'android':
        android(args.profile, args.sources.resolve(), args.work.resolve(), args.stage.absolute())
    else:
        verify(args.profile, args.sources)
        native(args.profile, args.sources, args.work, os.environ.get('CC', 'cc'), os.environ.get('AR', 'ar'), False)
