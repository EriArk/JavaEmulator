#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Inside the warm, networkless portable image only. Leave all inputs read-only."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tomllib
from zipfile import ZipFile

import iphone_candidate as candidate
import iphone_link as link
from iphone_candidate import ROOT, check, offline, cargo_cache
import cargo_graph
sys.path.insert(0, str(ROOT / 'tools/portable-distribution'))
import ndk

INPUTS = '82a97f85649d8effee21eaf7e06287f01b1e01603a95cd3b31f00cdea40893e1'
ARCHIVES = '27dce69069cb054deae8bc2e08f1565bfd652473587ba0e743ed016aff604f41'
GRAPH = '03cf66a88a36c0b38e070e8b8207af395405df7c3e76c240ace9020ae954f970'
PINS = Path('/sources')
EVIDENCE = Path('/out/evidence')
CACHE = Path('/cache/graph')
STAGE = Path('/out/candidate/build/iphone')
SRC = link.ROOT
SDK = Path('/opt/android-sdk')
CMAKE = SDK / 'cmake/3.22.1/bin/cmake'
CARGO = Path('/opt/rust/bin/cargo')
NDK = SDK / 'ndk' / ndk.NDK


def require(condition, message):
    if not condition:
        raise ValueError(message)


def check_source(source):
    files = {p: candidate.regular(ROOT / p).read_bytes() for p in candidate.RECIPE}
    require(candidate.platform.kit.runtime.digest(files) == candidate.RECIPE_SHA256, 'Recipe changed')
    require(candidate.checkout_digest(source) == candidate.CHECKOUT_SHA256, 'Patched checkout changed')


def tools():
    os.environ.clear()
    os.environ.update(PATH=f'/opt/rust/bin:{CMAKE.parent}:/opt/java/openjdk/bin:/usr/bin:/bin',
                      HOME='/cache/home', TMPDIR='/tmp', ANDROID_HOME=str(SDK), ANDROID_NDK_HOME=str(NDK),
                      LC_ALL='C.UTF-8', CARGO_NET_OFFLINE='true',
                      JOBS='1', CARGO_BUILD_JOBS='1', CMAKE_BUILD_PARALLEL_LEVEL='1', CCACHE_DISABLE='1',
                      JAVA_TOOL_OPTIONS='-XX:ActiveProcessorCount=1 -Xmx384m -XX:-UsePerfData')
    Path('/cache/home').mkdir()
    require(sys.version_info >= (3, 11) and ndk.check_ndk(NDK) / 'bin' == link.NDK_BIN, 'Wrong Python or NDK')
    versions = {'python': sys.version, 'ndk': ndk.NDK}
    for tool, prefix in [('rustc', 'rustc 1.91.1 '), ('cargo', 'cargo 1.91.1 '), (CMAKE, 'cmake version 3.22.1'),
                         ('ninja', ''), (link.DRIVER, ''), (link.NDK_BIN / 'ld.lld', '')]:
        version = subprocess.check_output([tool, '--version'], text=True).splitlines()[0]
        require(version.startswith(prefix), f'Unexpected {tool}: {version}')
        versions[str(tool)] = version
    lib = subprocess.check_output(['rustc', '--print', 'target-libdir', '--target', cargo_graph.TARGET], text=True)
    require(any(Path(lib.strip()).glob('libstd-*.rlib')), 'Missing Android ARM64 Rust std')
    (EVIDENCE / 'tools.json').write_text(json.dumps(versions, indent=2) + '\n')


def check_inputs(beta, boost, inputs, templates, cargo):
    """Read-only. Inspect only the five specified inputs, never their siblings."""
    rows = (offline.BUILDER / 'platform-archives.sha256').read_text().splitlines()
    beta_pin, = [r.split()[0] for r in rows if r.split()[1] == offline.SUPPLEMENT]
    components = json.loads((ROOT / 'engines/symbian/source-lock.json').read_bytes())['components']
    headers, = [c for c in components if c['path'] == 'src/external/ext-boost']
    pins = {beta: beta_pin, boost: headers['sha256'], inputs: INPUTS}
    for p, pin in pins.items():
        require(link.digest(p) == pin, f'Wrong archive: {p.name}')
    with ZipFile(beta) as z:
        lock = tomllib.loads(z.read('touchHLE/Cargo.lock').decode())['package']
    archives = cargo_cache.archives({(p['name'], p['version']): p for p in lock})
    crates = {n: h for n, h, _ in archives}
    require(len(crates) == 133, 'Incomplete Cargo archive list')
    for folder, names in [(cargo, crates), (templates, offline.TEMPLATES)]:
        found = {str(p.relative_to(folder)) for p in folder.rglob('*') if not p.is_dir() or p.is_symlink()}
        missing = sorted(names.keys() - found)
        require(found == names.keys(), f'{folder}: missing {len(missing)} {missing[:3]}, extra {len(found - names.keys())}')
        for name, pin in names.items():
            require(link.digest(folder / name) == pin, f'Wrong input: {name}')
            pins[folder / name] = pin
    return ''.join(f'{h}  {p}\n' for p, h in pins.items())


def prepare():
    beta = PINS / offline.SUPPLEMENT
    boost = PINS / '12-src_external_ext-boost.zip'
    inputs = PINS / 'platform-inputs.zip'
    templates = PINS / 'templates'
    cargo = PINS / 'cargo'
    manifest = check_inputs(beta, boost, inputs, templates, cargo)
    (EVIDENCE / 'inputs.sha256').write_text(manifest)
    offline.restore(beta, templates, SRC, boost)
    check_source(SRC)
    offline.stage(inputs, INPUTS, SRC)
    cmd = [sys.executable, '-B', ROOT / 'tools/iphone-probe/cargo_graph.py', SRC, cargo, CACHE]
    subprocess.run(cmd, check=True)
    # cargo_graph owns creation of this fresh directory at its final absolute path.
    os.environ['CARGO_HOME'] = str(CACHE / 'cargo-home')
    for name, pin in [('archives.sha256', ARCHIVES), ('resolved.tsv', GRAPH)]:
        require(link.digest(CACHE / name) == pin, f'Unexpected {name}')
    for name in ('archives.sha256', 'resolved.tsv', 'metadata.json', 'tree.txt'):
        shutil.copyfile(CACHE / name, EVIDENCE / name)
    notice = EVIDENCE / 'notice-metadata.json'
    with notice.open('xb') as output:
        subprocess.run(['cargo', 'metadata', '--frozen', '--format-version', '1'], cwd=SRC, stdout=output, check=True)
    require(len(json.loads(notice.read_bytes())['packages']) == 141, 'Incomplete unfiltered Cargo metadata')


def launcher(path, script):
    path.write_text('#!/bin/sh\nset -eu\n' + script + '\n')
    path.chmod(0o700)


def build():
    # Instrument only the SDL configure and the final cargo rustc invocation.
    # build-core.sh sets its own target linker, so append -C linker after its --.
    shim = CACHE.parent / 'launch'
    shim.mkdir()
    env = dict(os.environ, PATH=f'{shim}:' + os.environ['PATH'])
    hook = Path(link.__file__).resolve()
    launch = f'python3;-B;{hook};sdl'
    launcher(shim / 'cmake', f'''if [ "$1" = -S ]; then
  set -- "$@" "-DCMAKE_C_LINKER_LAUNCHER={launch}" "-DCMAKE_CXX_LINKER_LAUNCHER={launch}"
fi
exec {CMAKE} "$@"''')
    subprocess.run(['sh', '-x', offline.FRONTEND / 'build-sdl.sh', PINS / offline.SUPPLEMENT],
                   cwd=SRC, env=env, check=True)
    require(json.loads((EVIDENCE / 'sdl.json').read_bytes())['sha256'] == link.digest(link.SDL),
            'CMake link and installed SDL differ')
    (shim / 'cmake').unlink()
    driver = shim.parent / link.DRIVER.name
    launcher(driver, f'exec python3 -B {hook} core {link.DRIVER} "$@"')
    launcher(shim / 'cargo', f'''if [ "$1" = rustc ]; then set -- "$@" -C linker={driver}; fi
exec {CARGO} "$@"''')
    subprocess.run(['sh', '-x', offline.FRONTEND / 'build-core.sh'], cwd=SRC, env=env, check=True)


def finish():
    link.verify_links(EVIDENCE.parent)
    check_source(SRC)
    inputs = PINS / 'platform-inputs.zip'
    offline.stage(inputs, INPUTS, SRC, STAGE)
    subprocess.run([sys.executable, '-B', check.__file__, inputs, INPUTS, SRC, STAGE], check=True)
    subprocess.run(['java', '-XX:+UseSerialGC', offline.FRONTEND / 'tests/SdlHostCheck.java', STAGE], check=True)
    hashes = link.verify(EVIDENCE.parent)
    for kind, product in link.PRODUCTS.items():
        (EVIDENCE / (kind + '.elf.txt')).write_text(check.prepare.readelf(product, '-h', '-l', '-d', '--dyn-syms'))
    result = dict(recipe=candidate.RECIPE_SHA256, checkout=candidate.CHECKOUT_SHA256, outputs=hashes)
    (EVIDENCE / 'pair.json').write_text(json.dumps(result, indent=2) + '\n')


if __name__ == '__main__':
    if sys.argv[1:2] == ['inputs']:
        require(len(sys.argv) == 7, 'Expected inputs BETA_ZIP BOOST_ZIP PLATFORM_ZIP TEMPLATES CARGO_ARCHIVES')
        manifest = check_inputs(*(Path(p).absolute() for p in sys.argv[2:]))
        print(f'Checked {len(manifest.splitlines())} pinned inputs. No extraction or compilation.')
        sys.exit(0)
    require(sys.argv[1:] == ['build'] and Path.cwd() == ROOT == Path('/work'), 'Use the isolated builder')
    os.umask(0o077)
    EVIDENCE.mkdir()
    tools()
    prepare()
    build()
    finish()
