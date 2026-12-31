#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""One offline replacement build per prepared Android WinCE profile, in fresh directories."""
import argparse
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys

ENGINE = Path(__file__).resolve().parents[2] / 'engines/wince-portable'
sys.path.insert(0, str(ENGINE))
from build import check_elf, library
from wince_sources import restore, TARGET
from workspace import JNI, SHELF, check_signatures

BASE = {
    'pc': '83bc5074fe46b82e071c81f757d4373b826c3e39dc0238335b057bcbbd322c20',
    'giz': '33a4e0b21e7ae942bb655fd5a9d7082cf868b176704969031ada2d13979dee35',
}
FONTS = 'crates/pocket-kernel/assets/fonts'
FACES = {'WineTahoma.ttf': 'LiberationSans-Regular.ttf',
         'WineTahoma-Bold.ttf': 'LiberationSans-Bold.ttf'}
CRATES = {'newtua-common': '0.1.2', 'newtua-nsis': '0.1.1'}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def marker(profile, name):
    return f'AbyssME-relink-{profile}-{name}-{CRATES[name]}-v1'


def check_bytes(profile, data, kit, changed):
    digest = sha256(data).hexdigest()
    require((digest != BASE[profile]) == changed, f'{profile}: unexpected SHA-256 {digest}')
    for name in CRATES:
        require((marker(profile, name).encode() in data) == changed, f'{profile}: wrong {name} marker')
    if profile == 'giz':
        fonts = kit / 'giz' / FONTS
        for old, new in FACES.items():
            require(((fonts / old).read_bytes() in data) != changed, f'Unexpected {old} state')
            require((fonts / new).read_bytes() in data, f'Missing {new}')
    return digest


def replace(profile, work, kit):
    root = work / 'hle'
    manifest = root / 'Cargo.toml'
    lock = root / 'Cargo.lock'
    text = lock.read_text()
    require(text == (ENGINE / (profile + '.lock')).read_text(), 'Unexpected starting lock')
    patches = '\n[patch.crates-io]\n' if profile == 'pc' else '\n'
    paths = {}
    for name, version in CRATES.items():
        if profile == 'giz' and name == 'newtua-nsis':
            package = root / 'vendor' / name
        else:
            # Cargo unpacked and verified these during the frozen restore.
            source, = (work / 'cargo-home/registry/src').glob(f'*/{name}-{version}')
            package = work / 'replacements' / name
            shutil.copytree(source, package)
            patches += f'{name} = {{ path = "../replacements/{name}" }}\n'
            # Only these two registry fields disappear for a path dependency.
            key = f'name = "{name}"\nversion = "{version}"\n'
            text, count = re.subn(re.escape(key) + r'source = "[^"]+"\nchecksum = "[0-9a-f]{64}"\n',
                                  key, text)
            require(count == 1, f'Unexpected lock entry for {name}')
        paths[name] = package / 'Cargo.toml'
        with (package / 'src/lib.rs').open('a') as out:
            out.write(f'''
// Disposable replacement probe.
#[inline(never)]
pub fn relink_{name.split("-")[1]}() -> &'static [u8] {{
    std::hint::black_box(b"{marker(profile, name)}")
}}
''')
            if name == 'newtua-nsis':
                out.write('pub use newtua_common::relink_common;\n')
    manifest.write_text(manifest.read_text() + patches)
    lock.write_text(text)
    # Keep both functions reachable through an existing export even under ThinLTO.
    with (root / 'crates/pocket-library/src/lib.rs').open('a') as out:
        out.write('\npub use newtua_nsis::{relink_common, relink_nsis};\n')
    src = root / JNI / 'src'
    lib = src / 'lib.rs'
    fn = 'Java_com_pockethle_app_NativeBridge_nativeIsRunning' if profile == 'pc' else 'native_is_running'
    body, count = re.subn(r'pub extern "system" fn ' + fn + r"<'local>\([^)]*\) -> jint \{",
                          lambda m: m[0] + '''
    std::hint::black_box(pocket_library::relink_common());
    std::hint::black_box(pocket_library::relink_nsis());''', lib.read_text())
    require(count == 1, 'JNI probe insertion failed')
    lib.write_text(body)
    check_signatures(profile, '\n'.join(p.read_text() for p in src.rglob('*.rs')))
    if profile == 'giz':
        for old, new in FACES.items():
            dest = root / FONTS / old
            data = (kit / 'giz' / FONTS / new).read_bytes()
            dest.write_bytes(data)
            require(dest.read_bytes() == data, f'Failed to replace {old}')
            print(old, '<-', new, sha256(data).hexdigest())
    return paths


def rebuild(profile, kit, previous, work, tools):
    name = library(profile)
    baseline = previous / name
    readelf = tools / 'llvm-readelf'
    check_elf(profile, baseline, readelf)
    before = check_bytes(profile, baseline.read_bytes(), kit, False)
    print(profile, 'original', before, flush=True)
    restore(profile, kit, work)
    root = work / 'hle'
    for path in root.rglob('*'):
        if path.is_file():
            cached = previous / 'hle' / path.relative_to(root)
            require(path.read_bytes() == cached.read_bytes(), f'Cache mismatch: {cached}')
            stamp = cached.stat().st_mtime_ns
            os.utime(path, ns=(stamp, stamp))
    native = work / 'native'
    native.mkdir()
    for archive in ['libwince_sky.a'] + (['libxmp-lite.a'] if profile == 'pc' else []):
        shutil.copy2(previous / 'native' / archive, native / archive)
    target = work / 'target'
    release = target / TARGET / 'release'
    require((previous / 'target' / TARGET / 'release' / name).is_file(), 'Missing warm target')
    subprocess.run(['cp', '-a', '--reflink=auto', previous / 'target', target], check=True)
    for old in target.rglob(name):
        old.unlink()
    paths = replace(profile, work, kit)
    cc = str(tools / 'aarch64-linux-android29-clang')
    env = dict(os.environ, CARGO_HOME=str(work / 'cargo-home'), CARGO_TARGET_DIR=str(target),
               CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER=cc, CC_aarch64_linux_android=cc,
               AR_aarch64_linux_android=str(tools / 'llvm-ar'), ABYSS_SKY_LIB=str(native),
               ABYSS_XMP_LIB=str(native), CARGO_NET_OFFLINE='true', CARGO_BUILD_JOBS='1')
    command = ['cargo', 'rustc', '--frozen', '-j1', '--release', '--target', TARGET, '--lib',
               '-p', 'pocket-android-jni', '--no-default-features', '--features', 'sky',
               '--message-format=json-render-diagnostics', '--', '-C', 'link-arg=-Wl,-soname,' + name,
               '-C', 'link-arg=-Wl,-z,max-page-size=16384', '-C', 'link-arg=-Wl,--no-undefined']
    log = work / 'cargo.jsonl'
    with log.open('x') as stream:
        subprocess.run(command, cwd=root, env=env, stdout=stream, check=True)
    paths['pocket-android-jni'] = root / JNI / 'Cargo.toml'
    if profile == 'giz':
        paths['pocket-kernel'] = root / 'crates/pocket-kernel/Cargo.toml'
    compiled = set()
    for line in log.read_text().splitlines():
        event = json.loads(line)
        if event['reason'] == 'compiler-artifact' and not event['fresh']:
            if any(Path(f).is_relative_to(release) for f in event['filenames']):
                compiled.add(Path(event['manifest_path']))
    require(set(paths.values()) <= compiled, f'Missing fresh compilation: {set(paths.values()) - compiled}')
    result = work / 'probe' / name
    result.parent.mkdir()
    subprocess.run([tools / 'llvm-strip', '--strip-unneeded', '-o', result, release / name], check=True)
    check_elf(profile, result, readelf)
    after = check_bytes(profile, result.read_bytes(), kit, True)
    require(sha256(baseline.read_bytes()).hexdigest() == before, 'Original changed')
    print(profile, 'PASS', before, '->', after, result, 'rebuilt', *paths, flush=True)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('portable', type=Path)
    cli.add_argument('pc_cache', type=Path)
    cli.add_argument('giz_cache', type=Path)
    cli.add_argument('output', type=Path)
    args = cli.parse_args()
    ndk = Path(os.environ['ANDROID_NDK_HOME']) / 'toolchains/llvm/prebuilt/linux-x86_64/bin'
    for key, cache in [('pc', args.pc_cache), ('giz', args.giz_cache)]:
        rebuild(key, args.portable.resolve() / SHELF[key], cache.resolve(),
                args.output.resolve() / ('wince-work-' + key), ndk)
    print('PASS both Android ARM64 replacement builds')
