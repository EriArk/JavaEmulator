#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Use a restored workspace, its isolated Cargo home and a native SkyEmu archive."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

from run import function, handlers, hooks

HERE = Path(__file__).resolve().parent


def probe(root, home, target, native, guests):
    env = {**os.environ, 'CARGO_HOME': str(home.resolve()), 'CARGO_TARGET_DIR': str(target.resolve()),
           'CARGO_PROFILE_DEV_OPT_LEVEL': '0', 'CARGO_PROFILE_DEV_DEBUG': '0', 'CARGO_INCREMENTAL': '0',
           'CARGO_PROFILE_DEV_BUILD_OVERRIDE_CODEGEN_UNITS': '1', 'CARGO_BUILD_JOBS': '1',
           'RUSTFLAGS': '-C linker-features=-lld -C codegen-units=1', 'ABYSS_SKY_LIB': str(native.resolve())}
    subprocess.run(['cargo', 'build', '--frozen', '-j1', '--lib', '-p', 'pocket-pe', '-p', 'pocket-cpu',
                    '--features', 'pocket-cpu/sky'], env=env, cwd=root, check=True)
    work = Path(tempfile.mkdtemp(prefix='pe-', dir=target))
    kernel = (root / 'crates/pocket-kernel/src/lib.rs').read_text()
    api = ['crates/pocket-winceapi/src/' + f for f in ('lib.rs', 'coredll.rs')]
    code = hooks(kernel) + handlers(kernel, {f: (root / f).read_text() for f in api}, real_pe=True)
    setup = root / 'crates/pocket-core/src/cab_setup.rs'
    if setup.is_file():
        code += function(setup.read_text(), 'harness') + '\n'
    (work / 'calls.rs').write_text(code)
    for name in ('loader.rs', 'checks.rs'):
        shutil.copyfile(HERE / name, work / name)
    debug = target / 'debug'
    binary = work / 'loader'
    cfg = ['--cfg', 'cab_setup'] if setup.is_file() else []
    subprocess.run(['rustc', *cfg, '--edition=2021', '-Ccodegen-units=1', '-Clinker-features=-lld', '-Dwarnings',
                    '-Ldependency=' + str(debug / 'deps'), '-Lnative=' + str(native),
                    '--extern', 'pocket_cpu=' + str(debug / 'libpocket_cpu.rlib'),
                    '--extern', 'pocket_pe=' + str(debug / 'libpocket_pe.rlib'),
                    work / 'loader.rs', '-o', binary], check=True, env=env)
    for name in ('arm.exe', 'thumb.exe'):
        subprocess.run([binary, guests / name], check=True, timeout=3)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('restored', type=Path)
    parser.add_argument('native', type=Path)
    parser.add_argument('guests', type=Path)
    args = parser.parse_args()
    probe(args.restored / 'hle', args.restored / 'cargo-home', args.restored / 'target',
          args.native, args.guests)
