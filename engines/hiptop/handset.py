# SPDX-License-Identifier: GPL-3.0-only
"""Translate linked V1.d handset code for websim with the original SDK listing."""
import re
import struct
import zlib
from dataclasses import dataclass, field


def u2(n):
    return struct.pack(">H", n)


def u4(n):
    return struct.pack(">I", n)


def modified_utf8(text):
    units = struct.iter_unpack(">H", text.encode("utf-16-be", "surrogatepass"))
    out = bytearray()
    for (c,) in units:
        if 0 < c < 128:
            out.append(c)
        elif c < 2048:
            out.extend((192 | c >> 6, 128 | (c & 63)))
        else:
            out.extend((224 | c >> 12, 128 | ((c >> 6) & 63), 128 | (c & 63)))
    return bytes(out)


class Constants:
    def __init__(self):
        self.entries = {}

    def add(self, tag, data):
        record = bytes([tag]) + data
        return self.entries.setdefault(record, len(self.entries) + 1)

    def utf(self, text):
        raw = modified_utf8(text)
        return self.add(1, u2(len(raw)) + raw)

    def cls(self, name):
        return self.add(7, u2(self.utf(name)))

    def member(self, kind, owner, name, desc):
        pair = self.add(12, u2(self.utf(name)) + u2(self.utf(desc)))
        return self.add(kind, u2(self.cls(owner)) + u2(pair))


@dataclass
class GuestClass:
    name: str
    parent: str
    flags: int
    cp: Constants = field(default_factory=Constants)
    fields: dict = field(default_factory=dict)
    methods: list = field(default_factory=list)

    def encode(self):
        cp = self.cp
        body = u2(self.flags) + u2(cp.cls(self.name)) + u2(cp.cls(self.parent)) + u2(0)
        body += u2(len(self.fields))
        for (name, desc), flags in self.fields.items():
            body += u2(flags) + u2(cp.utf(name)) + u2(cp.utf(desc)) + u2(0)
        body += u2(len(self.methods))
        for name, desc, flags, stack, locals_count, code, handlers in self.methods:
            attr = u2(stack) + u2(locals_count) + u4(len(code)) + code
            attr += u2(len(handlers)) + b"".join(handlers) + u2(0)
            body += u2(flags) + u2(cp.utf(name)) + u2(cp.utf(desc)) + u2(1)
            body += u2(cp.utf("Code")) + u4(len(attr)) + attr
        return b"\xca\xfe\xba\xbe" + u2(0) + u2(49) + u2(len(cp.entries) + 1) + b"".join(cp.entries) + body + u2(0)


class Symbols:
    """SDK sidecar provides the names discarded during field and vtable linking."""
    def __init__(self, listing, header):
        sections = listing.split("[Constant Pool]", 1)
        if len(sections) != 2:
            raise ValueError("Expected an SDK mkbundle listing")
        code, table = sections
        for label, digest in (("MD5", header[16:32]), ("SYS", header[32:48])):
            row = re.search(rf"^{label}: ([a-fA-F0-9 ]+)$", table, re.M)
            if not row or bytes.fromhex(row[1]) != digest:
                raise ValueError("Listing belongs to a different handset package or SDK build")
        self.system = {}
        for i, kind, offset, name in re.findall(r"^[- ]*(\d+):SYS (\w+)\s+@([0-9a-fA-F]+):? '(.*?)'", table, re.M):
            self.system[int(i)] = (kind, int(offset, 16), name)
        self.sites = {}
        current = None
        for line in code.splitlines():
            if line.startswith("[ ") and line.endswith(" ]"):
                current = line[2:-2]
            elif current and " ; " in line:
                row = re.match(r"^[ *>]*(\d+) (\w+)\s+([@#])(\d+)(?: \((\d+)\))?\s+; (.+)", line)
                if row:
                    self.sites[current, int(row[1])] = (row[2], int(row[4]), row[6])

    def member(self, method, pc, opcode, operand):
        row = self.sites.get((method, pc))
        if not row or row[:2] != (opcode, operand):
            raise ValueError(f"Missing or mismatched {opcode} symbol at {method}+{pc}")
        return row[2]


class Handset:
    def __init__(self, raw, info, listing):
        if info["version"] != "V1.d":
            raise ValueError("Unsupported handset bundle version " + info["version"])
        main, rsrc = (info["sections"][key] for key in ("MAIN", "RSRC"))
        end = 256 + main["stored"]
        if (main["codec"] != "ZLIB" or rsrc["codec"] != "NONE" or
                end + rsrc["stored"] != len(raw) or rsrc["stored"] != rsrc["expanded"]):
            raise ValueError("Unexpected handset section layout")
        if zlib.adler32(memoryview(raw)[16:]) != struct.unpack_from("<I", raw, 12)[0]:
            raise ValueError("Damaged handset bundle (Adler-32 mismatch)")
        decoder = zlib.decompressobj()
        try:
            self.data = decoder.decompress(raw[256:end], main["expanded"] + 1)
        except zlib.error as err:
            raise ValueError("Invalid compressed handset code") from err
        if len(self.data) != main["expanded"] or not decoder.eof or decoder.unused_data:
            raise ValueError("Invalid compressed handset code")
        self.resources = raw[end:]
        count = struct.unpack_from("<H", raw, 252)[0]
        self.pool = list(struct.iter_unpack("<I", self.data[:4 * count]))
        if len(self.pool) != count:
            raise ValueError("Incomplete handset constant pool")
        self.symbols = Symbols(listing, raw)
        self.classes = {}
        for i in range(count):
            kind, off = self.entry(i)
            if kind == 1:
                name, parent, flags = struct.unpack_from("<HHH", self.data, off + 8)
                cls = GuestClass(self.text(name), self.class_name(parent), flags)
                if cls.name in self.classes or any(not part or re.search(r"[.;\[\\\x00]", part)
                                                    for part in cls.name.split("/")):
                    raise ValueError("Invalid or duplicate guest class name")
                self.classes[cls.name] = cls
        if not self.classes:
            raise ValueError("Handset bundle has no application classes")

    def entry(self, i):
        value = self.pool[i][0]
        return value >> 24, value & 0xffffff

    def system(self, i, kind):
        row = self.symbols.system.get(i)
        if not row or row[:2] != (kind, self.entry(i)[1]):
            raise ValueError(f"Missing system {kind} at pool index {i}")
        return row[2]

    def text(self, i, kind="UTF8"):
        tag, off = self.entry(i)
        if tag == 0x84:
            return self.system(i, kind)
        if tag != 4:
            raise ValueError(f"Invalid text reference {i}")
        end = self.data.index(0, off + 4)
        return self.data[off + 4:end].decode("utf-8")

    def class_name(self, i):
        tag, off = self.entry(i)
        if tag == 0x81:
            return self.system(i, "CLASS")
        if tag != 1:
            raise ValueError(f"Invalid class reference {i}")
        return self.text(struct.unpack_from("<H", self.data, off + 8)[0])

    def translate(self):
        for i in range(len(self.pool)):
            tag, off = self.entry(i)
            if tag != 2:
                continue
            owner, flags, name, desc, _, stack, nlocals, _, _, size, count = struct.unpack_from("<I10H", self.data, off)
            cls = self.classes[self.class_name(owner)]
            name, desc = self.text(name), self.text(desc)
            start = off + 24
            if start + size > len(self.data):
                raise ValueError("Truncated handset method")
            code, targets = self.compile_method(cls, name + desc, self.data[start:start + size])
            handlers = []
            table = (start + size + 1) & ~1
            for index in range(count):
                begin, end, catch, kind = struct.unpack_from("<4H", self.data, table + 8 * index)
                if begin not in targets or end not in targets or catch not in targets or not begin < end <= size or catch >= size:
                    raise ValueError("Invalid handset exception table")
                type_index = cls.cp.cls(self.class_name(kind)) if kind else 0
                handlers.append(struct.pack(">4H", targets[begin], targets[end], targets[catch], type_index))
            cls.methods.append((name, desc, flags, stack + 1, nlocals, code, handlers))
        return {cls.name + ".class": cls.encode() for cls in self.classes.values()}

    def compile_method(self, cls, signature, code):
        method = cls.name + "." + signature
        cp = cls.cp
        result = bytearray()
        targets = {}
        patches = []

        def branch(width, target):
            patches.append((len(result), width, targets[pc], target))
            result.extend(bytes(width))

        def indexed(op, index):
            result.append(op)
            result.extend(u2(index))

        pos = 0
        while pos < len(code):
            pc = pos
            targets[pc] = len(result)
            op = code[pos]
            pos += 1
            if op in MEMBER_OPS:
                mnemonic, basic, width = MEMBER_OPS[op]
                slot = int.from_bytes(code[pos:pos + width], "big")
                pos += width
                if op in (0xcb, 0xe1):
                    slot -= 12  # mkbundle lists virtual slots relative to a 12-word prefix.
                    pos += 1   # Argument word count is implicit in a JVM descriptor.
                symbol = self.symbols.member(method, pc, mnemonic, slot)
                if basic in (0xb2, 0xb3, 0xb4, 0xb5):
                    desc, member = symbol.split(" ", 1)
                    tag = 9
                else:
                    member, suffix = symbol.split("(", 1)
                    desc = "(" + suffix
                    tag = 10
                owner, name = cls.name, member
                if "." in name:
                    owner, name = name.rsplit(".", 1)
                if tag == 9 and owner in self.classes:
                    self.classes[owner].fields[name, desc] = 9 if basic in (0xb2, 0xb3) else 1
                if op == 0xe8:
                    result.append(0x2a)
                indexed(basic, cp.member(tag, owner, name, desc))
            elif op in (0xbb, 0xbd, 0xc0, 0xc1, 0xe6):
                i = struct.unpack_from(">H", code, pos)[0]
                pos += 2
                if op == 0xe6:
                    indexed(0x13, cp.add(8, u2(cp.utf(self.text(i, "STRING")))))
                else:
                    indexed(op, cp.cls(self.class_name(i)))
            elif op == 0xe5:
                indexed(0x13, cp.add(3, code[pos:pos + 4]))
                pos += 4
            elif 0xd0 <= op <= 0xdf:
                # websim stores both single-word JVM references and ints in JS locals.
                result.extend((0x15 if op < 0xd8 else 0x36, 4 + (op & 7)))
            elif 0x99 <= op <= 0xa7 or op in (0xc6, 0xc7):
                result.append(op)
                branch(2, pc + struct.unpack_from(">h", code, pos)[0])
                pos += 2
            elif op in (0xaa, 0xab):
                pos = (pos + 3) & ~3
                result.append(op)
                result.extend(bytes(-len(result) % 4))
                default, first = struct.unpack_from("<ii", code, pos)
                pos += 8
                branch(4, pc + default)
                result.extend(struct.pack(">i", first))
                if op == 0xaa:
                    last = struct.unpack_from("<i", code, pos)[0]
                    pos += 4
                    result.extend(struct.pack(">i", last))
                    count = last - first + 1
                else:
                    count = first
                if not 0 <= count <= (len(code) - pos) // (4 if op == 0xaa else 8):
                    raise ValueError("Invalid switch table in " + method)
                for _ in range(count):
                    if op == 0xab:
                        result.extend(code[pos:pos + 4][::-1])
                        pos += 4
                    branch(4, pc + struct.unpack_from("<i", code, pos)[0])
                    pos += 4
            elif op in (0x10, 0xbc, 0x11, 0x84) or 0x15 <= op <= 0x19 or 0x36 <= op <= 0x3a:
                width = 2 if op in (0x11, 0x84) else 1
                result.extend(code[pc:pos + width])
                pos += width
            elif (op <= 0x0f or 0x1a <= op <= 0x35 or 0x3b <= op <= 0x83 or
                  0x85 <= op <= 0x98 or 0xac <= op <= 0xb1 or op in (0xbe, 0xbf, 0xc2, 0xc3)):
                result.append(op)
            else:
                raise ValueError(f"Unsupported handset opcode 0x{op:02x} in {method}+{pc}")
        if pos != len(code):
            raise ValueError("Truncated instruction in " + method)
        for where, width, origin, target in patches:
            if target not in targets:
                raise ValueError("Branch outside instruction boundaries in " + method)
            result[where:where + width] = (targets[target] - origin).to_bytes(width, "big", signed=True)
        targets[len(code)] = len(result)
        return bytes(result), targets


MEMBER_OPS = {
    0xcb: ("xvirtual", 0xb6, 1), 0xe1: ("xvirtual16", 0xb6, 2),
    0xb7: ("invokespecial", 0xb7, 2), 0xb8: ("invokestatic", 0xb8, 2),
    0xcc: ("xgetfield", 0xb4, 1), 0xcd: ("xputfield", 0xb5, 1),
    0xe8: ("xthisgetfield", 0xb4, 1), 0xb2: ("getstatic", 0xb2, 2),
    0xb3: ("putstatic", 0xb3, 2),
}
