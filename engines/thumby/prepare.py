#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build the 2 MiB original Thumby from pinned TypeScript and guest libraries."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import BadZipFile, ZipFile

HERE = Path(__file__).resolve().parent
HOST = HERE / 'bridge/src/main/assets'
DEPENDENCIES = ('thumby/firmware/micropython.uf2', 'thumby/littlefs.js', 'thumby/littlefs.wasm',
                'licenses/thumby-firmware.txt', 'licenses/thumby-littlefs.txt', 'licenses/thumby-wasm.txt',
                'licenses/thumby-mbedtls-apache.txt',
                'rp2040/guest-source.zip', 'rp2040/thumby.rom')
EDITOR = '5b3710cc100a5e9aefeb627bb5b4e166abebc879'
TSC = '2f65d8ccc209308d4c5f797ff221cd983b03d3c844a5a9ea80e32055ae82a480'
SOURCE_HASH = '5fe32862eae9bba914eef010ed0a321d956f334a9d2aea043336c0c4016ec35f'
RUNTIME_HASH = 'a500c4272c08a0b66abdd842bdb3118463e69aa6646ff0393ec8ba641c7bc215'
RE15_NOTICE = 'licenses/thumby-re15.txt'
RE15_HASH = '9026d3fc2016c4c3b65d9084c163f2ed33c6a7249d0aeb971237260f97f213b0'
UNITS = (HERE / 'rp2040.sources').read_text().splitlines()
LIB = ('font3x5.bin font5x7.bin font8x8.bin ssd1306.py thumby.py thumbyAudio.py '
       'thumbyButton.py thumbyGraphics.py thumbyHardware.py thumbyLink.py '
       'thumbySaves.py thumbySprite.py').split()
LICENSES = {'LICENSE': 'licenses/thumby-editor.txt',
            'rp2040js/LICENSE': 'licenses/thumby-rp2040js.txt'}
FILES = [*LICENSES, *('rp2040js/src/' + name for name in UNITS),
         *('CoreThumbyFiles/lib/' + name for name in LIB),
         *('CoreThumbyFiles/assets/' + name.replace('.bin', '.png') for name in LIB if name.endswith('.bin'))]


def digest(files):
    result = sha256()
    for name, data in sorted(files.items()):
        result.update(name.encode() + b'\0' + sha256(data).digest())
    return result.hexdigest()


def selected(name):
    return name.startswith(('thumby/rp2040/', 'thumby/lib/')) or name in (
        *LICENSES.values(), 'thumby/lib.json', 'thumby/bootrom.bin', 'thumby/emulator-firmware.uf2')


def read(path, prefix='', include=lambda name: True):
    files = {}
    if path.is_dir():
        folder = path / prefix
        for item in folder.rglob('*'):
            name = item.relative_to(folder).as_posix()
            if item.is_file() and include(name):
                files[name] = item.read_bytes()
    else:
        with ZipFile(path) as archive:
            for info in archive.infolist():
                if info.is_dir() or not info.filename.startswith(prefix):
                    continue
                name = info.filename[len(prefix):]
                if include(name):
                    if name in files:
                        raise ValueError(f'Duplicate {name}')
                    files[name] = archive.read(info)
    return files


def verify_runtime(files):
    if digest(files) != RUNTIME_HASH:
        raise ValueError('Unexpected or missing original Thumby assets. Run engines/thumby/prepare.py.')
    # Both MicroPython ports use this host notice. The generated assets omit it,
    # and comparing the APK with the checkout alone accepts matching edits.
    notice = HOST / RE15_NOTICE
    if notice.is_symlink() or not notice.is_file() or sha256(notice.read_bytes()).hexdigest() != RE15_HASH:
        raise ValueError(f'Missing or changed shared MicroPython notice {RE15_NOTICE}')


def verify_sources(path):
    if digest(read(path, '' if path.is_dir() else 'thumby-editor/')) != SOURCE_HASH:
        raise ValueError('Unexpected or missing files in the original Thumby editor source subset')


def verify(path, inputs=None, sources=None):
    if path.is_dir():
        verify_runtime(read(path, include=selected))
    else:
        host = read(HOST)
        files = read(path, 'assets/', lambda name: name.startswith('thumby/') or name in host
                     or name in DEPENDENCIES or selected(name))
        for name, data in host.items():
            if files.pop(name, None) != data:
                raise ValueError(f'Missing or stale Thumby host asset {name}')
        if len(files.get('rp2040/thumby.rom', b'')) != 16384:
            raise ValueError('Expected the 16 KiB original Thumby guest ROM')
        for name in DEPENDENCIES:
            if not files.pop(name, None):
                raise ValueError(f'Missing Thumby runtime dependency {name}')
        verify_runtime(files)
    if inputs:
        verify_runtime(read(inputs, 'build/thumby/assets/', selected))
    if sources:
        verify_sources(sources)
    print('Verified original Thumby scripts, libraries and editor notices')


def write(tree, files):
    for name, data in files.items():
        path = tree / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)


def prepare(editor, output, tsc, sources, inputs=None):
    files = {name: (editor / name).read_bytes() for name in FILES}
    if digest(files) != SOURCE_HASH:
        raise ValueError(f'Use the TinyCircuits editor at {EDITOR} with LF checkouts')
    if sha256(tsc.read_bytes()).hexdigest() != TSC:
        raise ValueError('Use the TypeScript 4.1.3 lib/tsc.js from the RP2040js lockfile')
    assets = {name: files[path] for path, name in LICENSES.items()}
    assets.update({'thumby/lib/' + name: files['CoreThumbyFiles/lib/' + name] for name in LIB})
    assets['thumby/lib.json'] = json.dumps(LIB).encode()
    output.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=output.parent) as temp:
        work = Path(temp)
        src = work / 'src'
        write(src, {name: files['rp2040js/src/' + name] for name in UNITS})
        # The editor TS snapshot uses 16 MiB. RC11 and the physical original
        # Thumby use 2 MiB, including a 1408 KiB LittleFS partition.
        cpu = src / 'rp2040.ts'
        cpu.write_bytes(cpu.read_bytes().replace(b'readonly flash = new Uint8Array(16 * MB);',
                                                 b'readonly flash = new Uint8Array(2 * MB);'))
        (src / 'web.d.ts').write_text('declare namespace NodeJS { type Timeout = number; }\n')
        subprocess.run(['node', tsc.resolve(), '--module', 'esnext', '--target', 'es2015',
                        '--strict', '--esModuleInterop', '--skipLibCheck', '--noEmitOnError',
                        '--newLine', 'lf', '--outDir', 'esm', 'src/web.d.ts', 'src/rp2040.ts',
                        'src/usb/cdc.ts', 'src/utils/logging.ts', 'src/clock/mock-clock.ts'],
                       check=True, cwd=work)
        for unit in UNITS:
            if unit in ('clock/clock.ts', 'clock/mock-clock.ts'):
                continue
            name = unit[:-3] + '.js'
            assets['thumby/rp2040/' + name] = (work / 'esm' / name).read_bytes()
        if digest(assets) != RUNTIME_HASH:
            raise ValueError(f'Unexpected TypeScript output or library changes ({digest(assets)})')
        write(output.parent / 'test', {'mock-clock.mjs': (work / 'esm/clock/mock-clock.js').read_bytes()})

    # Retire only files copied by previous versions of this script.
    for name in ('bootrom.bin', 'emulator-firmware.uf2', 'lib/TClogo.bin', 'lib/thumbyLogo.bin',
                 'rp2040/index.js', 'rp2040/gdb/gdb-server.js', 'rp2040/gdb/gdb-connection.js',
                 'rp2040/gdb/gdb-utils.js', 'rp2040/gdb/gdb-tcp-server.js', 'rp2040/utils/assembler.js',
                 'rp2040/utils/pio-assembler.js', 'rp2040/utils/bit.js', 'rp2040/clock/clock.js',
                 'rp2040/clock/mock-clock.js'):
        (output / 'thumby' / name).unlink(missing_ok=True)
    old_debug = output / 'thumby/rp2040/gdb'
    if old_debug.is_dir() and not any(old_debug.iterdir()):
        old_debug.rmdir()
    write(output, assets)
    if sources:
        write(sources, files)
    if inputs:
        write(inputs / 'build/thumby/assets', assets)
    verify(output, inputs, sources)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('path', type=Path, help='TinyCircuits editor checkout, or staged assets / APK with --verify')
    cli.add_argument('output', type=Path, nargs='?', help='build/thumby/assets')
    cli.add_argument('--tsc', type=Path, help='Path to typescript/lib/tsc.js (version 4.1.3)')
    cli.add_argument('--sources', type=Path, help='Export to a thumby-editor directory, or verify it or the sources ZIP')
    cli.add_argument('--inputs', type=Path, help='Export to an unpacked inputs root, or verify the root or inputs ZIP')
    cli.add_argument('--verify', action='store_true')
    args = cli.parse_args()
    try:
        if args.verify:
            verify(args.path, args.inputs, args.sources)
        elif args.output:
            prepare(args.path, args.output,
                    args.tsc or args.path / 'rp2040js/node_modules/typescript/lib/tsc.js', args.sources,
                    args.inputs)
        else:
            cli.error('Provide the staging destination or use --verify')
    except (ValueError, OSError, BadZipFile) as exc:
        cli.error(str(exc))


if __name__ == '__main__':
    main()
