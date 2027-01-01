#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Record just the two final shared links. Replay against a retained /out tree."""
from hashlib import file_digest, sha256
import json
from pathlib import Path
import re
import subprocess
import sys

NDK_BIN = Path('/opt/android-sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin')
DRIVER = NDK_BIN / 'aarch64-linux-android29-clang++'
ROOT = Path('/out/touchHLE')
SDL = ROOT / 'android-sdl/libSDL2.so'
CORE = ROOT / 'target/aarch64-linux-android/release/libtouchHLE.so'
PRODUCTS = {'sdl': SDL, 'core': CORE}


def digest(path):
    if not path.is_file() or path.resolve(strict=True) != path:
        raise ValueError(f'Missing or linked file: {path}')
    with path.open('rb') as src:
        return file_digest(src, 'sha256').hexdigest()


def output(kind, cwd, cmd):
    driver, *args = cmd
    if (args[:2] != ['-Xlinker', '--trace'] or args.count('-o') != 1 or
            args.count('-shared') != 1 or any(a.startswith(('@', '-Wl,@')) for a in args) or
            {a for a in args if 'max-page-size' in a} != {'-Wl,-z,max-page-size=16384'}):
        raise ValueError('Expected one traced shared link with a 16 KiB page request')
    binary = cwd / args[args.index('-o') + 1]
    if kind == 'sdl':
        if (Path(driver) not in (NDK_BIN / 'clang', NDK_BIN / 'clang++') or
                not any(re.fullmatch(r'--target=aarch64-(?:none-)?linux-android29', a) for a in args)
                or not re.fullmatch(re.escape(str(SDL.parent)) + r'/build\.\w+/obj', str(cwd))
                or binary != cwd / SDL.name):
            raise ValueError('Unexpected CMake SDL link')
    elif (kind != 'core' or driver != str(DRIVER) or cwd != ROOT or
          binary.parent != CORE.parent / 'deps' or
          not re.fullmatch(r'libtouchHLE(?:-[0-9a-f]+)?\.so', binary.name)):
        raise ValueError('Unexpected Rust cdylib link')
    return binary


def check_trace(kind, trace):
    # A search path, -lSDL2, a command echo or DT_NEEDED cannot identify the input.
    lines = trace.decode('utf-8').splitlines()
    hits = [line for line in lines if re.search(r'libSDL2[^/ ]*\.(?:so|a)\b', line)]
    if not lines or not any(line.endswith('.o') for line in lines) or hits != ([str(SDL)] if kind == 'core' else []):
        raise ValueError('Missing, ambiguous or unexpected SDL in LLD trace')


def check_bridge(out, argv, trace):
    # The C source is part of the reviewed checkout. Check the exact object
    # from build-core.sh in both the Rust driver arguments and final LLD trace.
    source = out / 'touchHLE/src/android_cipher.c'
    obj = str(ROOT / 'target' / f'abyss-cipher-{digest(source)}.o')
    for lines in (argv, trace.decode('utf-8').splitlines()):
        if [line for line in lines if 'abyss-cipher-' in line] != [obj]:
            raise ValueError('Missing, ambiguous or unexpected iPhone bridge object')
    return digest(out / 'touchHLE/target' / Path(obj).name)


def capture(kind, driver, *args):
    cwd = Path.cwd()
    cmd = [driver, '-Xlinker', '--trace', *args]
    binary = output(kind, cwd, cmd)
    if binary.exists() or binary.is_symlink() or binary.parent.resolve(strict=True) != binary.parent:
        raise ValueError('Expected a fresh link output')
    proof = ROOT.parent / 'evidence'
    before = digest(SDL) if kind == 'core' else None
    parent = digest(proof / 'sdl.json') if kind == 'core' else None
    with (proof / (kind + '.trace')).open('xb') as stream:
        subprocess.run(cmd, check=True, stdout=stream)
    trace = (proof / (kind + '.trace')).read_bytes()
    check_trace(kind, trace)
    if kind == 'core' and before != digest(SDL):
        raise ValueError('SDL changed during the core link')
    bridge = check_bridge(ROOT.parent, cmd, trace) if kind == 'core' else None
    record = dict(cwd=str(cwd), argv=cmd, bridgeSha256=bridge, output=str(binary), sha256=digest(binary), sdlReceiptSha256=parent,
                  traceSha256=sha256(trace).hexdigest(), sdlInputSha256=before)
    with (proof / (kind + '.json')).open('x') as stream:
        json.dump(record, stream, indent=2)
        stream.write('\n')


def verify_links(out):
    out = out.resolve(strict=True)
    proof = out / 'evidence'
    hashes = {}
    for kind, original in PRODUCTS.items():
        record = json.loads((proof / (kind + '.json')).read_bytes())
        binary = output(kind, Path(record['cwd']), record['argv'])
        trace = (proof / (kind + '.trace')).read_bytes()
        check_trace(kind, trace)
        value = digest(out / original.relative_to(ROOT.parent))
        bridge = check_bridge(out, record['argv'], trace) if kind == 'core' else None
        if (record['bridgeSha256'] != bridge or record['output'] != str(binary) or record['sha256'] != value or
                record['traceSha256'] != sha256(trace).hexdigest() or
                record['sdlReceiptSha256'] != (digest(proof / 'sdl.json') if kind == 'core' else None) or
                record['sdlInputSha256'] != hashes.get('sdl')):
            raise ValueError(f'Broken {kind} link or trace chain')
        hashes[kind] = value
    return hashes


def verify(out):
    hashes = verify_links(out)
    stage = out.resolve(strict=True) / 'candidate/build/iphone/jniLibs/arm64-v8a'
    for kind, product in PRODUCTS.items():
        if digest(stage / product.name) != hashes[kind]:
            raise ValueError(f'Staged {kind} differs from the link')
    return hashes


if __name__ == '__main__':
    if sys.argv[1:2] == ['verify']:
        print(json.dumps(verify(Path(sys.argv[2])), sort_keys=True))
    else:
        capture(*sys.argv[1:])
