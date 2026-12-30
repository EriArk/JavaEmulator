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
    'bada': {'bada/BadaLibrary', 'bada/BadaActivity', 'bada/OspArchive',
             'bada/OspActivity', 'bada/OspCore', 'bada/OspPlayer'},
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


# An obsolete OspCore can load a current library and still fail on first touch.
# Short JNI export names do not encode the Java argument or result types.
OSP_BRIDGE = {
    b'inspect': b'(Ljava/lang/String;)Z',
    b'start': b'(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Z',
    b'frame': b'([I)Z', b'finger': b'(IIII)V', b'key': b'(IZ)V', b'stop': b'()V',
}


def _uleb(data, at):
    result = 0
    for shift in range(0, 35, 7):
        if at < 112 or at >= len(data) or (shift == 28 and data[at] > 15):
            raise ValueError('Invalid DEX encoded integer')
        byte = data[at]
        at += 1
        result |= (byte & 127) << shift
        if byte < 128:
            return result, at
    raise ValueError('Invalid DEX encoded integer')


def _check_osp(data, table, owner, pos):
    """Check the declared static natives, ignoring method references from other code."""
    strings, s = table(56, 4)
    types, t = table(64, 4)
    prototypes, p = table(72, 12)
    fields, _ = table(80, 8)
    methods, m = table(88, 8)

    def string(idx):
        if idx >= strings:
            raise ValueError('Invalid DEX native string index')
        size, start = _uleb(data, unpack_from('<I', data, s + 4 * idx)[0])
        # Only short ASCII identifiers and type descriptors occur in this bridge.
        if size > 128 or start + size >= len(data) or data[start + size] != 0:
            raise ValueError('Invalid DEX native string')
        return data[start:start + size]

    def descriptor(idx):
        if idx >= types:
            raise ValueError('Invalid DEX native type')
        return string(unpack_from('<I', data, t + 4 * idx)[0])

    def signature(proto):
        if proto >= prototypes:
            raise ValueError('Invalid DEX native prototype')
        result, params = unpack_from('<II', data, p + 12 * proto + 4)
        args = []
        if params:
            if params < 112 or params & 3 or params + 4 > len(data):
                raise ValueError('Invalid DEX native parameters')
            count, = unpack_from('<I', data, params)
            if count > 4 or params + 4 + 2 * count > len(data):
                raise ValueError('Invalid DEX OSP argument list')
            args = [descriptor(idx) for idx in unpack_from(f'<{count}H', data, params + 4)]
        return b'(' + b''.join(args) + b')' + descriptor(result)

    cursor, = unpack_from('<I', data, pos + 24)

    def read():
        nonlocal cursor
        value, cursor = _uleb(data, cursor)
        return value

    static, instance, direct, virtual = read(), read(), read(), read()
    if static + instance > min(fields, 65536) or direct + virtual > min(methods, 65536):
        raise ValueError('Invalid DEX class data counts')
    for _ in range(static + instance):
        read()  # field_idx_diff
        read()  # access_flags
    actual = {}
    for is_direct, count in ((True, direct), (False, virtual)):
        index = 0
        for number in range(count):
            delta, flags, code = read(), read(), read()
            index += delta
            if index >= methods or (number and not delta):
                raise ValueError('Invalid DEX encoded method index')
            if not flags & 0x100:  # ACC_NATIVE
                continue
            cls, proto, name = unpack_from('<HHI', data, m + 8 * index)
            if cls != owner or code or not is_direct or not flags & 0x8:  # ACC_STATIC
                raise ValueError('Invalid DEX OSP native declaration')
            key = string(name)
            if key in actual:
                raise ValueError('Overloaded DEX OSP native method')
            actual[key] = signature(proto)
    if actual != OSP_BRIDGE:
        raise ValueError('DEX OspCore native signature mismatch. Rebuild Java and the OSP library together.')


def _class_records(data):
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
        _, offset = _uleb(data, offset)
        yield table, cls, pos, offset


def definitions(data, *, osp=False):
    for table, cls, pos, offset in _class_records(data):
        if data.startswith(PREFIX, offset):
            start = offset + len(PREFIX)
            end = data.find(b'\0', start, start + 65536)
            if end <= start or data[end-1] != ord(';'):
                raise ValueError('Invalid AbyssME DEX class descriptor')
            name = data[start:end-1].decode('ascii', errors='replace')
            if osp and name == 'bada/OspCore':
                _check_osp(data, table, cls, pos)
            yield name


def launcher_flags(data):
    """Read declared boolean constants in an unminified app BuildConfig."""
    for table, owner, pos, offset in _class_records(data):
        if not data.startswith(b'Lru/playsoftware/j2meloader/BuildConfig;\0', offset):
            continue
        fields, base = table(80, 8)
        strings, names = table(56, 4)
        types, descriptors = table(64, 4)

        def string(index):
            if index >= strings:
                raise ValueError('Invalid BuildConfig string')
            pointer, = unpack_from('<I', data, names + 4 * index)
            size, start = _uleb(data, pointer)
            if data[start + size:start + size + 1] != b'\0':
                raise ValueError('Expected ASCII BuildConfig field')
            return data[start:start + size].decode('ascii')

        cursor, values = unpack_from('<II', data, pos + 24)
        count, cursor = _uleb(data, cursor)
        for _ in range(3):
            _, cursor = _uleb(data, cursor)
        stored, values = _uleb(data, values)
        if stored > count or count > fields:
            raise ValueError('Invalid BuildConfig field count')
        flags = {}
        index = 0
        for i in range(count):
            delta, cursor = _uleb(data, cursor)
            access, cursor = _uleb(data, cursor)
            index += delta
            if index >= fields or (i and not delta):
                raise ValueError('Invalid BuildConfig field order')
            cls, typ, name = unpack_from('<HHI', data, base + 8 * index)
            if cls != owner or typ >= types or not access & 8:
                raise ValueError('Unexpected BuildConfig field')
            value = None  # DEX omits trailing default values.
            if i < stored:
                if values >= len(data):
                    raise ValueError('Truncated BuildConfig value')
                tag = data[values]
                values += 1
                if tag in (0x1f, 0x3f):
                    value = tag == 0x3f
                elif (tag & 31) in (0x04, 0x17) and tag >> 5 <= 3:  # int or String
                    values += 1 + (tag >> 5)
                else:
                    raise ValueError('Unsupported BuildConfig value')
            descriptor, = unpack_from('<I', data, descriptors + 4 * typ)
            if string(descriptor) == 'Z' and access & 0x10:
                key = string(name)
                if key in flags or (value is None and i < stored):
                    raise ValueError('Invalid BuildConfig boolean')
                flags[key] = bool(value)
        yield flags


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
        found.update(definitions(archive.read(item), osp='bada' in selected))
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
