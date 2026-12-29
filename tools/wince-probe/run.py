#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check both CPU contracts and the actual PocketHLE hook installer without Cargo."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import tomllib

ROOT = Path(__file__).resolve().parents[2]
ENGINE = ROOT / 'engines/wince-portable'
sys.path.insert(0, str(ENGINE))
sys.dont_write_bytecode = True
import prepare


def function(src, name):
    start = src.index('fn ' + name + '(')
    return src[start:src.index('\n}', start) + 2]


def handlers(kernel, extra, real_pe=False):
    """Run the pinned call context and ordinary Rust handlers with private scratch RAM."""
    code = 'pub struct KernelState { mem_op_scratch: Vec<u8> }\n'
    types = [(kernel, 'pub struct Thunk {'), (kernel, 'pub enum DispatchOutcome')]
    if not real_pe:
        types.insert(0, (extra['crates/pocket-pe/src/lib.rs'], 'pub enum ImportBinding'))
    for src, header in types:
        start = src.index(header)
        code += src[start:src.index('\n}', start) + 2] + '\n'
    return code + coredll(extra)


def coredll(extra):
    wince = extra['crates/pocket-winceapi/src/lib.rs']
    dll = extra['crates/pocket-winceapi/src/coredll.rs']
    start = wince.index('pub struct CallCtx')
    end = wince.index('\n', wince.index('pub type Handler =', start))
    code = wince[start:end] + '\n'
    for helper in ['read_f32', 'ret_f32', 'fill_memset_scratch']:
        code += function(dll, helper) + '\n'
    entries = []
    for name in ['__rt_udiv', '__muls', 'memset', 'InterlockedExchangeAdd']:
        registered = re.search(rf'd\.register_handler\(dll, "{name}", (\w+)\);', dll)[1]
        code += function(dll, registered) + '\n'
        entries.append(f'("{name}", {registered})')
    code += 'const HANDLERS: &[(&str, Handler)] = &[' + ','.join(entries) + '];\n'
    return code


def contract(tree, reborn, extra):
    """Use pinned Rust method bodies with small stand-ins for unrelated crate dependencies."""
    cpu = (tree / prepare.CPU / 'src/lib.rs').read_text()
    kernel = (tree / prepare.KERNEL / 'src/lib.rs').read_text()
    native = (tree / prepare.KERNEL / 'src/native_thunks.rs').read_text()
    core = (tree / prepare.CORE / 'src/lib.rs').read_text()
    # Preserve the exact Cpu trait and register indices. Replace thiserror's
    # derive annotations and the bitflags macro without invoking proc macros.
    api = cpu[cpu.index('pub mod regs'):cpu.index('/// Format a multi-line dump')]
    api = re.sub(r'    #\[error\(.*\)\]\n', '', api.replace('Debug, Error', 'Debug'))
    flags = re.findall(r'        const (\w+) = (.*);', api)
    if [name for name, _ in flags] != ['NONE', 'READ', 'WRITE', 'EXEC', 'ALL']:
        raise ValueError('Unexpected CPU protection flags')
    prot = '#[derive(Clone, Copy)] pub struct Prot(u32);\nimpl Prot {\n'
    prot += ''.join(f'pub const {k}: Self = Self({v});\n' for k, v in flags)
    prot += 'pub const fn bits(self) -> u32 { self.0 }\n}\n'
    api = api[:api.index('bitflags::bitflags!')] + prot + api[api.index('#[derive(Debug)]\npub enum CpuError'):]
    if reborn:
        api += '''
pub mod arithmetic64 { pub enum Arithmetic64 {} }
pub mod shared_memory { pub struct SharedRegion; }
pub mod image_pages { pub trait ImagePageBudget {} }
pub trait DeferredMemorySource {}
'''
    # The factory is tested with inert process/dispatcher types. No PE loader,
    # guest image, OS implementation or JNI library is compiled in this test.
    fields = core[core.index('pub struct Emulator {'):core.index('impl Emulator {')]
    start = core.index('    pub fn with_sky_cpu()')
    ctor = core[start:core.index('\n    }', start) + 6]
    api += '''
extern crate self as pocket_cpu;
mod sky;
mod factory {
    use super::{Cpu, CpuError};
    type Result<T> = std::result::Result<T, CpuError>;
    struct Process;
    struct WinCeDispatcher;
    impl WinCeDispatcher { fn new() -> Self { Self } }
''' + fields + '\nimpl Emulator {\n' + ctor + '''
    pub fn cpu(&mut self) -> &mut dyn Cpu { self.cpu.as_mut() }
}
}
type KernelError = CpuError;
'''
    api += hooks(kernel)
    api += handlers(kernel, extra)
    # Keep the actual thunk selectors, byte encoders and instruction arrays.
    # Exclude Reborn's unrelated MIPS and optional external memory helpers.
    native = native[:native.index('#[cfg(test)]')]
    if reborn:
        native = native[:native.index('pub fn mips_thunk_for')] + native[native.index('const fn pad'):]
        native = native[:native.index('pub fn install_small_copy_helper(')] + native[native.index('pub fn native_thunk_at'):]
    return api + '\nmod native {\n' + native + '\n}\n'


def hooks(kernel):
    code = ''
    for name in ('THUNK_REGION_BASE', 'THUNK_STRIDE', 'DEFAULT_STACK_TOP',
                 'PROCESS_EXIT_TRAMPOLINE_VA', 'WINCE_BREAKPOINT', 'ARM_BX_LR', 'MIPS_JR_RA'):
        code += re.search(rf'(?m)^pub const {name}: .*$', kernel)[0] + '\n'
    return code + function(kernel, 'return_stub_bytes') + '\n' + function(kernel, 'install_coalesced_code_hooks') + '\n'


def check_profile(profile, source, work, args):
    tree = work / profile
    extra = prepare.inputs(profile, source, args.fetch, Path(__file__).with_name('inputs.sha256'))
    prepare.overlay(profile, source, tree, args.fetch)
    reborn = profile == 'giz'
    expected = {
        prepare.CORE: ['pocket-cpu/sky', 'pocket-kernel/sky'],
        prepare.KERNEL: ['pocket-cpu/sky'],
        prepare.CPU: ['sky-reborn'] if reborn else [],
    }
    for module, edges in expected.items():
        features = tomllib.loads((tree / module / 'Cargo.toml').read_text())['features']
        if 'sky' in features['default'] or features['sky'] != edges:
            raise ValueError(f'Unexpected CPU selection in {module}')
        if module == prepare.CPU and features['sky-reborn']:
            raise ValueError('Unexpected Reborn CPU dependency')
    print(f'{profile} verified {len(extra)} handler and type inputs and sky features', flush=True)
    target = work / (profile + '-probe')
    (tree / 'contract.rs').write_text(contract(tree, reborn, extra))
    shutil.copyfile(tree / prepare.CPU / 'src/sky.rs', tree / 'sky.rs')
    shutil.copyfile(Path(__file__).with_name('probe.rs'), tree / 'probe.rs')
    cmd = [os.environ.get('RUSTC', 'rustc'), '--edition=2021', '-Ccodegen-units=1', '-Clinker-features=-lld',
           '-Dwarnings', '-Adead_code', '-Lnative=' + str(work / 'native')]
    if args.ubsan:
        cmd.append('-Clink-arg=-lubsan')
    for feature in ['sky'] + expected[prepare.CPU]:
        cmd.extend(['--cfg', f'feature="{feature}"'])
    subprocess.run([*cmd, tree / 'probe.rs', '-o', target], check=True)
    symbols = subprocess.check_output(['nm', target], text=True)
    if ' wce_run' not in symbols or re.search(r'(?i)unicorn|qemu|\buc_emu_start\b', symbols):
        raise ValueError('Unexpected CPU symbols')
    subprocess.run([target], check=True, timeout=5)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    scratch = ROOT / 'build/continuation-wince'
    parser.add_argument('--pocketpc', type=Path, default=scratch / 'pc')
    parser.add_argument('--gizmondo', type=Path, default=scratch / 'giz')
    parser.add_argument('--fetch', action='store_true', help='Allow pinned source downloads')
    parser.add_argument('--ubsan', action='store_true', help='Check C undefined behavior with GCC')
    args = parser.parse_args()
    if not args.fetch and not os.environ.get('ABYSSME_SKYEMU_SOURCES'):
        parser.error('Set ABYSSME_SKYEMU_SOURCES to a local SkyEmu tree or use --fetch')
    scratch.mkdir(parents=True, exist_ok=True)
    work = Path(tempfile.mkdtemp(prefix='check-', dir=scratch))
    print(work, flush=True)
    os.environ['TMPDIR'] = str(work)
    options = ['--ubsan'] if args.ubsan else []
    subprocess.run(['sh', ENGINE / 'build-host.sh', work / 'native', *options], check=True)
    check_profile('pc', args.pocketpc, work, args)
    check_profile('giz', args.gizmondo, work, args)


if __name__ == '__main__':
    main()
