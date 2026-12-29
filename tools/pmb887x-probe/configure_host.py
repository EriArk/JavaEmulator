#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Exercise QEMU's offline configuration on Linux without an ARM64 toolchain.

The compiler probes are native. The declared CPU, development headers, pkg-config
metadata and Python bootstrap are stand-ins. Never build or package this tree.
"""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import sys
import zipfile

import configure

# Pure Python Meson 1.11.1 from PyPI, identical to the fork's build wheel.
MESON_SHA256 = '9b3a023657e393dbc5335b95c561337d49b7a458f5541e47ec44f2cc566e0d80'

# Only the venv bootstrap is intercepted. Keep configure and Meson unmodified.
PYTHON = r'''#!/bin/sh
set -eu
case "${2:-}" in
    */python/scripts/mkvenv.py)
        case "$3" in
            create)
                test "$4" = pyvenv
                mkdir -p pyvenv/bin
                printf '%s\n' "#!$PROBE_PYTHON" 'from mesonbuild.mesonmain import main' \
                    'raise SystemExit(main())' > pyvenv/bin/meson
                chmod +x pyvenv/bin/meson
                echo "$0" ;;
            ensuregroup)
                case "$*" in
                    *--online*) exit 1 ;;
                    *' meson'|*' tooling') echo "Host probe skips mkvenv $*" >&2 ;;
                    *) exit 1 ;;
                esac ;;
            *) exit 1 ;;
        esac ;;
    *) exec "$PROBE_PYTHON" "$@" ;;
esac
'''

# Only permit compiler identification, configure snippets and Meson test files.
COMPILER = r'''#!/bin/sh
set -eu
for arg in "$@"; do
    case "$arg" in
        config-temp/qemu-conf.[co]|*/testfile.c|*/testfile.cpp|*sanity_check_for_*) ;;
        *.c|*.cpp|*.S|*.o|*.rsp) echo "Refusing to build $arg" >&2; exit 1 ;;
    esac
done
sensor=/sys/class/thermal/thermal_zone0/temp
if test -r "$sensor"; then
    while read -r temp < "$sensor" && test "$temp" -ge 74000; do sleep 0.08; done
fi
exec "/usr/bin/${0##*/}" "$@"
'''


def fixtures(wheel):
    if hashlib.sha256(wheel.read_bytes()).hexdigest() != MESON_SHA256:
        raise ValueError('Supply the reviewed Meson 1.11.1 pure Python wheel')
    root = Path.cwd() / 'probe-only'
    root.mkdir()
    with zipfile.ZipFile(wheel) as archive:
        archive.extractall(root / 'meson')
    for name, script in [('python', PYTHON), ('gcc', COMPILER), ('g++', COMPILER)]:
        program = root / name
        program.write_text(script)
        program.chmod(0o700)
    (root / 'glib.h').write_text('#define GLIB_SIZEOF_SIZE_T __SIZEOF_SIZE_T__\n')
    (root / 'libfdt_env.h').touch()
    (root / 'libfdt.h').write_text(
        '#include <stddef.h>\nstatic inline int fdt_find_max_phandle(void *a, void *b) { return 0; }\n')
    subprocess.run(['ar', 'cr', root / 'libfdt.a'], check=True)
    for name, version in [('glib-2.0', '2.80.0'), ('pixman-1', '0.42.2')]:
        (root / (name + '.pc')).write_text(
            f'Name: {name}\nDescription: configure only\nVersion: {version}\nCflags: -I{root}\n')
    os.environ.update(PROBE_PYTHON=sys.executable, PYTHONNOUSERSITE='1', PYTHONHASHSEED='0',
                      PYTHONPATH=str(root / 'meson'), PYTHONDONTWRITEBYTECODE='1',
                      PKG_CONFIG='pkg-config', HOME=str(root))
    for key in ('PATH', 'CPATH', 'LIBRARY_PATH', 'PKG_CONFIG_PATH'):
        os.environ[key] = os.pathsep.join(filter(None, [str(root), os.environ.get(key)]))
    return root


def generate():
    outputs = {
        'config-poison.h': '#pragma GCC poison CONFIG_PMB887X',
        'qemu-options.def': 'QEMU_OPTION_vnc',
        'qapi/qapi-types-ui.h': 'Q_KEY_CODE_LEFT',
        'trace/trace-root.h': 'TRACE_ROOT_GENERATED_TRACERS_H',
        'ui/input-keymap-qcode-to-linux.c.inc': '[Q_KEY_CODE_LEFT] = 0x69',
        'gdbstub/gdbstub-xml.c': 'arm-core.xml',
    }
    for mode in ('a32', 't16', 't32'):
        outputs[f'libsystem_arm.a.p/decode-{mode}.c.inc'] = f'bool disas_{mode}('
    plan = subprocess.check_output(['ninja', '-n', '-j1', *outputs], text=True).splitlines()
    if len(plan) != len(outputs) or any('] Generating ' not in line for line in plan):
        raise ValueError(f'Expected only the requested generators, got {plan}')
    subprocess.run(['ninja', '-j1', *outputs], check=True)
    for name, marker in outputs.items():
        if marker not in Path(name).read_text():
            raise ValueError(f'Missing {marker!r} in {name}')
    if Path(configure.TARGET).exists() or any(Path.cwd().rglob('*.o')):
        raise ValueError('Unexpected compiler output in the host probe')
    print(f'Checked {len(outputs)} generated files without building QEMU')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('qemu', type=Path, help='a dedicated prepared QEMU tree')
    parser.add_argument('output', type=Path, help='a new directory outside the source tree')
    parser.add_argument('wheel', type=Path, help='local meson-1.11.1-py3-none-any.whl')
    parser.add_argument('--generate', action='store_true', help='exercise nine non-compiling rules')
    args = parser.parse_args()
    qemu = args.qemu.resolve(strict=True)
    wheel = args.wheel.resolve(strict=True)
    if args.output.resolve().is_relative_to(qemu):
        parser.error('Keep stand-ins outside the prepared tree')
    args.output.mkdir()
    os.chdir(args.output)
    root = fixtures(wheel)
    print('Host probe only. No ARM64 toolchain or usable target libraries.', flush=True)
    configure.configure(qemu, ['--cross-prefix=', '--cpu=aarch64', '--cc=gcc', '--cxx=g++',
                               '--host-cc=gcc', '--python=' + str(root / 'python')])
    configure.inspect(qemu)
    if args.generate:
        generate()


if __name__ == '__main__':
    main()
