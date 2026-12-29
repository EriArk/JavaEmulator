#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prepare only reviewed board sources and check the two Android payloads."""
import argparse
from hashlib import sha256
import os
from pathlib import Path
import shutil
import subprocess
from zipfile import BadZipFile, ZipFile

PORT = Path(__file__).resolve().parent
ROOT = PORT.parents[1]
BUILD = ROOT / 'build'
SOURCES = BUILD / 'boards/sources'
# The source hash covers every translation unit, the headers and the upstream license.
# In particular, never archive BekenEmulator's firmwares or test inputs.
PINS = {
    'esp': ('openshwprojects/BekenEmulator', '29a723f002ef8646ab3a8916be56d1f2ee659fd9',
            '5bdb3d92595f217e1208f00b0a5ca81ad01c8ae8188460c65f2a138fd1b842b9'),
    'pico': ('danish9661/pico-emulator', 'b83786f856eafee9158300234145747169643dec',
             'ec00f94263f778bc2b4473ac8bcfb714893a8a5182c18440b9cc49e234d02c62'),
}
MODULES = {'esp': 'espboy', 'pico': 'thumby-color'}
COMMON = ROOT / 'app/src/main/assets/boards/common'
TIMEOUT_NOTICE = 'thumby-zero-timeout.txt'
SESSION = ROOT / 'engines/webgames/assets/webgames/session.js'
PAYLOADS = {
    'esp': 'db2b057f2c945073c932b586afa17931d1646cf5fa581095708731f2221f3e44',
    'pico': '26ac3b86385c0a150bd58eb855c3862965226d1b7950f1433382c978d3b99d3f',
}
REQUIRED = {'core.js', 'core.wasm', 'LICENSE.txt', 'emscripten.txt', 'NOTICE.txt'}


def digest(files):
    result = sha256()
    for name, data in sorted(files.items()):
        result.update(name.encode() + b'\0' + sha256(data).digest())
    return result.hexdigest()


def read_tree(path):
    return {p.relative_to(path).as_posix(): p.read_bytes() for p in path.rglob('*') if p.is_file()}


def write_files(tree, files):
    for name, data in files.items():
        dest = tree / name
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)


def validate_sources(board, files):
    if digest(files) != PINS[board][2]:
        raise ValueError(f'{board}: wrong source subset or revision, expected {PINS[board][1]}')


def native_esp(files):
    """Keep the native LX106 ROM loader. Drop the fallback tables and preassembled bridges."""
    def omit(data, start, end):
        first = data.index(start)
        return data[:first] + data[data.index(end, first):]

    del files['src/esp8266/esp8266_rom_phy.h']
    header = b'#include "esp8266/esp8266_rom_phy.h"'
    name = 'src/esp/esp_rom.cpp'
    files[name] = omit(files[name].replace(header, b''),
                       b'    /* No synthetic callback code', b'    for (size_t k = 0;')
    name = 'src/esp/esp_machine.cpp'
    body = files[name].replace(header, b'// AbyssME uses the installed ESP8266 ROM only.')
    body = omit(body, b'    if(chip_==esp::CHIP_ESP8266) {\n        esp8266_rom_phy::initialize',
                b'\n}\n\nEspMachine::Region *EspMachine::region')
    first = body.index(b'        Region *bridge=region(esp8266_rom_phy::BRIDGE_BASE')
    last = body.index(b'    case ROM_8266_I2C_READ:', first)
    body = body[:first] + b'        return false; // Run the caller-supplied ROM.\n    }\n' + body[last:]
    files[name] = body.replace(b'esp8266_rom_phy::POINTER', b'0x3fffc730u').replace(
        b'esp8266_rom_phy::PBUS_OFFSETS', b'0x3fffcce0u').replace(b'esp8266_rom_phy::DB_TABLE', b'0x3fffcbd0u')


def sources(board, tree):
    repo, revision, _ = PINS[board]
    tree.mkdir()
    git = ['git', '-C', tree, '-c', 'core.autocrlf=false']
    subprocess.run([*git, 'init', '-q'], check=True)
    units = (PORT / f'{board}.sources').read_text().splitlines()
    headers = 'src' if board == 'esp' else 'include'
    if 'ABYSSME_BOARD_SOURCES' in os.environ:
        local = Path(os.environ['ABYSSME_BOARD_SOURCES']) / board
        names = ['LICENSE', *units, *(p.relative_to(local).as_posix()
                                     for p in (local / headers).rglob('*.h'))]
        for name in names:
            (tree / name).parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(local / name, tree / name)
    else:
        url = f'https://github.com/{repo}.git'
        subprocess.run([*git, 'remote', 'add', 'origin', url], check=True)
        subprocess.run([*git, 'config', 'remote.origin.promisor', 'true'], check=True)
        subprocess.run([*git, 'fetch', '-q', '--filter=blob:none', '--depth=1', 'origin', revision],
                       check=True)
        subprocess.run([*git, 'checkout', '-q', revision, '--', 'LICENSE', *units, f'{headers}/*.h'],
                       check=True)
    files = {p.relative_to(tree).as_posix(): p.read_bytes() for p in tree.rglob('*')
             if p.is_file() and '.git' not in p.relative_to(tree).parts}
    if board == 'esp' and 'src/esp8266/esp8266_rom_phy.h' in files:
        native_esp(files)
        (tree / 'src/esp8266/esp8266_rom_phy.h').unlink()
        for name in ('src/esp/esp_rom.cpp', 'src/esp/esp_machine.cpp'):
            (tree / name).write_bytes(files[name])
    validate_sources(board, files)
    write_files(SOURCES / board, files)
    validate_sources(board, read_tree(SOURCES / board))


def assets_dir(board):
    return BUILD / MODULES[board] / 'assets/boards' / board


def emscripten_notices(version, cxx):
    toolchain = Path(shutil.which('emcc')).resolve().parent
    notices = ['LICENSE', 'system/lib/libc/musl/COPYRIGHT', 'system/lib/compiler-rt/LICENSE.TXT']
    if version == '4.0.21':
        notices.append('system/lib/llvm-libc/LICENSE.TXT')
    if cxx:
        notices += ['system/lib/libcxx/LICENSE.TXT', 'system/lib/libcxxabi/LICENSE.TXT']
    return b''.join(
        f'\nEmscripten {version} / {path}\n\n'.encode() + (toolchain / path).read_bytes()
        for path in notices)


def stage(board, out):
    repo, revision, _ = PINS[board]
    dest = assets_dir(board)
    files = {f'core.{ext}': (out / f'{board}.{ext}').read_bytes() for ext in ('js', 'wasm')}
    files['LICENSE.txt'] = (SOURCES / board / 'LICENSE').read_bytes()
    files['emscripten.txt'] = emscripten_notices('4.0.21', board == 'esp')
    files['NOTICE.txt'] = (
        f'https://github.com/{repo}/tree/{revision}\n'
        f'Modified for AbyssME in December 2026. See engines/boards/{board}.patch and build.sh.\n'
        'AbyssME board adapter under GPL-3.0-only. Built with Emscripten 4.0.21.\n'
    ).encode()
    validate_payload(board, files)
    write_files(dest, files)
    validate_payload(board, read_tree(dest))
    print(f'{board} staged at {dest}, payload SHA-256 {PAYLOADS[board]}')


def read_zip(path, prefix):
    files = {}
    with ZipFile(path) as archive:
        for info in archive.infolist():
            if info.is_dir() or not info.filename.startswith(prefix):
                continue
            key = info.filename[len(prefix):]
            if key in files:
                raise ValueError(f'{path}: duplicate {info.filename}')
            files[key] = archive.read(info)
    return files


def validate_payload(board, files):
    if files.keys() != REQUIRED:
        missing = ', '.join(sorted(REQUIRED - files.keys()))
        extra = ', '.join(sorted(files.keys() - REQUIRED))
        raise ValueError(f'{board}: missing [{missing}], unexpected [{extra}]. '
                         f'Run bash engines/boards/prepare.sh {board}')
    if digest(files) != PAYLOADS[board]:
        raise ValueError(f'{board}: unreviewed board code or notices ({digest(files)}). '
                         'Check the source and toolchain.')


def export(args):
    """Populate the two unpacked release roots from verified files only."""
    for board in MODULES:
        payload, sources = read_tree(assets_dir(board)), read_tree(SOURCES / board)
        validate_payload(board, payload)
        validate_sources(board, sources)
        inputs = args.inputs / assets_dir(board).relative_to(ROOT)
        code = args.sources / 'boards' / board
        write_files(inputs, payload)
        write_files(code, sources)
        validate_payload(board, read_tree(inputs))
        validate_sources(board, read_tree(code))
    print('Exported verified board inputs and sources')


def common_scripts():
    common = read_tree(COMMON)
    if (common.keys() != {'board.html', 'screen.js', 'worker.js', TIMEOUT_NOTICE} or not all(common.values())
            or not SESSION.is_file() or not SESSION.stat().st_size):
        raise ValueError('Missing or unexpected common board scripts or notices')
    return common


def verify(args):
    if args.board and (args.apk or args.inputs or args.sources):
        raise ValueError('Use --board for staging checks only')
    common = common_scripts()
    if args.apk:
        contents = read_zip(args.apk, 'assets/boards/')
        expected = {f'common/{name}': data for name, data in common.items()}
        for board in PINS:
            files = {k.split('/', 1)[1]: v for k, v in contents.items() if k.startswith(board + '/')}
            validate_payload(board, files)
            expected.update({f'{board}/{name}': data for name, data in files.items()})
        if contents != expected:
            raise ValueError('Unexpected or missing files in APK assets/boards, or stale common worker')
        if read_zip(args.apk, 'assets/webgames/session.js').get('') != SESSION.read_bytes():
            raise ValueError('Missing or stale webgames/session.js')
    if args.inputs or args.sources:
        if not (args.inputs and args.sources):
            raise ValueError('Pass both --inputs and --sources for the distribution check')
        sources = read_zip(args.sources, 'boards/')
        if any(not name.startswith(tuple(board + '/' for board in PINS)) for name in sources):
            raise ValueError('Unexpected files in boards/ in the source archive')
        for board, module in MODULES.items():
            prefix = f'build/{module}/assets/boards/'
            files = read_zip(args.inputs, prefix)
            if any(not name.startswith(board + '/') for name in files):
                raise ValueError(f'Unexpected files in {prefix}')
            validate_payload(board, {k.split('/', 1)[1]: v for k, v in files.items()})
            validate_sources(board, {k.split('/', 1)[1]: v for k, v in sources.items()
                                     if k.startswith(board + '/')})
    if not (args.apk or args.inputs):
        for board in args.board or PINS:
            root = assets_dir(board).parent
            files = read_tree(root)
            if any(not name.startswith(board + '/') for name in files):
                raise ValueError(f'Unexpected board in {root}')
            validate_payload(board, {k.split('/', 1)[1]: v for k, v in files.items()})
    print('Verified native board runtimes and notices')


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    actions = cli.add_subparsers(required=True)
    for name, fn in [('sources', sources), ('stage', stage)]:
        sub = actions.add_parser(name)
        sub.add_argument('board', choices=PINS)
        sub.add_argument('path', type=Path)
        sub.set_defaults(action=lambda args, fn=fn: fn(args.board, args.path))
    sub = actions.add_parser('export', help='Add the boards to unpacked distribution directories')
    sub.add_argument('--inputs', type=Path, required=True)
    sub.add_argument('--sources', type=Path, required=True)
    sub.set_defaults(action=export)
    sub = actions.add_parser('verify')
    sub.add_argument('--board', choices=PINS, action='append', help='Check a staged module')
    sub.add_argument('--apk', type=Path, help='Check a final ARM64 platform APK')
    sub.add_argument('--inputs', type=Path, help='Check the platform inputs ZIP')
    sub.add_argument('--sources', type=Path, help='Check the platform sources ZIP')
    sub.set_defaults(action=verify)
    args = cli.parse_args()
    try:
        args.action(args)
    except (ValueError, OSError, BadZipFile) as error:
        cli.error(str(error))


if __name__ == '__main__':
    main()
