# SPDX-License-Identifier: GPL-3.0-only
"""Read the shared handset ABI from a locally supplied Danger LINK 1.3 file."""
import re
import struct


def read_map(data):
    if data[:8] != b"LINK1.3\0":
        raise ValueError("Expected a Danger LINK 1.3 system map")
    def word(pos):
        return struct.unpack_from("<I", data, pos)[0]

    strings, pairs, text = {}, {}, {}
    pos = 104
    while pos + 18 <= len(data):
        serial, _, abi = struct.unpack_from("<III", data, pos)
        tag, index = serial >> 24, serial & 0xffffff
        if tag == 1:
            length = struct.unpack_from("<H", data, pos + 16)[0]
            value = data[pos + 18:pos + 18 + length].decode("utf-8", "replace")
            strings[index] = value
            if abi:
                text[abi & 65535] = value
            pos += 18 + length
        elif tag in (4, 8):
            if tag == 8 and abi:
                text[abi & 65535] = strings[word(pos + 12)]
            pos += 16
        elif tag in (5, 6, 12):
            if tag == 12:
                pairs[index] = struct.unpack_from("<II", data, pos + 12)
            pos += 20
        else:
            break

    classes, types, methods, statics, layouts = {}, {}, {}, {}, {}
    # Each class reference is followed by its definition and backlink.
    for match in re.finditer(b'\x07', data[pos:]):
        start = pos + match.start() - 3
        if start < pos or start + 42 > len(data) or data[start + 19] != 13:
            continue
        index = word(start) & 0xffffff
        if word(start + 20) == index and word(start + 12) in strings:
            name = strings[word(start + 12)]
            classes[index] = name, start
            if word(start + 8):
                types[word(start + 8) & 65535] = name
    for name, start in classes.values():
        parent = classes.get(word(start + 24))
        interface_count, method_count, field_count = struct.unpack_from("<3H", data, start + 30)
        virtual, fields = {}, {}
        cursor = start + 42 + 4 * interface_count
        for kind, count, size in ((14, method_count, 30), (15, field_count, 21)):
            for _ in range(count):
                if data[cursor + 3] != kind:
                    raise ValueError("Invalid member table for " + name)
                flags, slot, member, desc = struct.unpack_from("<HHII", data, cursor + 8)
                if not flags & 8 and slot != 65535:
                    table = virtual if kind == 14 else fields
                    table[slot] = [name, strings[member], strings[desc]]
                cursor += size
        layouts[name] = [parent[0] if parent else None, virtual, fields]
    for match in re.finditer(b'[\x09-\x0b]', data[pos:]):
        start = pos + match.start() - 3
        if start < pos or start + 24 > len(data):
            continue
        abi, owner, pair = struct.unpack_from("<III", data, start + 8)
        if owner not in classes or pair not in pairs or not abi:
            continue
        member, desc = pairs[pair]
        target = statics if data[start + 3] == 9 else methods
        target[abi & 65535] = [classes[owner][0], strings[member], strings[desc]]
    if types.get(1) != "java/lang/Object" or not methods:
        raise ValueError("Invalid LINK class or method table")
    return data[8:24].hex(), dict(types=types, text=text, methods=methods, statics=statics, layouts=layouts)
