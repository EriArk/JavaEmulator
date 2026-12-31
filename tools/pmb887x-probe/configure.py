#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Configure the PMB-only QEMU tree and check the Ninja plan without building it."""
import argparse
from collections import Counter
import json
import os
from pathlib import Path
import re
import shlex
import subprocess

TARGET = 'qemu-system-arm'
PAGE_SIZE = '-Wl,-z,max-page-size=65536'
PMB = 'hw/arm/pmb887x/'
EMBEDDED = {PMB + 'gen/' + name for name in ('brom.c', 'brom_data.h', 'dsp_rom.c')}
OPTIONS = [
    '--target-list=arm-softmmu', '--disable-download', '--disable-install-blobs',
    '--disable-tests', '--disable-docs', '--disable-tools', '--disable-containers',
    '--container-command=no', '--disable-plugins', '--disable-rust', '--disable-libvduse',
    '--disable-vhost-user', '--disable-guest-agent', '--disable-werror',
    '--with-devices-arm=abyssme', '--without-default-devices', '--without-default-features',
    '--enable-tcg', '--enable-vnc', '--enable-pixman', '--enable-fdt=system',
    '--audio-drv-list=', '--extra-ldflags=' + PAGE_SIZE, '-Doptimization=1',
]


def configure(qemu, toolchain):
    occupied = ('build.ninja', 'config-host.mak', 'pyvenv', 'config-temp')
    if Path.cwd().is_relative_to(qemu) or any(Path(name).exists() for name in occupied):
        raise ValueError('Use a fresh out-of-tree build directory')
    subprocess.run([qemu / 'configure', *toolchain, *OPTIONS], check=True,
                   env=dict(os.environ, PIP_NO_INDEX='1', PIP_DISABLE_PIP_VERSION_CHECK='1',
                            GIT_TERMINAL_PROMPT='0', GIT_ALLOW_PROTOCOL=''))


def check_devices():
    config = Path('arm-softmmu-config-devices.mak')
    devices = set()
    for line in config.read_text().splitlines():
        match = re.fullmatch(r'(CONFIG_[A-Z0-9_]+)=y', line)
        if not match or match[1] in devices:
            raise ValueError(f'Invalid or duplicate device setting in {config}: {line}')
        devices.add(match[1])
    for key in ('PMB887X', 'CFI_FLASH', 'PCM_OUT', 'LCD', 'KEY_MATRIX', 'GSM_SIM'):
        if f'CONFIG_{key}' not in devices:
            raise ValueError(f'Missing device CONFIG_{key}')

    # Ninja consumes Meson's C header. Check every definition against the
    # Kconfig output, including options outside the required set above.
    header = config.with_suffix('.h')
    pending = {f'#define {name} 1' for name in devices}
    for line in header.read_text().splitlines():
        directive = ' '.join(line.split())
        if not directive.startswith('#') or directive == '#pragma once':
            continue
        if directive not in pending:
            raise ValueError(f'Unexpected or duplicate directive in {header}: {directive}')
        pending.remove(directive)
    if pending:
        raise ValueError(f'Missing {min(pending)!r} in {header} ({len(pending)} missing)')
    return len(devices)


def check_options():
    options = {row['name']: row['value'] for row in
               json.loads(Path('meson-info/intro-buildoptions.json').read_text())}
    for key, value in {
        'wrap_mode': 'nodownload', 'install_blobs': False, 'default_devices': False,
        'auto_features': 'disabled', 'tests': False, 'plugins': False, 'tools': 'disabled',
        'guest_agent': 'disabled', 'docs': 'disabled', 'audio_drv_list': [],
        'rust': 'disabled', 'vhost_user': 'disabled', 'libvduse': 'disabled',
        'tcg': 'enabled', 'vnc': 'enabled', 'pixman': 'enabled', 'fdt': 'system',
    }.items():
        if options.get(key) != value:
            raise ValueError(f'Unexpected Meson option {key}={options.get(key)!r}')
    host = Path('config-host.mak').read_text().splitlines()
    if 'TARGET_DIRS=arm-softmmu' not in host:
        raise ValueError('Expected only the ARM system target')
    if 'CONTAINER_COMMAND=no' not in host or any('--online' in line.split() for line in host):
        raise ValueError('Unexpected container or online setup')
    if '#define HOST_AARCH64 1' not in Path('config-host.h').read_text().splitlines():
        raise ValueError('Expected the AArch64 host configuration')
    installed = json.loads(Path('meson-info/intro-installed.json').read_text())
    if any('/pc-bios/' in name or name.endswith('.desktop') for name in installed):
        raise ValueError('Unexpected firmware or desktop installation')
    return check_devices()


def check_sources(qemu, sources):
    required = {
        PMB + 'board.c', PMB + 'abyssme_rom.c', PMB + 'dsp/runtime.c', PMB + 'dsp/tcg.c',
        'hw/block/cfi-flash/storage.c', 'hw/audio/pcm-out.c', 'hw/audio/speaker.c',
        'hw/lcd/lcd.c', 'hw/input/key-matrix.c', 'hw/gsm/gsm-network.c',
        'subprojects/tomlc17/src/tomlc17.c', 'ui/input-keymap.c', 'ui/vnc.c',
        'target/arm/tcg/translate.c', 'tcg/tcg.c', 'util/cpuinfo-aarch64.c',
    }
    for folder in (PMB, 'hw/block/cfi-flash', 'hw/lcd', 'hw/gpu', 'hw/pmic'):
        for path in (qemu / folder).rglob('*.c'):
            name = path.relative_to(qemu).as_posix()
            if '/tests/' not in name:
                required.add(name)
    if any((qemu / name).exists() for name in EMBEDDED):
        raise ValueError('Unexpected embedded ROM input')
    forbidden = EMBEDDED | {'util/vhost-user-server.c', 'hw/arm/strongarm.c', 'hw/arm/virt.c',
                            'target/arm/tcg/gicv5-cpuif.c', 'hw/intc/arm_gicv5.c', 'hw/intc/arm_gicv5_common.c'}
    unexpected = {name for name in sources if name in forbidden or name.startswith(
        ('pc-bios/', 'roms/', 'rust/', 'tests/', PMB + 'dsp/tests/'))}
    if unexpected or required - sources:
        raise ValueError(f'Missing sources {sorted(required - sources)}, unexpected {sorted(unexpected)}')


def link_targets(inputs):
    # Absolute archives are system dependencies, not targets in this build.
    return {TARGET} | {p for p in inputs if p.endswith('.a') and not Path(p).is_absolute()}


def check_link(commands, inputs):
    outputs = link_targets(inputs)
    if set(commands) != outputs:
        raise ValueError(f'Unexpected or missing link commands: {sorted(set(commands) ^ outputs)}')
    objects = Counter()
    for output, command in commands.items():
        args = shlex.split(command)
        if any(arg.startswith('@') or ',@' in arg for arg in args):
            raise ValueError(f'Unexpanded response file for {output}')
        if output == TARGET:
            if args.count('-o') != 1 or ('-o', TARGET) not in zip(args, args[1:]):
                raise ValueError(f'Expected a link command for {TARGET}')
            if [arg for arg in args if 'max-page-size' in arg] != [PAGE_SIZE]:
                raise ValueError(f'Expected {PAGE_SIZE} for {TARGET}')
            archives = [arg for arg in args if arg.endswith('.a') and not Path(arg).is_absolute()]
            if sorted(archives) != sorted(outputs - {TARGET}):
                raise ValueError(f'Wrong local archives for {TARGET}: {archives}')
            # The final choice for -lfoo belongs to the linker. Explicit
            # library paths, including system libraries, must be graph inputs.
            libraries = {arg for arg in args if not arg.startswith('-')
                         and re.search(r'\.(?:a|so(?:\.[0-9]+)*)$', arg)}
            if libraries - inputs:
                raise ValueError(f'Undeclared link libraries: {sorted(libraries - inputs)}')
        else:
            # Meson removes the old archive before calling ar. That removal
            # alone does not establish which archive receives the objects.
            if '&&' in args:
                args = args[args.index('&&') + 1:]
            if output not in args:
                raise ValueError(f'Missing archive output {output}')
        objects.update(arg for arg in args if arg.endswith('.o'))
    expected = Counter(p for p in inputs if p.endswith('.o'))
    if objects != expected:
        raise ValueError(f'Missing link objects {sorted(expected - objects)}, '
                         f'extra or repeated {sorted(objects - expected)}')


def link_commands(ninja, targets, inputs):
    # "ninja -t commands" leaves @file references in place. Ask Ninja itself
    # to expand them, keeping argument order and only this executable's closure.
    outputs = link_targets(inputs)
    rules = {name: rule for name, rule in (line.rsplit(': ', 1) for line in targets.splitlines())
             if name in outputs}
    if rules.keys() != outputs:
        raise ValueError(f'Missing Ninja link targets {sorted(outputs - rules.keys())}')
    commands = {}
    for row in json.loads(ninja('-t', 'compdb', '-x', *sorted(set(rules.values())))):
        name = row['output']
        if name in outputs:
            if name in commands:
                raise ValueError(f'Duplicate Ninja link command for {name}')
            commands[name] = row['command']
    check_link(commands, inputs)
    return commands


def object_map(qemu, build, inputs):
    # Meson also defines unbuilt tests. Only the transitive inputs of this
    # executable establish whether a source belongs to the requested build.
    objects = {name for name in inputs if name.endswith('.o')}
    rows = {}
    for item in json.loads((build / 'compile_commands.json').read_text()):
        obj = item['output']
        if obj not in objects:
            continue
        if obj in rows:
            raise ValueError(f'Duplicate compilation record for {obj}')
        path = Path(item['directory']) / item['file']
        path = Path(os.path.abspath(path))
        if path.is_relative_to(qemu):
            name = path.relative_to(qemu).as_posix()
        else:
            name = 'generated/' + path.relative_to(build).as_posix()
        rows[obj] = name
    if objects != rows.keys():
        raise ValueError(f'Unmapped Ninja objects {sorted(objects - rows.keys())}')
    return rows


def object_manifest(rows):
    return ''.join(f'{name}\t{obj}\n' for obj, name in sorted(rows.items()))


def inspect(qemu):
    devices = check_options()
    rules = Path('build.ninja').read_text()
    if any(name in rules for name in EMBEDDED):
        raise ValueError('Unexpected embedded ROM rule')

    def ninja(*args):
        return subprocess.check_output(['ninja', *args], text=True)

    plan = ninja('-n', '-j1', TARGET)
    targets = ninja('-t', 'targets', 'all')
    inputs = set(ninja('-t', 'inputs', TARGET).splitlines())
    if 'pyvenv/functests.group:' in targets or 'pc-bios/' in targets:
        raise ValueError('Unexpected online test or firmware target')
    rows = object_map(qemu, Path.cwd(), inputs)
    sources = {name for name in rows.values() if not name.startswith('generated/')}
    check_sources(qemu, sources)
    commands = link_commands(ninja, targets, inputs)
    Path('pmb-link.json').write_text(json.dumps(commands, sort_keys=True, indent=2) + '\n')
    Path('pmb-targets.txt').write_text(targets)
    Path('pmb-objects.tsv').write_text(object_manifest(rows))
    Path('pmb-dry-run.txt').write_text(plan)
    count = sum(name.startswith(PMB) for name in sources)
    print(f'{TARGET} plan verified with {devices} device options, {len(rows)} objects, '
          f'{len(sources)} source files and {count} PMB files')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('qemu', type=Path, help='prepared QEMU tree')
    parser.add_argument('--check-only', action='store_true', help='inspect the current build directory')
    args = parser.parse_args()
    root = args.qemu.resolve(strict=True)
    if not args.check_only:
        configure(root, ['--cross-prefix=aarch64-linux-gnu-', '--cc=aarch64-linux-gnu-gcc',
                         '--cxx=aarch64-linux-gnu-g++', '--host-cc=gcc'])
    inspect(root)
