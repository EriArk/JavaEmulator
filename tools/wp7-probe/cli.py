# SPDX-License-Identifier: GPL-3.0-only
"""Small ECMA-335 PE32/CLI emitter for original, SDK-free test games."""

from collections import defaultdict
from struct import pack, pack_into


def u16(*values):
    return pack('<' + 'H' * len(values), *values)


def u32(*values):
    return pack('<' + 'I' * len(values), *values)


def align(data, multiple=4):
    return data + bytes(-len(data) % multiple)


def compressed(value):
    if value < 128:
        return bytes([value])
    if value < 16384:
        return pack('>H', 0x8000 | value)
    raise ValueError('Large CLI heap item')


class Code:
    """Method IL with relative branch labels."""

    def __init__(self):
        self.data = bytearray()
        self.labels = {}
        self.fixups = []

    def emit(self, *parts):
        for part in parts:
            if isinstance(part, int):
                self.data.append(part)
            else:
                self.data.extend(part)
        return self

    def number(self, value):
        if -1 <= value <= 8:
            return self.emit(0x16 + value)
        if -128 <= value <= 127:
            return self.emit(0x1f, value & 255)
        return self.emit(0x20, pack('<i', value))

    def label(self, name):
        assert name not in self.labels
        self.labels[name] = len(self.data)
        return self

    def branch(self, op, name):
        self.emit(op)
        self.fixups.append((len(self.data), name))
        return self.emit(u32(0))

    def finish(self):
        for offset, name in self.fixups:
            pack_into('<i', self.data, offset, self.labels[name] - offset - 4)
        return bytes(self.data)


class Assembly:
    def __init__(self, name, namespace, entry):
        self.name = name
        self.namespace = namespace
        self.entry = entry
        self.strings = bytearray(1)
        self.blobs = bytearray(1)
        self.users = bytearray(1)
        self.tables = defaultdict(list)
        self.types = {}
        self.methods = []
        self.references = {}
        self.row(0, u16(0, self.string(name + '.dll'), 1, 0, 0))
        self.row(32, u32(0) + u16(1, 0, 0, 0) + u32(0) + u16(0, self.string(name), 0))

    def row(self, table, data):
        self.tables[table].append(data)
        return len(self.tables[table])

    def string(self, text):
        if not text:
            return 0
        pos = len(self.strings)
        self.strings.extend(text.encode('utf-8') + b'\0')
        return pos

    def blob(self, data):
        pos = len(self.blobs)
        self.blobs.extend(compressed(len(data)) + data)
        return pos

    def literal(self, text):
        pos = len(self.users)
        data = text.encode('utf-16-le') + b'\0'
        self.users.extend(compressed(len(data)) + data)
        return b'\x72' + u32(0x70000000 | pos)

    def reference(self, library, name, value=False):
        if library not in self.references:
            major = 2 if library == 'mscorlib' else 4
            self.references[library] = self.row(35, u16(major, 0, 0, 0) + u32(0) +
                                                 u16(0, self.string(library), 0, 0))
        namespace, _, simple = name.rpartition('.')
        token = self.row(1, u16(self.references[library] * 4 + 2, self.string(simple), self.string(namespace)))
        result = bytes([0x11 if value else 0x12]) + compressed(token * 4 + 1)
        self.types[result] = token
        return result

    def field(self, name, kind):
        index = self.row(4, u16(1, self.string(name), self.blob(b'\x06' + kind)))
        return u32(0x04000000 | index)

    def member(self, owner, name, signature):
        rid = self.row(10, u16(self.types[owner] * 8 + 1, self.string(name), self.blob(signature)))
        return u32(0x0a000000 | rid)

    def call(self, owner, name, result, *args, static=False, virtual=False, new=False):
        signature = bytes([0 if static else 0x20, len(args)]) + result + b''.join(args)
        code = 0x73 if new else 0x6f if virtual else 0x28
        return bytes([code]) + self.member(owner, name, signature)

    def load(self, content, kind):
        # instance !!0 Load<T>(string) instantiated with a single class argument.
        method = self.member(content, 'Load', b'\x30\x01\x01\x1e\x00\x0e')
        index = int.from_bytes(method, 'little') & 0xffffff
        spec = self.row(43, u16(index * 2 + 1, self.blob(b'\x0a\x01' + kind)))
        return b'\x6f' + u32(0x2b000000 | spec)

    def method(self, name, result, args=(), locals_=(), flags=0xc4):
        signature = bytes([0x20, len(args)]) + result + b''.join(args)
        local = 0
        if locals_:
            data = b'\x07' + compressed(len(locals_)) + b''.join(locals_)
            local = 0x11000000 | self.row(17, u16(self.blob(data)))
        header = u16(0, flags, self.string(name), self.blob(signature), 1)
        body = Code()
        self.methods.append((body, header, local))
        return body

    def build(self, base):
        # A DLL with no native entry point or imports. Its game is selected by the XAP manifest.
        self.row(2, u32(0) + u16(self.string('<Module>'), 0, 0, 1, 1))
        self.row(2, u32(0x100101) + u16(self.string(self.entry), self.string(self.namespace),
                                      self.types[base] * 4 + 1, 1, 1))
        section = bytearray(72)
        for body, header, local in self.methods:
            self.row(6, u32(0x2000 + len(section)) + header)
            data = body.finish()
            if not local and len(data) < 64:
                section.extend(align(bytes([len(data) * 4 + 2]) + data))
            else:
                section.extend(u16(0x3013, 16) + u32(len(data), local) + align(data))
        keys = sorted(self.tables)
        tables = pack('<IBBBBQQ', 0, 2, 0, 0, 1, sum(1 << k for k in keys), 0)
        tables += u32(*(len(self.tables[k]) for k in keys))
        tables += b''.join(b''.join(self.tables[k]) for k in keys)
        heaps = [(b'#~', tables), (b'#Strings', self.strings), (b'#US', self.users),
                 (b'#GUID', bytes.fromhex('14bf825a28614976a587fa2409f56cb3')), (b'#Blob', self.blobs)]
        version = align(b'v2.0.50727\0')
        metadata = b'BSJB' + u16(1, 1) + u32(0, len(version)) + version + u16(0, len(heaps))
        start = len(metadata) + sum(8 + len(align(name + b'\0')) for name, _ in heaps)
        streams = b''
        for name, data in heaps:
            metadata += u32(start + len(streams), len(data)) + align(name + b'\0')
            streams += align(data)
        metadata += streams
        section[:24] = u32(72) + u16(2, 5) + u32(0x2000 + len(section), len(metadata), 1, 0)
        section += metadata
        raw = align(section, 512)
        header = bytearray(512)
        header[:2] = b'MZ'
        header[60:64] = u32(128)
        header[128:152] = b'PE\0\0' + u16(0x14c, 1) + u32(0, 0, 0) + u16(224, 0x2102)
        opt = 152
        pack_into('<HBBIIIIII', header, opt, 0x10b, 8, 0, len(raw), 0, 0, 0, 0x2000, 0)
        pack_into('<IIIHHHHHH', header, opt + 28, 0x400000, 8192, 512, 4, 0, 0, 0, 4, 0)
        pack_into('<IIIHH', header, opt + 56, 0x2000 + len(align(raw, 8192)), 512, 0, 3, 0)
        pack_into('<IIIIII', header, opt + 72, 0x100000, 4096, 0x100000, 4096, 0, 16)
        pack_into('<II', header, opt + 96 + 14 * 8, 0x2000, 72)
        pack_into('<8sIIIIIIHHI', header, opt + 224, b'.text', len(section), 0x2000, len(raw),
                  len(header), 0, 0, 0, 0, 0x60000020)
        return bytes(header + raw)
