#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare the standalone cartridge and LCD cores for a private test build."""
import argparse
from hashlib import sha256
import json
import os
from pathlib import Path
import re
from urllib.request import urlopen
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
UPSTREAM = {
    'cub': 'ONLYUSEmeFEET/cubspielecom-libretro/ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db',
    'maestro': 'RetrogamingNaBalkone/GMaestro/c49773ac86ef0cbf6a79a5cc70d825fd89c23a09',
    'mame': 'libretro/mame/5f5a07748ce5c239c4118463ce8e6473743d4859',
    'cpu': 'visrealm/vrEmu6502/aae98cb14386d832cb7357c99626520b6590bc24',
}
HASHES = {name: digest for digest, name in (line.split() for line in
          (HERE / 'inputs.sha256').read_text().splitlines())}
LOCK = HERE.parents[1] / 'symbian/source-lock.json'
LUNA = '27-src_external_lunasvg.zip'
HASHES[LUNA] = next(p['sha256'] for p in json.loads(LOCK.read_text())['components']
                    if p['archive'] == LUNA)


def source(name, local):
    if local:
        data = (Path(local) / name).read_bytes()
    elif name == LUNA:
        if not os.environ.get('LUNASVG_ARCHIVE'):
            raise ValueError(f'Set LUNASVG_ARCHIVE to {LUNA} from the locked Symbian bundle')
        data = Path(os.environ['LUNASVG_ARCHIVE']).read_bytes()
    else:
        module, path = name.split('/', 1)
        with urlopen(f'https://raw.githubusercontent.com/{UPSTREAM[module]}/{path}', timeout=40) as req:
            data = req.read(1 << 20)
    if sha256(data).hexdigest() != HASHES[name]:
        raise ValueError(f'Unexpected source file {name}')
    return data


def method(text, name):
    start = text.index('void ' + name + '(')
    end = text.index('\n}', start)
    return text[start:end + 2] + '\n'


def epoch_cpu(tree, dest):
    """Use the standalone CPU with the 78C06 dispatch tables, timer and missing operations."""
    dest.mkdir()
    base = tree / 'maestro/src/cpu'
    nec = tree / 'mame/src/devices/cpu/upd7810'
    files = {p.name: p.read_text() for p in base.iterdir()}
    tables = (nec / 'upd7810_table.cpp').read_text()
    tables = tables[tables.index('const struct upd7810_device::opcode_s upd7810_device::s_op48_78c06'):]
    if tables.count('const struct upd7810_device::opcode_s') != 8:
        raise ValueError('Expected the eight 78C06 opcode tables')
    tables = tables.replace('s_opXX_78c06', 's_opXX_7810').replace('_78c06', '')
    files['upd7810_table.cpp'] = ('// license:BSD-3-Clause\n// copyright-holders:Juergen Buchmueller\n'
                                 '#include "upd7810.h"\n' + tables)

    ops = files['upd7810_opcodes.cpp']
    reference = (nec / 'upd7810_opcodes.cpp').read_text()
    needed = set(re.findall(r'&upd7810_device::(\w+)', tables))
    existing = set(re.findall(r'void upd7810_device::(\w+)\(', ops))
    extra = sorted(needed - existing)
    files['upd7810_opcodes.cpp'] = ops + ''.join(
        method(reference, 'upd7810_device::' + name) for name in extra)
    declarations = ''.join('    void ' + name + '();\n' for name in extra)
    files['upd7810.h'] = files['upd7810.h'].replace('    uint8_t buttons;', declarations +
        '    uint8_t buttons, m_halt;\n    void control(uint8_t);\n    uint8_t input();')

    cpu = files['upd7810.cpp']
    reference = (nec / 'upd7810.cpp').read_text()
    # Port A selects the LCDs and key rows. Port B holds the parallel data.
    cpu = cpu.replace('m_pa_in = buttons;', 'm_pa_in = 0xff;')
    cpu = cpu.replace('data = read_pc();', 'm_pc_in = input();\n\t\tdata = read_pc();')
    cpu = cpu.replace('m_pa_pullups & m_ma);', 'm_pa_pullups & m_ma);\n\t\tcontrol(data);')
    # The C06 uses the C05 timer. Do not spin when software writes a zero divisor.
    timer = method(reference, 'upd78c05_device::handle_timers')
    timer = timer.replace('upd78c05_device', 'upd7810_device').replace(
        'while ( m_ovc0 <= 0 )', 'if (!TM0) { m_ovc0 = 0; return; }\n\t\t\twhile ( m_ovc0 <= 0 )')
    cpu = cpu.replace(method(cpu, 'upd7810_device::handle_timers'), timer)
    irq = method(reference, 'upd7810_device::upd7810_take_irq')
    # The board has no external IRQ callback or device scheduler.
    irq = re.sub(r'^\s*(?:int irqline = 0;|irqline = .*;|if \(irqline\)|standard_irq_callback\(.*;)$',
                 '', irq, flags=re.M)
    cpu = cpu.replace(method(cpu, 'upd7810_device::upd7810_take_irq'), irq)
    cpu = cpu.replace('int cc;', 'if (m_halt) { --m_icount; handle_timers(1); upd7810_take_irq(); continue; }\n\t\tint cc;')
    files['upd7810.cpp'] = cpu
    for name, data in files.items():
        (dest / name).write_text('// Adapted for AbyssME Epoch, December 2026. See NOTICE.txt.\n' +
                                 data.replace('upd7810_device', 'EpochCpu'))


def gameking_cpu(tree, dest):
    """Preserve memory reads at $fffa–$ffff. Vector pulls use the ST2204 program bank."""
    dest.mkdir()
    core = tree / 'cpu/src'
    (dest / 'vrEmu6502.h').write_bytes((core / 'vrEmu6502.h').read_bytes())
    text = (core / 'vrEmu6502.c').read_text()
    changes = [
        ('malloc(sizeof(VrEmu6502))', 'calloc(1, sizeof(VrEmu6502))'),
        ('read16(vr6502, RESET_VEC)', 'st_vector(RESET_VEC, false)'),
        ('vr6502->pc = read16(vr6502, addr);',
         'vr6502->flags &= ~FlagD;\n  vr6502->step = 6;\n  vr6502->pc = st_vector(addr, true);'),
        ('vr6502->pc = read16(vr6502, 0xFFFE);', 'vr6502->pc = st_vector(0xfffe, false);'),
        ('vr6502->pc |= pop(vr6502) << 8;\n}', 'vr6502->pc |= pop(vr6502) << 8;\n  st_return();\n}'),
    ]
    for old, new in changes:
        if text.count(old) != 1:
            raise ValueError(f'Unexpected vrEmu6502 source for {old!r}')
        text = text.replace(old, new)
    (dest / 'vrEmu6502.c').write_text('// Adapted for AbyssME GameKing, December 2026. See NOTICE.txt.\n' + text)


def notices(tree, output):
    terms = (tree / 'mame/docs/legal/BSD-3-Clause').read_text().replace(
        '<YEAR> <COPYRIGHT HOLDER>', 'Juergen Buchmueller, Curt Coder, Wilbert Pol, hap, Henrik Algestam and AJR')
    files = ['cpu/LICENSE', 'maestro/NOTICE', 'maestro/third_party/MAME-BSD.txt', 'maestro/LICENSE']
    sections = [(HERE / 'NOTICE.txt').read_text(), terms] + [(tree / f).read_text() for f in files]
    sections += [(HERE / f).read_text() for f in ('MICROVISION.txt', 'BRICK.txt', 'SHARP.txt', 'SEGMENTS.txt')]
    sections.extend([(HERE / 'GAMECOM.txt').read_text(), (tree / 'cub/LICENSE').read_text()])
    sections.append((HERE / 'vsmile/NOTICE.txt').read_text(encoding='utf-8'))
    sections.append((HERE / 'leapster/NOTICE.txt').read_text(encoding='utf-8'))
    with ZipFile(tree / LUNA) as archive:
        for name in ('LICENSE', 'plutovg/LICENSE', 'plutovg/source/FTL.TXT'):
            sections.append(name + '\n' + archive.read(name).decode().replace('\r\n', '\n'))
        for module in ('image', 'image-write', 'truetype'):
            name = 'plutovg/source/plutovg-stb-' + module + '.h'
            text = archive.read(name).decode().replace('\r\n', '\n')
            start = text.index('ALTERNATIVE A - MIT License')
            sections.append(name + '\n' + text[start:text.index('\n-----', start)])
    output.write_bytes(('\n\n'.join(part.rstrip() for part in sections) + '\n').encode())


def prepare(tree):
    local = os.environ.get('ABYSSME_POCKET_SOURCES')
    tree.mkdir(parents=True, exist_ok=True)
    for name in HASHES:
        data = source(name, local)
        target = tree / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    actual = {p.relative_to(tree).as_posix() for p in tree.rglob('*') if p.is_file()}
    if actual != HASHES.keys():
        raise ValueError(f'Unexpected source inventory in {tree}')
    print('Verified the standalone handheld source files')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('sources', type=Path, help='Output for the verified source subset')
    cli.add_argument('--build', type=Path, help='Work directory for the two adapted CPUs')
    cli.add_argument('--notice', type=Path, help='Write the combined license file')
    args = cli.parse_args()
    prepare(args.sources)
    if args.notice:
        notices(args.sources, args.notice)
    if args.build:
        args.build.mkdir(exist_ok=True, parents=True)
        epoch_cpu(args.sources, args.build / 'epoch')
        gameking_cpu(args.sources, args.build / 'st2204')
        # Extract only after checking the hash of the complete dependency.
        with ZipFile(args.sources / LUNA) as archive:
            archive.extractall(args.build / 'lunasvg')
