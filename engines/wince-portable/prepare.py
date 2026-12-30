#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Generate a source overlay for an unmodified, pinned PocketHLE workspace."""
import argparse
import hashlib
from pathlib import Path
import shutil
from urllib.request import urlopen

HERE = Path(__file__).resolve().parent
PINS = {
    'pc': ('j92580498-max/PocketHLE', '25d13039d8f0ad3755b441215745a53e382edb1b'),
    'giz': ('guizmox/PocketHLE', 'd243f1da20c5e4b382b2b2cc84af5d832f9b60ba'),
}
SOURCES = {
    **PINS,
    'wine': ('wine-mirror/wine', 'db11d0fe6a169c457e23d007e20404643d067aa8'),  # wine-11.0
    'xmp': ('libxmp/libxmp', '5c63c2f7809dc6f17342df738a3dde5ca65221c9'),
    'newtua': ('new-the-unarchiver/newtua-formats', '9b257cf2087cd540f7008ee26a8f40d85ba1b167'),
}
CPU = 'crates/pocket-cpu/'
KERNEL = 'crates/pocket-kernel/'
CORE = 'crates/pocket-core/'


def inputs(profile, root, fetch=False, manifest=HERE / 'inputs.sha256', *, binary=False):
    """Read only the review list. Never run an upstream build script."""
    repo, rev = SOURCES[profile]
    result = {}
    for row in manifest.read_text().splitlines():
        digest, key = row.split()
        target, path = key.split('/', 1)
        if target != profile:
            continue
        local = root / path
        if fetch and not local.exists():
            url = f'https://raw.githubusercontent.com/{repo}/{rev}/{path}'
            with urlopen(url, timeout=30) as stream:
                data = stream.read(2 << 20)
        else:
            data = local.read_bytes()
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError(f'Unexpected input for {repo}@{rev} in {path}')
        if fetch and not local.exists():
            local.parent.mkdir(parents=True, exist_ok=True)
            with local.open('xb') as output:
                output.write(data)
        result[path] = data if binary else data.decode('utf-8')
    return result


def replace_once(src, old, new):
    if src.count(old) != 1:
        raise ValueError(f'Expected one occurrence of {old!r}')
    return src.replace(old, new)


def overlay(profile, source, dest, fetch=False):
    original = inputs(profile, source, fetch)
    changes = {}

    def edit(path, old, new):
        changes[path] = replace_once(changes.get(path, original[path]), old, new)

    # Only pocket-core/sky selects the complete path. Keep both defaults intact.
    for module, features in (
        (CPU, 'sky-reborn = []\nsky = ' + ('["sky-reborn"]' if profile == 'giz' else '[]')),
        (KERNEL, 'sky = ["pocket-cpu/sky"]'),
        (CORE, 'sky = ["pocket-cpu/sky", "pocket-kernel/sky"]'),
    ):
        edit(module + 'Cargo.toml', '[features]', '[features]\n' + features)

    edit(CPU + 'src/lib.rs', 'pub mod stub;', '''pub mod stub;
#[cfg(all(feature = "sky", feature = "unicorn"))]
compile_error!("Choose either sky or unicorn");
#[cfg(feature = "sky")]
pub mod sky;''')

    # Preserve each upstream constructor's own fields and slice defaults.
    core = original[CORE + 'src/lib.rs']
    start = core.index('    pub fn with_stub_cpu()')
    end = core.index('\n    }', start) + len('\n    }')
    ctor = core[start:end]
    sky = replace_once(ctor, 'with_stub_cpu() -> Self {\n        Self {',
                       'with_sky_cpu() -> Result<Self> {\n        Ok(Self {')
    sky = replace_once(sky, 'StubCpu::new()', 'pocket_cpu::sky::SkyCpu::new()?')
    sky = replace_once(sky, '\n        }\n    }', '\n        })\n    }')
    edit(CORE + 'src/lib.rs', ctor, ctor + '\n\n    #[cfg(feature = "sky")]\n' + sky)

    kernel = KERNEL + 'src/lib.rs'
    # Keep the handlers' 16-bit key flags intact. ARM callers may compare the
    # whole return register against zero without first narrowing to SHORT.
    edit(kernel, 'impl Thunk {', '''fn arm_key_result(thunk: &Thunk, outcome: DispatchOutcome) -> DispatchOutcome {
    let DispatchOutcome::ReturnedR0(value @ 0x8000..=0xffff) = outcome else {
        return outcome;
    };
    let name = match (&thunk.binding, &thunk.friendly_name) {
        (_, Some(name)) | (ImportBinding::Name(name), None) => name.as_str(),
        _ => return outcome,
    };
    if cfg!(feature = "sky") && matches!(name, "GetAsyncKeyState" | "GetKeyState")
        && thunk.dll.eq_ignore_ascii_case("coredll.dll")
    {
        return DispatchOutcome::ReturnedR0(value as i16 as u32);
    }
    outcome
}

impl Thunk {''')
    states = ['state', '&mut process.state'] if profile == 'giz' else ['state']
    for state in states:
        call = f'dispatcher.dispatch(cpu, thunk, {state})'
        edit(kernel, call, call + '.map(|result| arm_key_result(thunk, result))')

    check = '        if !matches!(\n            image.machine,\n            pocket_pe::machine::ARM'
    edit(kernel, check, '''        #[cfg(feature = "sky")]
        if !matches!(image.machine, pocket_pe::machine::ARM | pocket_pe::machine::THUMB) {
            return Err(KernelError::Loader("SkyEmu requires ARM or Thumb-1".into()));
        }
''' + check)
    if profile == 'pc':
        # Reborn already retags Thumb and polls its frame hook on slice limits.
        limit = '''                pc = cpu.read_reg(ArmReg::Pc)?;
                log::trace!("instruction slice exhausted; resuming at 0x{pc:08x}");
                continue;'''
        edit(kernel, limit, '''                pc = cpu.read_reg(ArmReg::Pc)?;
                #[cfg(feature = "sky")]
                { pc |= (cpu.read_reg(ArmReg::Cpsr)? >> 5) & 1; }
                log::trace!("instruction slice exhausted; resuming at 0x{pc:08x}");
                #[cfg(not(feature = "sky"))]
                continue;''')

    # The upstream native fast paths assume VFP, ARMv7 divide and MOVW/MOVT.
    # Keep the checked ARM string loops and read the regular tick page via a literal.
    thunks = KERNEL + 'src/native_thunks.rs'
    entry = 'pub fn native_thunk_for(dll: &str, name: &str) -> Option<[u32; 8]> {'
    edit(thunks, entry, entry + '''
    #[cfg(feature = "sky")]
    if dll.eq_ignore_ascii_case("coredll.dll") {
        match name {
            "strlen" | "lstrlenA" | "wcslen" | "lstrlenW" => {}
            "GetTickCount" | "timeGetTime" => {
                return Some(pad(&[0xe59f0004, 0xe5900000, BX_LR, TICK_PAGE_VA]));
            }
            _ => return None,
        }
    }''')
    if profile == 'giz':
        special = '    if dll.eq_ignore_ascii_case("coredll.dll") && matches!(name, "__i64tod" | "__u64tod") {'
        edit(thunks, special, '    #[cfg(not(feature = "sky"))]\n' + special)

    dest.mkdir(parents=True, exist_ok=False)
    for path, content in changes.items():
        out = dest / path
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(content, encoding='utf-8')
    shutil.copyfile(HERE / 'sky.rs', dest / CPU / 'src/sky.rs')
    (dest / 'LICENSE-MIT').write_text(original['LICENSE-MIT'], encoding='utf-8')
    print(f'{profile} verified {len(original)} inputs at {PINS[profile][1]}', flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('profile', choices=PINS)
    parser.add_argument('source', type=Path, help='Clean tree or directory of pinned inputs')
    parser.add_argument('dest', type=Path, help='New overlay directory outside the upstream tree')
    parser.add_argument('--fetch', action='store_true', help='Fetch missing source inputs only')
    args = parser.parse_args()
    overlay(args.profile, args.source, args.dest, args.fetch)
