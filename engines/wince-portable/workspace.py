#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a new ARM-only PocketHLE workspace from verified source files."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import tomllib

if __package__:
    from .prepare import HERE, PINS, CPU, CORE, KERNEL, inputs, overlay, replace_once
else:
    from prepare import HERE, PINS, CPU, CORE, KERNEL, inputs, overlay, replace_once

JNI = 'frontends/pocket-android-jni/'
SHELF = {'pc': 'pocketpc', 'giz': 'gizmondo'}
BRIDGES = {
    'pc': 'com/pockethle/app/NativeBridge',
    'giz': 'io/github/eriark/abyssme/pocketpc/GizmondoBridge',
}


def cut(body, first, after, replacement=''):
    start = body.index(first)
    return body[:start] + replacement + body[body.index(after, start + len(first)):]


def copy_sources(profile, cache, dest, fetch):
    files = inputs(profile, cache / profile, fetch, HERE / 'sources.sha256', binary=True)
    for name, data in files.items():
        path = dest / name
        if not path.exists():  # Keep the reviewed CPU overlay.
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f'{profile} verified {len(files)} workspace inputs', flush=True)


def configure_cargo(root, profile):
    manifest = root / 'Cargo.toml'
    body = cut(manifest.read_text(), '# CPU emulation backend.', '[profile.release]')
    body = cut(body, '    "frontends/pocket-cli"', '    "frontends/pocket-android-jni"')
    if profile == 'giz':
        body = replace_once(body, '["vendor/eframe", "vendor/egui"]', '["vendor/newtua-nsis"]')
        body = body.split('[patch.crates-io]')[0] + (
            '[patch.crates-io]\nnewtua-nsis = { path = "vendor/newtua-nsis" }\n')
    manifest.write_text(body)
    # This source selection has no desktop, device audio, video, updater or test crates.
    for manifest in [*root.glob('crates/*/Cargo.toml'), root / JNI / 'Cargo.toml']:
        body = manifest.read_text()
        body = re.sub(r'(?ms)^\[dev-dependencies\]\n.*?(?=^\[|\Z)', '', body)
        body = re.sub(r'(?ms)^\[\[example\]\]\n.*?(?=^\[|\Z)', '', body)
        body = re.sub(r'(?m)^.*optional = true.*\n|^xbrz = .*\n', '', body)
        body = re.sub(r'(?m)^(audio-cpal|release-updates|unicorn) = .*\n', r'\1 = []\n', body)
        body = body.replace('default = ["audio-cpal"]', 'default = []')
        if manifest.parent.name == 'pocket-android-jni':
            body = replace_once(body, '"pockethle_jni"', f'"abyss{SHELF[profile]}_portable"')
            body = cut(body, '[features]', '[dependencies]', '''[features]
default = []
sky = ["pocket-core/sky"]

''')
        manifest.write_text(body.rstrip() + '\n')
    (root / CPU / 'build.rs').write_text('''fn main() {
    println!("cargo:rerun-if-env-changed=ABYSS_SKY_LIB");
    if std::env::var_os("CARGO_FEATURE_SKY").is_some() {
        let path = std::env::var("ABYSS_SKY_LIB").expect("Build libwince_sky.a first");
        println!("cargo:rustc-link-search=native={path}");
    }
}
''')
    # The smaller Cargo lock only discards dependencies from the pinned lock.
    def registry(lock):
        return {(p['name'], p['version'], p['source'], p['checksum'])
                for p in tomllib.loads(lock.read_text())['package'] if 'source' in p}

    lock = HERE / (profile + '.lock')
    if not registry(lock) <= registry(root / 'Cargo.lock') or 'unicorn' in lock.read_text():
        raise ValueError('Portable Cargo.lock differs from pinned package versions or checksums')
    shutil.copyfile(lock, root / 'Cargo.lock')


def java_signatures(profile):
    path = HERE.parent / SHELF[profile] / 'host' / (BRIDGES[profile] + '.java')
    methods = re.findall(r'\bstatic native (\S+) (\w+)\(([^)]*)\);', path.read_text())
    prefix = 'Java_' + BRIDGES[profile].replace('/', '_') + '_'
    types = {'String': 'jstring', 'int': 'jint', 'long': 'jlong', 'void': 'void',
             'byte[]': 'jbyteArray', 'short[]': 'jshortArray'}
    result = {}
    for ret, method, params in methods:
        arguments = [p.split()[0] for p in params.split(',') if p.strip()]
        result[prefix + method] = (
            ['JNIEnv', 'JClass'] + ['JString' if t == 'String' else types[t] for t in arguments],
            types[ret])
    if not result or len(result) != len(methods):
        raise ValueError(f'Expected unique static native methods for {profile}')
    return result


def exports(profile):
    return set(java_signatures(profile))


def check_signatures(profile, api):
    found = {}
    pattern = (r'#\[(?:no_mangle|export_name = "([^"]+)")\]\n'
               r'pub extern "system" fn (\w+)(?:<[^>]+>)?\(([^)]*)\)\s*(?:->\s*(\w+))?\s*\{')
    for exported, name, args, result in re.findall(pattern, api):
        symbol = exported or name
        if symbol in found:
            raise ValueError(f'Duplicate export {symbol}')
        found[symbol] = (re.findall(r':\s*(\w+)', args), result or 'void')
    expected = java_signatures(profile)
    wrong = [name for name in found.keys() | expected.keys() if found.get(name) != expected.get(name)]
    if wrong:
        raise ValueError(f'JNI signature mismatch {wrong}')
    print(f'{profile} matched {len(found)} static JNI signatures', flush=True)


def restrict_jni(root, profile):
    # Reborn also declares Pocket PC presentation methods in graphics.rs.
    # Keep the Rust helpers, but export only the selected Java bridge.
    allowed = exports(profile)
    pattern = r'#\[no_mangle\]\n(pub extern "system" fn (Java_\w+))'
    modules = []
    for path in sorted((root / JNI / 'src').rglob('*.rs')):
        body = path.read_text()
        filtered = re.sub(pattern, lambda m: m[0] if m[2] in allowed else m[1], body)
        if filtered != body:
            path.write_text(filtered)
        modules.append(filtered)
    check_signatures(profile, '\n'.join(modules))


def configure_jni(root, profile):
    lib = root / JNI / 'src/lib.rs'
    runner = root / JNI / 'src/runner.rs'
    api = replace_once(lib.read_text(), 'mod managed_game;', '''#[cfg(not(feature = "sky"))]
compile_error!("This isolated JNI build requires --features sky");''')
    code = runner.read_text()
    # Drop the game-specific managed renderer and all its assets.
    if profile == 'pc':
        code = cut(code, '            let screen = entry.settings.screen.size();',
                   '            summary_lines.push(format!(\n')
        api = cut(api, '        let mut emu = match entry.settings.cpu_backend',
                  '        emu.set_halt_on_unimplemented', '        let mut emu = Emulator::with_sky_cpu()?;\n')
        api = cut(api, '#[cfg(feature = "unicorn")]\nfn build_unicorn', 'fn jstring_to_string')
        after_builder = 'pub(crate) fn push_frame'
        failure = 'summary_lines.join("\\n")'
    else:
        code = cut(code, '            if guest_path.is_none() && crate::managed_game',
                   '            if guest_path.is_none() {')
        api = cut(api, '#[no_mangle]\npub extern "system" fn Java_com_pockethle_app_NativeBridge_upscaleXbrz',
                  '/// Reuse the desktop')
        after_builder = 'fn run_compact_framework'
        failure = '(summary_lines.join("\\n"), 0xc0000135)'
    code = cut(code, '#[cfg(feature = "unicorn")]\nfn build_unicorn_for_machine', after_builder)
    code = cut(code, '    // Same Stub', '    let launcher_config' if profile == 'giz'
               else '    let requested_backend')
    code = cut(code, '    let requested_backend', '    emu.set_', '''    if !matches!(machine, pocket_core::pe::machine::ARM | pocket_core::pe::machine::THUMB) {
        summary_lines.push(format!("Unsupported SkyEmu PE machine {machine:#x}"));
        return FAILURE;
    }
    let mut emu = match Emulator::with_sky_cpu() {
        Ok(emu) => emu,
        Err(e) => {
            summary_lines.push(format!("SkyEmu startup failed: {e:#}"));
            return FAILURE;
        }
    };
'''.replace('FAILURE', failure))
    for file, body in [(runner, code), (lib, api)]:
        body = body.replace('CpuBackendPref, ', '')
        body = body.replace('format!("Backend: {}", entry.settings.cpu_backend.label())',
                            '"Backend: SkyEmu ARM9".to_string()')
        body = body.replace('= entry.settings.instructions_per_slice;',
                            '= match entry.settings.instructions_per_slice { '
                            '0 => 100_000, n => n.min(100_000) };')
        for forbidden in ['with_stub_cpu(', 'build_unicorn', 'crate::managed_game', 'effective_backend']:
            if forbidden in body:
                raise ValueError(f'Unexpected startup path {forbidden}')
        file.write_text(body)
    restrict_jni(root, profile)


def workspace(profile, cache, root, fetch=False):
    engine = HERE.parent / SHELF[profile]
    overlay(profile, cache / profile, root, fetch)
    copy_sources(profile, cache, root, fetch)
    patch = engine / ('session-clock.patch' if profile == 'pc' else 'host.patch')
    subprocess.run(['git', 'apply', '--exclude=' + JNI + 'src/managed_game.rs', patch], check=True,
                   cwd=root, env={'PATH': os.environ['PATH'], 'GIT_CEILING_DIRECTORIES': str(root.parent.resolve())})
    if profile == 'pc':
        copy_sources('xmp', cache, root / 'xmp', fetch)
        shutil.copyfile(engine / 'fmod.rs', root / 'crates/pocket-winceapi/src/fmod.rs')
        core = root / CORE / 'src/lib.rs'
        core.write_text(core.read_text() + '''
#[cfg(feature = "sky")]
impl Emulator {
    pub fn read_guest_memory(&mut self, addr: u32, size: u32) -> Result<Vec<u8>> {
        Ok(self.cpu.read_mem(addr, size)?)
    }
}
''')
    else:
        menu = root / KERNEL / 'src/shell_menu.rs'
        menu.write_text(cut(menu.read_text(), '        // Decode the original application icon',
                            '        let title_font'))
        # Reborn can create a second emulator for a deferred CAB setup DLL.
        # Keep its original call filter, isolated registry and callback limits.
        setup = root / CORE / 'src/cab_setup.rs'
        body = setup.read_text().replace('feature = "unicorn"', 'feature = "sky"')
        body = body.replace('Emulator::with_unicorn_cpu()', 'Emulator::with_sky_cpu()')
        setup.write_text(body.replace('the Unicorn CPU backend', 'the SkyEmu CPU backend'))
    configure_cargo(root, profile)
    configure_jni(root, profile)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('profile', choices=PINS)
    parser.add_argument('cache', type=Path, help='Directory with pc, giz and xmp subdirectories')
    parser.add_argument('dest', type=Path, help='New directory, independent of the private trees')
    parser.add_argument('--fetch', action='store_true', help='Fetch missing verified sources')
    args = parser.parse_args()
    workspace(args.profile, args.cache, args.dest, args.fetch)
