#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare a single rustc leaf using pinned PocketHLE sources and cached crates."""
import argparse
from hashlib import sha256
from pathlib import Path
import re
import shutil
import sys

from game import HERE, IMPORTS

sys.path.insert(0, str(HERE.parent))
from run import ENGINE, function, hooks, prepare as engine


def block(source, header):
    start = source.index(header)
    return source[start:source.index('\n}', start) + 2] + '\n'


def pc_loop(kernel):
    """Recompile the changed loop verbatim, keeping the cached Process and kernel state."""
    code = '''
use std::time::{Duration, Instant};
use pocket_cpu::{dump_regs, dump_mem_around, dump_stack_code_addrs, regs::ArmReg, StopReason};
use pocket_kernel::{FrameHook, FrameAction, native_thunks, profile, SYNTHETIC_FRAMEBUFFER_BASE,
                    PROCESS_EXIT_TRAMPOLINE_VA, KERNEL_TRAP_BASE, KERNEL_TRAP_SIZE, WINCE_BREAKPOINT};
use pocket_pe::{machine, LoadedImage};
'''
    for name in ('PRESENT_POLL_INTERVAL', 'PRESENT_POLL_BACKOFF', 'DIRECT_PRESENT_TRUST'):
        code += re.search(rf'^const {name}: .*$', kernel, re.M)[0] + '\n'
    for name in ('sync_guest_framebuffer', 'run_main_loop', 'image_uses_thumb_entry', 'run_main_loop_with_hook'):
        code += function(kernel, name) + '\n'
    return code


def prepare(profile, source, out, baseline):
    digests = {path: digest for digest, path in
               (line.split() for line in (ENGINE / 'sources.sha256').read_text().splitlines())}

    def read(path):
        data = (source / path).read_bytes()
        if sha256(data).hexdigest() != digests[f'{profile}/{path}']:
            raise ValueError(f'Unexpected {profile} source {path}')
        return data.decode()

    out.mkdir()
    (out / 'LICENSE-MIT').write_text(read('LICENSE-MIT'))
    kernel_src = 'crates/pocket-kernel/src/'
    if baseline:
        kernel = read(kernel_src + 'lib.rs')
    else:
        root = out / 'overlay'
        engine.overlay(profile, source, root)
        kernel = (root / kernel_src / 'lib.rs').read_text()
        if kernel.count('.map(|result| arm_key_result(thunk, result))') != (2 if profile == 'giz' else 1):
            raise ValueError('Expected the key result conversion on every thunk dispatch')
    api = read('crates/pocket-winceapi/src/lib.rs')
    core = read('crates/pocket-winceapi/src/coredll.rs')
    gx = read('crates/pocket-winceapi/src/gx.rs')
    start = api.index('pub struct CallCtx')
    code = api[start:api.index('\n', api.index('pub type Handler =', start))] + '\n'
    if not baseline:
        code += '#[cfg(not(feature = "sky"))] compile_error!("Enable sky for this probe");\n'
        code += function(kernel, 'arm_key_result') + '\n'
    helpers = ['guest_pitch_bytes', 'gx_open_input', 'gx_get_default_keys', 'gx_get_display_properties']
    if profile == 'pc':
        code += 'use pocket_kernel::run_main_loop;\n' if baseline else pc_loop(kernel)
        helpers += ['page_align_up', 'initial_guest_pitch', 'ensure_fb_mapped',
                    'gx_open_display', 'gx_begin_draw', 'gx_end_draw', 'sample_signature']
        code += re.search(r'^const VK_LBUTTON: .*$', core, re.M)[0] + '\n'
        code += function(core, 'queued_key_transition') + '\n'
    else:
        if baseline:
            code += 'fn arm_key_result(_: &Thunk, v: DispatchOutcome) -> DispatchOutcome { v }\n'
        code += hooks(kernel)
        code += block(kernel, 'pub struct Thunk {') + block(kernel, 'pub enum DispatchOutcome')
        code += '#[derive(Clone, Copy)]\n' + block(kernel, 'pub enum InputEvent')
        code += re.search(r'^pub const SYNTHETIC_FRAMEBUFFER_BASE: .*$', kernel, re.M)[0] + '\n'
        code += function(kernel, 'gapi_uses_columns') + '\n'
        for module in ('async_keys', 'gapi'):
            (out / f'{module}.rs').write_text(read(f'crates/pocket-kernel/src/{module}.rs'))
        shutil.copyfile(HERE / 'reborn.rs', out / 'reborn.rs')
    for name in helpers:
        code += function(gx, name) + '\n'
    for name in ('key_state_value', 'get_async_key_state'):
        code += function(core, name) + '\n'
    # Require the exact registered symbols and DLLs from the PE, including GAPI mangling.
    code += 'const HANDLERS: &[(&str, &str, Handler)] = &[\n'
    for dll, names in IMPORTS:
        module = gx if dll == 'gx.dll' else core
        if f'let dll = "{dll}";' not in module:
            raise ValueError(f'Unexpected registration for {dll}')
        for symbol in names:
            entry = re.search(r'd\.register_handler\(\s*dll,\s*"' + re.escape(symbol)
                              + r'",\s*(\w+),?\s*\);', module)
            if not entry:
                raise ValueError(f'Unregistered {dll}!{symbol}')
            code += f'    ("{dll}", "{symbol}", {entry[1]}),\n'
    (out / 'calls.rs').write_text(code + '];\n')
    shutil.copyfile(HERE / 'play.rs', out / 'play.rs')
    print(profile, 'verified sources and seven API registrations')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('profile', choices=['pc', 'giz'])
    parser.add_argument('source', type=Path)
    parser.add_argument('out', type=Path)
    parser.add_argument('--baseline', action='store_true', help='Pair with the old cached kernel')
    args = parser.parse_args()
    prepare(args.profile, args.source, args.out, args.baseline)
