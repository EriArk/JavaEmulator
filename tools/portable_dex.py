# SPDX-License-Identifier: GPL-3.0-only
"""Class inventory for unminified ARM64 debug APKs.

Read class_defs, not text references. Only standard little-endian DEX files
produced by the debug toolchain are accepted. This is not a bytecode verifier.
Reference: https://source.android.com/docs/core/runtime/dex-format
"""
from collections import Counter
import re
from struct import unpack_from

PREFIX = b'Lio/github/eriark/abyssme/'
REQUIRED = {
    'pmb887x': {'pmb887x/PhoneDisplay', 'pmb887x/PmbActivity', 'pmb887x/PmbSession',
                'pmb887x/PmbImages', 'pmb887x/PmbLibrary'},
    'nokiageos': {'nokiageos/GeosActivity', 'nokiageos/GeosSession', 'nokiageos/GeosLibrary',
                  'nokiageos/GeosDisk', 'nokiageos/GeosFat16', 'nokiageos/GeosPortable'},
    'nokia': {'gp2x/NokiaPlayer', 'gp2x/NokiaCore', 'gp2x/Gp2xPhones'},
    'moto': {'gp2x/MotoPortable', 'gp2x/MotoProgram', 'moto/MotoCore', 'gp2x/Gp2xPhones'},
    'wp7': {'wp7/EngineFactory', 'wp7/EngineLoader', 'wp7/Wp7Launch', 'wp7/Wp7Close', 'wp7/Wp7Controls',
            'wp7/Wp7Library', 'wp7/runtime/Player', 'wp7/runtime/PlayerSession',
            'wp7/runtime/Assembly', 'wp7/runtime/Bytes',
            'wp7/runtime/FinallyClause', 'wp7/runtime/Interpreter', 'wp7/runtime/LegacyRandom',
            'wp7/runtime/Screen', 'wp7/runtime/Settings', 'wp7/runtime/SpriteFont',
            'wp7/runtime/Touches', 'wp7/runtime/Xap', 'wp7/runtime/Xna'},
}
# The private loader defines this nested class. It never belongs to the Java player.
FORBIDDEN = {'wp7': {'wp7/EngineLoader$RuntimeApplication', 'wp7/runtime/Open'}}


def definitions(data):
    if (len(data) < 112 or data[:8] not in (b'dex\n035\0', b'dex\n037\0', b'dex\n038\0',
                                          b'dex\n039\0', b'dex\n040\0') or
            unpack_from('<III', data, 32) != (len(data), 112, 0x12345678)):
        raise ValueError('Unsupported DEX header in standalone APK')

    def table(offset, stride):
        count, start = unpack_from('<II', data, offset)
        if (count and start < 112) or start & 3 or start + count * stride > len(data):
            raise ValueError('Invalid DEX table in standalone APK')
        return count, start

    strings, s = table(56, 4)
    types, t = table(64, 4)
    classes, c = table(96, 32)
    if classes > types or types > 65535:
        raise ValueError('Invalid DEX class count in standalone APK')
    for pos in range(c, c + classes * 32, 32):
        cls, = unpack_from('<I', data, pos)
        if cls >= types:
            raise ValueError('Invalid DEX type index')
        idx, = unpack_from('<I', data, t + 4 * cls)
        if idx >= strings:
            raise ValueError('Invalid DEX descriptor index')
        offset, = unpack_from('<I', data, s + 4 * idx)
        # Descriptors are MUTF-8 strings prefixed with a ULEB128 UTF-16 length.
        for _ in range(5):
            if offset < 112 or offset >= len(data):
                raise ValueError('Invalid DEX descriptor offset')
            offset += 1
            if data[offset - 1] < 128:
                break
        else:
            raise ValueError('Invalid DEX string length')
        if data.startswith(PREFIX, offset):
            start = offset + len(PREFIX)
            end = data.find(b'\0', start, start + 65536)
            if end <= start or data[end-1] != ord(';'):
                raise ValueError('Invalid AbyssME DEX class descriptor')
            yield data[start:end-1].decode('ascii', errors='replace')


def verify(archive, selected, *, providers=()):
    """Check actual definitions, including multidex and optional handset players."""
    selected = set(selected)
    if not providers and not selected.intersection(REQUIRED):
        return
    found = Counter()
    names = set()
    for item in archive.infolist():
        name = item.filename
        if not re.fullmatch(r'classes(?:[2-9]|[1-9][0-9]+)?\.dex', name):
            continue
        if name in names:
            raise ValueError(f'Duplicate DEX file {name}')
        names.add(name)
        found.update(definitions(archive.read(item)))
    if 'classes.dex' not in names:
        raise ValueError('Missing primary DEX in standalone APK')
    required = set(providers).union(*(REQUIRED.get(module, ()) for module in selected))
    excluded = set().union(*(FORBIDDEN.get(module, ()) for module in selected))
    for module in REQUIRED.keys() - selected:
        excluded.update(REQUIRED[module] - required)
    missing = sorted(k for k in required if found[k] != 1)
    unexpected = sorted(excluded & found.keys())
    if missing or unexpected:
        raise ValueError(f'DEX class selection mismatch, missing or repeated {missing}, unexpected {unexpected}')
