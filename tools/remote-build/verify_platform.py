#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare a pinned platform-inputs ZIP with a public ARM64 APK, offline."""
import argparse
from collections import Counter
from pathlib import Path
from struct import Struct
import sys
from zipfile import BadZipFile, ZipFile

import restore_platform as platform
from restore_platform import kit

ELF = Struct('<16sHHIQQQI6H')
PROGRAM = Struct('<II6Q')
SDL2 = 'lib/arm64-v8a/libSDL2.so'


def load_image(data):
    """Return the loader-visible bytes and least PT_LOAD alignment."""
    if len(data) < ELF.size:
        raise ValueError('truncated ELF header')
    ident, kind, arch, version, _, ph, sh, _, size, stride, count, ss, sn, si = ELF.unpack_from(data)
    if (ident[:7] != b'\x7fELF\x02\x01\x01' or (kind, arch, version) != (3, 183, 1)
            or size != ELF.size):
        raise ValueError('expected little-endian ELF64 AArch64 ET_DYN')
    end = ph + count * stride
    if ph < size or ph % 8 or stride != PROGRAM.size or not 0 < count < 65535 or end > len(data):
        raise ValueError('invalid ELF program table')
    if ((sh and (sh < size or sh % 8 or ss != 64 or not sn or si >= sn or sh + ss * sn > len(data)))
            or (not sh and (ss not in (0, 64) or sn or si))):
        raise ValueError('invalid ELF section table')

    # Stripping may change e_shoff and e_shentsize/e_shnum/e_shstrndx.
    # Compare the rest of the header and all program headers even outside PT_LOAD.
    view = memoryview(data)
    image = [data[:40], data[48:58], view[ph:end]]
    alignments = []
    for kind, _, offset, address, _, length, memory, align in PROGRAM.iter_unpack(view[ph:end]):
        if offset + length > len(data):
            raise ValueError('truncated ELF segment')
        if kind != 1:  # PT_LOAD
            continue
        if (length > memory or address + memory > 1 << 64 or align < 4096
                or align & (align - 1) or (address - offset) % align):
            raise ValueError('invalid PT_LOAD size or alignment')
        image.append(view[max(size, offset):offset + length])
        alignments.append(align)
    if not any(image[3:]):
        raise ValueError('no file-backed PT_LOAD data')
    return image, min(alignments)


def compare_library(expected, actual):
    original, alignment = load_image(expected)
    if expected == actual:
        return 'exact', alignment
    if original != load_image(actual)[0]:
        raise ValueError('ELF header, program table or PT_LOAD bytes differ')
    return 'stripped', alignment


def apk_path(name):
    """Map a validated restore_platform input through the public bridge source sets."""
    _, module, root, path = name.split('/', 3)
    if root == 'sdl-java':
        return None  # Compiled into DEX.
    if root in ('assets', 'publicAssets'):
        # Thumby Sync omits the PicoSystem guest. WebOS excludes the desktop applet.
        if (module == 'rp2040-boot' and path == 'rp2040/guest.rom' or
                module == 'webos' and path.split('/')[-1] == 'webOSconnect_1_3.jar'):
            return None
        return 'assets/' + path
    if (root not in ('jni', 'jniLibs', 'epoc-jni') or not path.startswith('arm64-v8a/lib')
            or not path.endswith('.so') or path.count('/') != 1):
        raise ValueError(f'Unexpected native input {name}')
    return 'lib/' + path


def compare(inputs, apk, strict_16k=False):
    packaged = set(apk.namelist())
    if len(packaged) != len(apk.infolist()):
        raise ValueError('Duplicate APK path')
    seen = set()
    counts = Counter()
    errors = []
    for entry in inputs.infolist():
        if entry.is_dir():
            continue
        name = apk_path(entry.filename)
        if name is None:
            continue
        if name.casefold() in seen:
            raise ValueError(f'Duplicate staged destination {name}')
        seen.add(name.casefold())
        native = name.startswith('lib/')
        board = entry.filename.split('/')[1] in kit.COMPANIONS
        group = 'libraries' if native else ('board assets' if board else 'other assets')
        counts[group] += 1
        if name not in packaged:
            errors.append(f'Missing {name} (from {entry.filename})')
            continue
        if native:
            try:
                match, alignment = compare_library(inputs.read(entry), apk.read(name))
            except ValueError as exc:
                errors.append(f'{name} (from {entry.filename}): {exc}')
                continue
            counts[match] += 1
            if alignment >= 16384:
                counts['aligned'] += 1
            else:
                issue = f'{name}: PT_LOAD alignment {alignment} bytes, below 16 KiB'
                if strict_16k or name != SDL2 or alignment != 4096:
                    errors.append(issue)
                else:
                    print('Warning:', issue, file=sys.stderr)
        elif inputs.read(entry) != apk.read(name):
            errors.append(f'Different {name} (from {entry.filename})')
        else:
            counts[group + ' matched'] += 1
    print(f"{counts['libraries']} staged libraries, {counts['exact']} byte-exact, "
          f"{counts['stripped']} strip-equivalent, {counts['aligned']} aligned to 16 KiB")
    for group in ('board assets', 'other assets'):
        print(f"{counts[group + ' matched']}/{counts[group]} staged {group} matched")
    if errors:
        raise ValueError('\n'.join(errors))


def check_genres(package):
    genres = 'assets/archive/game-genre-taxonomy.json'
    source = platform.ROOT / 'design-concepts/game-genre-taxonomy.json'
    if genres not in package.namelist() or package.read(genres) != source.read_bytes():
        raise ValueError(f'Missing or changed {genres}')


def verify(inputs, inputs_sha256, apk, strict_16k=False):
    platform.check_pin(inputs, inputs_sha256)
    kit.check_paths(inputs, ('',))
    kit.check_paths(apk, ('assets/', 'lib/'))
    kit.check_inputs(inputs)
    with ZipFile(inputs) as stage, ZipFile(apk) as package:
        platform.check_inputs(stage)
        compare(stage, package, strict_16k)
        check_genres(package)
    # Check host scripts and board-specific invariants after reporting all staged differences.
    kit.check_apk(apk)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--inputs', type=Path, required=True)
    cli.add_argument('--inputs-sha256', required=True, help='Reviewed platform-inputs.zip SHA-256')
    cli.add_argument('--apk', type=Path, required=True)
    cli.add_argument('--strict-16k', action='store_true', help='Reject even the known SDL2 4 KiB alignment')
    args = cli.parse_args()
    try:
        verify(args.inputs, args.inputs_sha256, args.apk, args.strict_16k)
    except (OSError, BadZipFile, ValueError) as error:
        sys.exit(str(error))
