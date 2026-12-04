# SPDX-License-Identifier: GPL-3.0-only
"""Classic BlackBerry bytecode module linking for the desktop execution probe."""

import struct
from dataclasses import dataclass

from inspect_cod import identifier, inspect


def word(data, offset):
    return struct.unpack_from("<H", data, offset)[0]


def read_delta(data, cursor, end):
    value = 0
    for shift in (0, 7, 14):
        if cursor >= end:
            break
        byte = data[cursor]
        cursor += 1
        value |= (byte & 127) << shift
        if byte < 128:
            return value, cursor
    raise ValueError("Invalid COD relocation delta")


@dataclass(frozen=True)
class Method:
    owner: str
    name: str
    entry: int
    end: int
    parameters: int
    prototype: int
    result: int


class Module:
    def __init__(self, blob):
        info = inspect(blob)
        self.name = info["name"]
        self.entries = info["entries"]
        self.touch_screen = any("net.rim.device.api.ui.TouchEvent" in names
                                for names in info["class_imports"].values())
        self.imports = [self.name, *info["imports"]]
        size, data_size = struct.unpack_from("<2H", blob, 38)
        self.code = blob[44 : 44 + size]
        data = self.data = blob[44 + size : 44 + size + data_size]
        self.classes = []
        self.parents = {}
        self.static_fields = {}
        self.type_descriptors = {}
        self.siblings = {}
        self.virtuals = {}
        self.methods = {}
        self.clinit = {}
        self.relocations = {}
        self.prototypes = {}
        for index in range(data[5]):
            pos = word(data, 52 + 2 * index)
            owner = self.qualified_name(pos)
            self.classes.append(owner)
            static_start, static_end = struct.unpack_from("<2H", data, pos + 32)
            self.static_fields[owner] = {
                identifier(data, word(data, off)): word(data, off + 4)
                for off in range(pos + static_start, pos + static_end, 6)
            }
            self.parents[owner] = tuple(data[pos + 4 : pos + 6])
            first_virtual, first_nonvirtual = word(data, pos + 24), word(data, pos + 26)
            self.virtuals[owner] = [
                word(data, off)
                for off in range(pos + first_virtual, pos + first_nonvirtual, 2)
            ]
            self.clinit[owner] = word(data, pos + 8)
            first, last = word(data, pos + 24), word(data, pos + 30)
            for offset in range(pos + first, pos + last, 2):
                entry = word(data, offset)
                compact = self.code[entry - 5] > 1
                name_offset = word(self.code, entry - (3 if compact else 14))
                name = identifier(data, name_offset)
                size = (
                    self.code[entry - 5] - 2 if compact else word(self.code, entry - 8)
                )
                params = (
                    (self.code[entry - 1] >> 2) & 3 if compact else self.code[entry - 2]
                )
                if entry + size > len(self.code):
                    raise ValueError(f"Invalid routine extent in {owner}")
                self.methods[entry] = Method(
                    owner,
                    name,
                    entry,
                    entry + size,
                    params,
                    word(self.code, entry - (7 if compact else 12)),
                    word(self.code, entry - (9 if compact else 10)),
                )
        for start, end, kind in (
            (20, 22, "routine"),
            (22, 24, "routine"),
            (24, 26, "routine"),
            (30, 32, "field"),
            (32, 34, "local_field"),
            (34, 36, "field"),
        ):
            self.read_relocations(
                word(data, start), word(data, end), kind, info["format"]
            )
        if data[1] == 5:
            offset, end = word(data, 26), word(data, 30)
            if offset < end:
                count = word(data, offset)
                self.class_fixups = struct.unpack_from(f"<{count}H", data, offset + 2)
        elif info["format"] >= 76:
            self.read_relocations(
                word(data, 26), word(data, 30), "class", info["format"]
            )

    def handlers(self, method, pc):
        entry = method.entry
        attributes = (
            self.code[entry - 4]
            if self.code[entry - 5] > 1
            else word(self.code, entry - 6)
        )
        if attributes & 0x40:
            offset = method.end
            while word(self.code, offset) != 0xFFFF:
                start, end, handler, module, cls = struct.unpack_from(
                    "<3H2B", self.code, offset
                )
                if start <= pc < end:
                    caught = self.relocations.get(offset + 6)
                    if caught is None and (module, cls) != (255, 255):
                        caught = (
                            self.classes[cls]
                            if module == 0
                            else self.qualified_name(word(self.data, 18) + cls * 8 + 2)
                        )
                    yield caught, handler
                offset += 8

    def types(self, offset):
        if offset in self.type_descriptors:
            return self.type_descriptors[offset]
        data = self.data
        first = data[offset]
        size = first >> 4
        cursor = offset + 1
        if first & 0x80:
            size = first & 0x7F
            first = data[cursor]
            cursor += 1
            if size & 0x40:
                size = ((size & 0x3F) << 4) | (first >> 4)
            size -= 1
        end = cursor + size - 1
        result = []
        copies = 1
        while size > 0:
            kind = first & 15
            rank = 0
            if kind == 8:
                rank, kind = data[cursor : cursor + 2]
                cursor += 2
            if kind in (7, 9):
                module, index = data[cursor : cursor + 2]
                cursor += 2
                if module == 0:
                    kind = self.classes[index]
                else:
                    start, stop = struct.unpack_from("<2H", data, 18)
                    candidates = range(start + index * 8, stop, 256 * 8)
                    kind = next(
                        (
                            self.qualified_name(pos + 2)
                            for pos in candidates
                            if word(data, pos) == module
                        ),
                        (self.imports[module], index),
                    )
                    if isinstance(kind, tuple) and kind[0] in self.siblings:
                        kind = self.siblings[kind[0]].classes[index]
            result.extend([(rank, kind)] * copies)
            if cursor >= end:
                break
            first = data[cursor]
            cursor += 1
            copies = 1 + (first >> 4)
        self.type_descriptors[offset] = tuple(result)
        return self.type_descriptors[offset]

    def qualified_name(self, offset):
        package, name = struct.unpack_from("<2H", self.data, offset)
        return ".".join(
            filter(None, (identifier(self.data, package), identifier(self.data, name)))
        )

    def read_relocations(self, start, end, kind, version):
        if start == end:
            return
        data = self.data
        if not start < end <= len(data):
            raise ValueError("Invalid relocation table")
        count = abs(struct.unpack_from("<h", data, start)[0])
        cursor = start + 2
        for _ in range(count):
            if kind != "local_field":
                cursor += cursor % 2
            signature = None
            if kind == "local_field":
                owner, slot = data[cursor : cursor + 2]
                symbol = (self.classes[owner], slot)
                cursor += 2
            else:
                owner = self.qualified_name(word(data, cursor) + 2)
                symbol = (
                    owner
                    if kind == "class"
                    else (owner, identifier(data, word(data, cursor + 2)))
                )
                if kind == "routine":
                    signature = (
                        word(data, cursor + 4),
                        word(data, cursor + 6) if data[1] >= 6 else None,
                    )
                cursor += {"routine": 8 if data[1] >= 6 else 6, "class": 2, "field": 6}[
                    kind
                ]
            if version >= 76:
                length, cursor = read_delta(data, cursor, end)
                limit = cursor + length
                if limit > end:
                    raise ValueError("Invalid COD use-site list")
                site = 0
                while cursor < limit:
                    delta, cursor = read_delta(data, cursor, limit)
                    site += delta
                    self.relocations[site] = symbol
                    if signature is not None:
                        self.prototypes[site] = signature
            else:
                length = word(data, cursor)
                cursor += 2
                for site in struct.unpack_from(f"<{length}H", data, cursor):
                    self.relocations[site] = symbol
                    if signature is not None:
                        self.prototypes[site] = signature
                cursor += 2 * length
