# SPDX-License-Identifier: GPL-3.0-only
"""Execute RIM MIDlet startup bytecode on the development host."""

from argparse import ArgumentParser
from email import message_from_bytes
from pathlib import Path
import struct
import math
import operator
import re

from cod_runtime import Module, word
from cod_matrix import matrix_methods, multiply
from inspect_cod import identifier, modules_in
from rms import RecordStores
from rim_ui import RimUi
from midp_host import FrameReady, GuestException, Instance, Long, MidpHost, SessionEnded, VOID


def real_value(bits, double):
    size = 8 if double else 4
    raw = (bits & ((1 << (size * 8)) - 1)).to_bytes(size, "big")
    return struct.unpack(">d" if double else ">f", raw)[0]


def real_bits(value, double):
    try:
        raw = struct.pack(">d" if double else ">f", value)
    except OverflowError:
        raw = struct.pack(">f", math.copysign(math.inf, value))
    bits = int.from_bytes(raw, "big", signed=True)
    return Long(bits) if double else bits


def real_instruction(op, stack):
    # COD shares local and field storage between integer and IEEE bit patterns.
    if op < 12:
        double = bool(op & 1)
        b = real_value(stack.pop(), double)
        if op >= 10:
            result = -b
        else:
            a = real_value(stack.pop(), double)
            if op < 2:
                result = a + b
            elif op < 4:
                result = a - b
            elif op < 6:
                result = a * b
            elif op < 8:
                if b == 0.0:
                    result = math.nan if a == 0.0 or math.isnan(a) else math.copysign(math.inf, a * math.copysign(1.0, b))
                else:
                    result = a / b
            else:
                result = math.nan if b == 0.0 or math.isinf(a) else math.fmod(a, b)
        stack.append(real_bits(result, double))
    elif op < 16:
        stack.append(real_bits(stack.pop(), bool(op & 1)))
    elif op < 22:
        value = real_value(stack.pop(), op >= 19)
        if op in (18, 21):
            stack.append(real_bits(value, op == 18))
        else:
            wide = op in (17, 20)
            limit = 1 << (63 if wide else 31)
            result = 0 if math.isnan(value) else int(max(-limit, min(limit - 1, value)))
            stack.append(Long(result) if wide else result)
    else:
        b = real_value(stack.pop(), op >= 24)
        a = real_value(stack.pop(), op >= 24)
        if math.isnan(a) or math.isnan(b):
            stack.append(1 if op & 1 else -1)
        else:
            stack.append((a > b) - (a < b))


# rapc's byte-copy loop: row[i] = source[base + i]. The generic interpreter
# remains responsible for aliased arrays, invalid bounds and exceptional exits.
BYTE_COPY = re.compile(rb"([\x37-\x3e])([\x37-\x3e])\x99\x11\x67(.)"
                       rb"([\x37-\x3e])\xb0\1([\x3f-\x46])\1([\x37-\x3e])"
                       rb"\x7a\xac\xb2\x78(.)\x01\xa1\xed", re.DOTALL)


def byte_copy_loops(module):
    loops = {}
    for match in BYTE_COPY.finditer(module.code):
        index, limit, field, row, src, base, increment = (part[0] for part in match.groups())
        if increment == index - 0x37:
            loops[match.start()+2] = (module.relocations.get(match.start()+5, field),
                                      row-0x37, src-0x3f, base-0x37, increment)
    return loops


# rapc loops which widen signed bytes into shorts and copy shorts into an
# integer vertex buffer. Recognize the back edge, induction variable and all
# operand slots so the same code works for unrelated applications.
WIDEN_BYTES = re.compile(rb"([\x37-\x3e])([\x3f-\x46])\xa7\x99\x0d"
                         rb"\2\1([\x3f-\x46])\1\xac\x72\xb4\x78(.)\x01\xa1\xf0", re.DOTALL)
COPY_SHORTS = re.compile(rb"([\x37-\x3e])([\x37-\x3e])\x99\x0f\x67(.)"
                         rb"\1([\x3f-\x46])\1([\x37-\x3e])\x7c\xad\xb5\x78(.)\x01\xa1\xef", re.DOTALL)


def vertex_copy_loops(module):
    loops = {}
    for match in WIDEN_BYTES.finditer(module.code):
        idx, dst, src, step = (part[0] for part in match.groups())
        if step == idx - 0x37 and len({step, dst - 0x3f, src - 0x3f}) == 3:
            loops[match.start() + 3] = (step, src - 0x3f, dst - 0x3f, None, None)
    for match in COPY_SHORTS.finditer(module.code):
        idx, limit, field, src, start, step = (part[0] for part in match.groups())
        if step == idx - 0x37 and step not in (0, src - 0x3f, start - 0x37, limit - 0x37):
            slot = module.relocations.get(match.start() + 5, field)
            loops[match.start() + 2] = (step, src - 0x3f, slot, start - 0x37, limit - 0x37)
    return loops


def copy_vertex_range(loop, locals_, left, right):
    index, src, dst, start, limit = loop
    if locals_[index] != left or left < 0:
        return 0
    source = locals_[src]
    if not isinstance(source, (list, bytes, bytearray)):
        return 0
    if start is None:
        target = locals_[dst]
        if type(target) is not list or right != len(target) or right > len(source) or source is target:
            return 0
        target[left:right] = [((v + 128) & 255) - 128 for v in source[left:right]]
        advance = 14
    else:
        if not isinstance(locals_[0], Instance) or locals_[limit] != right:
            return 0
        target = locals_[0].fields.get(dst)
        first = left - locals_[start]
        last = right - locals_[start]
        if (type(target) is not list or source is target or right > len(target)
                or not 0 <= first < last <= len(source)):
            return 0
        target[left:right] = source[first:last]
        advance = 16
    locals_[index] = right
    return advance


class Runtime(MidpHost):
    def __init__(self, modules, width, height, presentation=1):
        self.modules = {m.name: m for m in modules}
        modules = self.modules.values()
        for module in modules:
            module.siblings = self.modules
            module.type_descriptors.clear()
        self.owners = {name: m for m in modules for name in m.classes}
        self.static = {}
        self.initialized = set()
        self.call_sites = {}
        self.slot_tables = {}
        self.callback_cache = {}
        self.matrices = {(m, entry): slots for m in modules for entry, slots in matrix_methods(m).items()}
        self.vertex_loops = {m: vertex_copy_loops(m) for m in modules}
        self.copy_loops = {m: byte_copy_loops(m) for m in modules}
        self.rim = None
        self.instructions = 0
        self.last_frame_instruction = 0
        self.frame_deadline = 5_000_000
        self.interface_calls = {}
        super().__init__(width, height, presentation)

    def ancestors(self, owner):
        visited = set()
        while owner in self.owners and owner not in visited:
            visited.add(owner)
            yield owner
            mod = self.owners[owner]
            parent_module, index = mod.parents[owner]
            if (
                parent_module >= len(mod.imports)
                or mod.imports[parent_module] not in self.modules
            ):
                break
            owner = self.modules[mod.imports[parent_module]].classes[index]

    def guest_slot(self, owner, slot):
        if owner not in self.slot_tables:
            table = [None, None, None]
            signatures = {("hashCode", (), ((0, 5),)): 0,
                          ("equals", ((0, "java.lang.Object"),), ((0, 1),)): 1,
                          ("toString", (), ((0, "java.lang.String"),)): 2}
            chain = list(self.ancestors(owner))
            root = self.owners[chain[-1]]
            module, idx = root.parents[chain[-1]]
            start, end = struct.unpack_from("<2H", root.data, 18)
            if not any(word(root.data, off) == module and root.qualified_name(off + 2) == "java.lang.Object"
                       for off in range(start + idx * 8, end, 256 * 8)):
                raise NotImplementedError(f"Unknown system vtable for {chain[-1]}")
            for cls in reversed(chain):
                mod = self.owners[cls]
                for entry in mod.virtuals[cls]:
                    method = mod.methods[entry]
                    signature = (method.name, mod.types(method.prototype)[1:], mod.types(method.result))
                    index = signatures.get(signature)
                    if index is None:
                        if method.name:
                            signatures[signature] = len(table)
                        table.append((mod, method))
                    else:
                        table[index] = (mod, method)
            self.slot_tables[owner] = table
        table = self.slot_tables[owner]
        if slot >= len(table):
            raise NotImplementedError(f"Unknown virtual slot {slot} in {owner}")
        return table[slot]

    def callback_method(self, receiver, name, parameters=None):
        key = (receiver.name, name, parameters)
        if key in self.callback_cache:
            return self.callback_cache[key]
        for owner in self.ancestors(receiver.name):
            mod = self.owners[owner]
            for entry in mod.virtuals[owner]:
                method = mod.methods[entry]
                if method.name == name and (parameters is None or mod.types(method.prototype)[1:] == parameters):
                    self.callback_cache[key] = mod, method
                    return mod, method
        self.callback_cache[key] = None
        return None

    def has_callback(self, receiver, name):
        return self.callback_method(receiver, name) is not None

    def callback(self, receiver, name, *args):
        match = self.callback_method(receiver, name)
        if match is None:
            raise NotImplementedError(f"Missing guest callback {receiver.name}.{name}")
        module, method = match
        return self.execute(module, method.entry, [receiver, *args])

    def initialize(self, name):
        if name in self.initialized:
            return
        self.initialized.add(name)
        module = self.owners.get(name)
        if module and module.clinit[name]:
            self.execute(module, module.clinit[name], [])

    def find(self, owner, name, signature=None):
        module = self.owners[owner]
        matches = [
            m for m in module.methods.values() if m.owner == owner and m.name == name
        ]
        if signature is not None:
            matches = [
                m
                for m in matches
                if m.prototype == signature[0] and signature[1] in (None, m.result)
            ]
        if len(matches) != 1:
            raise ValueError(f"Cannot resolve {owner}.{name} {signature}")
        return matches[0]

    def external_class(self, mod, operand):
        if operand in mod.relocations:
            return mod.relocations[operand]
        module, index = mod.code[operand : operand + 2]
        if mod.imports[module] in self.modules:
            return self.modules[mod.imports[module]].classes[index]
        start, end = struct.unpack_from("<2H", mod.data, 18)
        for offset in range(start + index * 8, end, 256 * 8):
            if word(mod.data, offset) == module:
                return mod.qualified_name(offset + 2)
        raise NotImplementedError(f"Unresolved class {mod.imports[module]}[{index}]")

    def invoke(self, mod, pc, op, stack, locals_):
        code = mod.code
        symbol = mod.relocations.get(pc + 1)
        target = None
        tail = op in (12, 13)
        site = (mod, pc)
        if site in self.call_sites:
            owner, name, target, count = self.call_sites[site]
        else:
            if symbol:
                owner, name = symbol
                if owner in self.owners:
                    signature = mod.prototypes.get(pc + 1)
                    params = mod.types(signature[0])
                    result_type = mod.types(signature[1]) if signature[1] is not None else None
                    for cls in self.ancestors(owner):
                        other = self.owners[cls]
                        matches = [m for m in other.methods.values()
                                   if m.owner == cls and m.name == name
                                   and (other.types(m.prototype) == params or
                                        (cls != owner and other.types(m.prototype) == ((0, cls),) + params[1:]))
                                   and (result_type is None or other.types(m.result) == result_type)]
                        if len(matches) == 1:
                            owner, target = cls, matches[0]
                            break
                    else:
                        module, index = other.parents[cls]
                        start, end = struct.unpack_from("<2H", other.data, 18)
                        offset = start + index * 8
                        if offset >= end or word(other.data, offset) != module:
                            raise ValueError(f"Cannot resolve inherited call {owner}.{name}")
                        owner = other.qualified_name(offset + 2)
                if target:
                    count = len(self.owners[owner].types(target.prototype))
                else:
                    count = len(mod.types(mod.prototypes[pc + 1][0]))
            else:
                cross = op in (4, 6, 8, 13)
                other = self.modules[mod.imports[code[pc + 1]]] if cross else mod
                address_at = pc + 1 + int(cross or op == 7) + int(op == 8)
                target = other.methods[word(code, address_at)]
                owner, name = target.owner, target.name
                count = len(other.types(target.prototype))
            self.call_sites[site] = owner, name, target, count
        if tail:
            args = []
            slot = 0
            for _ in range(count):
                value = locals_[slot]
                args.append(value)
                slot += 2 if isinstance(value, Long) else 1
        else:
            if count > len(stack):
                raise ValueError("Operand stack underflow on invoke")
            args = stack[-count:] if count else []
            if count:
                del stack[-count:]
        if target:
            if op in (7, 8):
                self.initialize(owner)
            if (
                op == 1
                and args
                and isinstance(args[0], Instance)
                and args[0].name != owner
            ):
                params = self.owners[owner].types(target.prototype)[1:]
                for cls in self.ancestors(args[0].name):
                    if cls == owner:
                        break
                    candidate = self.owners[cls]
                    override = next(
                        (
                            candidate.methods[e]
                            for e in candidate.virtuals[cls]
                            if candidate.methods[e].name == name
                            and candidate.types(candidate.methods[e].prototype)[1:]
                            == params
                        ),
                        None,
                    )
                    if override:
                        owner, target = cls, override
                        break
            result = self.execute(self.owners[owner], target.entry, args)
        else:
            result = self.system_call(
                owner, name, args, mod.types(mod.prototypes[pc + 1][0])
            )
        if result is not VOID and not tail:
            stack.append(result)
        return result

    def present_frame(self):
        super().present_frame()
        self.last_frame_instruction = self.instructions
        self.frame_deadline = self.instructions + self.frame_budget()

    def frame_budget(self):
        return 50_000_000 if hasattr(self, "gles") else 5_000_000

    def execute(self, mod, entry, args):
        code = mod.code
        method = mod.methods[entry]
        if self.matrices and (slots := self.matrices.get((mod, entry))) is not None:
            if len(args) == 3 and all(isinstance(arg, Instance) for arg in args):
                arrays = [obj.fields.get(slot) for obj, slot in zip((args[1], args[2], args[0]), slots)]
                if multiply(arrays):
                    return VOID
        locals_ = []
        for value in args:
            locals_.append(value)
            if isinstance(value, Long):
                locals_.append(None)
        if len(locals_) != method.parameters:
            raise ValueError(f"Incorrect argument count for {method}")
        # Local variables are initialised by bytecode before being read.
        stack = []
        pc = entry
        while pc < method.end:
            self.instructions += 1
            if self.instructions > self.frame_deadline:
                budget = self.frame_budget()
                self.frame_deadline = self.last_frame_instruction + budget
                if self.instructions > self.frame_deadline:
                    raise RuntimeError(f"Game executed {budget:,} instructions without presenting a frame")
            op = code[pc]
            try:
                if 0x37 <= op <= 0x46:
                    stack.append(locals_[(op - 0x37) % 8])
                    pc += 1
                elif 0x4D <= op <= 0x5C:
                    slot = (op - 0x4D) % 8
                    if slot >= len(locals_):
                        locals_.extend([None] * (slot + 1 - len(locals_)))
                    locals_[slot] = stack.pop()
                    pc += 1
                elif op in (14, 15, 16, 0xDD, 0x12, 0x14, 0xD7):
                    pc += 1
                elif op == 0x13:
                    pc += 2
                elif op in (0x1F, 0x20, 0x21):
                    return VOID
                elif op in (0x18, 0x1B, 0x1E):
                    return stack.pop()
                elif op in (0x22, 0x23, 0x2C):
                    stack.append(None if op == 0x22 else int(op == 0x2C))
                    pc += 1
                elif op in (0x24, 0x25, 0x26, 0x27):
                    fmt = {0x24: "b", 0x25: "h", 0x26: "i", 0x27: "q"}[op]
                    value = struct.unpack_from("<" + fmt, code, pc + 1)[0]
                    stack.append(Long(value) if op == 0x27 else value)
                    pc += 1 + struct.calcsize(fmt)
                elif op == 0x78:
                    slot = code[pc + 1]
                    delta = struct.unpack_from("b", code, pc + 2)[0]
                    locals_[slot] = (
                        locals_[slot] + delta + 0x80000000
                    ) % 0x100000000 - 0x80000000
                    pc += 3
                elif op == 0xA7:
                    array = stack.pop()
                    if array is None or array == 0:
                        raise GuestException("java.lang.NullPointerException")
                    stack.append(len(array))
                    pc += 1
                elif op in (0x71, 0x72, 0x73):
                    value = stack.pop()
                    bits = 8 if op == 0x71 else 16
                    sign = 0 if op == 0x73 else 1 << (bits - 1)
                    stack.append(((value + sign) % (1 << bits)) - sign)
                    pc += 1
                elif op in (0x75, 0x76, 0x77):
                    value = stack.pop()
                    width = 64 if op == 0x77 else 32
                    if op != 0x75:
                        value = -value
                    signed = (value + (1 << (width - 1))) % (1 << width) - (
                        1 << (width - 1)
                    )
                    stack.append(Long(signed) if width == 64 else signed)
                    pc += 1
                elif op == 0x74:
                    stack.append(Long(stack.pop()))
                    pc += 1
                elif op in (0x7B, 0x7D, 0x7F, 0x89, 0x85, 0x87, 0x8B, 0x8D, 0x8F):
                    right, left = stack.pop(), stack.pop()
                    if op in (0x8B, 0x8D, 0x8F):
                        right &= 63
                    if op == 0x8F:
                        left &= (1 << 64) - 1
                    calc = {
                        0x7B: operator.add,
                        0x7D: operator.sub,
                        0x7F: operator.mul,
                        0x89: operator.xor,
                        0x85: operator.and_,
                        0x87: operator.or_,
                        0x8B: operator.lshift,
                        0x8D: operator.rshift,
                        0x8F: operator.rshift,
                    }[op]
                    stack.append(
                        Long((calc(left, right) + (1 << 63)) % (1 << 64) - (1 << 63))
                    )
                    pc += 1
                elif op == 0x90:
                    right, left = stack.pop(), stack.pop()
                    stack.append((left > right) - (left < right))
                    pc += 1
                elif op in (0x8A, 0x8C, 0x8E):
                    count, value = stack.pop() & 31, stack.pop()
                    if op == 0x8A:
                        value = ((value << count) + (1 << 31)) % (1 << 32) - (1 << 31)
                    else:
                        value = ((value & 0xFFFFFFFF) if op == 0x8E else value) >> count
                    stack.append(value)
                    pc += 1
                elif op in (0x80, 0x81, 0x82, 0x83):
                    right, left = stack.pop(), stack.pop()
                    if not right:
                        raise GuestException(
                            "java.lang.ArithmeticException", "Division by zero"
                        )
                    quotient = abs(left) // abs(right)
                    if (left < 0) != (right < 0):
                        quotient = -quotient
                    value = quotient if op in (0x80, 0x81) else left - quotient * right
                    bits = 64 if op & 1 else 32
                    sign = 1 << (bits - 1)
                    value = (value + sign) % (sign << 1) - sign
                    stack.append(Long(value) if op & 1 else value)
                    pc += 1
                elif op in (0xD9, 0xDA):
                    index = stack.pop() if op == 0xDA else None
                    text = stack.pop()
                    units = (
                        text.fields["text"] if isinstance(text, Instance) else text
                    ).encode("utf-16le", "surrogatepass")
                    if index is not None and not 0 <= index < len(units) // 2:
                        raise GuestException("java.lang.IndexOutOfBoundsException")
                    stack.append(
                        len(units) // 2 if index is None else word(units, 2 * index)
                    )
                    pc += 1
                elif op == 0xDF:
                    stack.append("")
                    pc += 1
                elif op == 0x2A:
                    offset = word(code, pc + 3)
                    end = offset
                    while word(mod.data, end):
                        end += 2
                    stack.append(
                        mod.data[offset:end].decode("utf-16le", "surrogatepass")
                    )
                    pc += 5
                elif op == 0x28:
                    offset = word(code, pc + 1)
                    end = mod.data.index(0, offset)
                    stack.append(mod.data[offset:end].decode("latin1"))
                    pc += 3
                elif op in (0x31, 0x33, 0x35):
                    stack.append(locals_[code[pc + 1]])
                    pc += 2
                elif op in (0x47, 0x49, 0x4B):
                    slot = code[pc + 1]
                    if slot >= len(locals_):
                        locals_.extend([None] * (slot + 1 - len(locals_)))
                    locals_[slot] = stack.pop()
                    pc += 2
                elif 0xD0 <= op <= 0xD4:
                    top_words, below_words = ((2, 0), (1, 1), (1, 2), (2, 1), (2, 2))[
                        op - 0xD0
                    ]
                    boundary = len(stack)
                    for words in (top_words, below_words):
                        while words > 0:
                            boundary -= 1
                            if boundary < 0:
                                raise ValueError("Stack underflow in dup")
                            words -= 2 if isinstance(stack[boundary], Long) else 1
                        if words < 0:
                            raise ValueError("Invalid wide operand in dup")
                    # The copied values remain at the top after insertion.
                    top_count = (
                        1 if top_words == 1 or isinstance(stack[-1], Long) else 2
                    )
                    stack[boundary:boundary] = stack[-top_count:]
                    pc += 1
                elif op == 0xD5:
                    stack[-1], stack[-2] = stack[-2], stack[-1]
                    pc += 1
                elif op == 0xCF:
                    stack.append(stack[-1])
                    pc += 1
                elif op == 0xCE:
                    if not isinstance(stack.pop(), Long):
                        stack.pop()
                    pc += 1
                elif op in (0x15, 0x16, 0x17):
                    return struct.unpack_from(
                        {0x15: "b", 0x16: "<h", 0x17: "<i"}[op], code, pc + 1
                    )[0]
                elif op in (0x19, 0x1A, 0x1C, 0x1D):
                    return locals_[0].fields.get(
                        mod.relocations.get(pc + 1, code[pc + 1] + (256 if op in (0x1A, 0x1D) else 0)), 0
                    )
                elif op in (0x5D, 0x5E):
                    if pc == entry and method.end == entry + 2:
                        target, value = locals_[:2]
                    else:
                        value, target = stack.pop(), stack.pop()
                    target.fields[mod.relocations.get(pc + 1, code[pc + 1] + (256 if op == 0x5E else 0))] = value
                    return VOID
                elif op == 0xBC:
                    value = stack.pop()
                    if isinstance(value, Instance):
                        raise GuestException(value)
                    raise GuestException("java.lang.NullPointerException")
                elif op in (0xCA, 0xCB):
                    # Guest calls execute serially on this VM.
                    if stack.pop() is None:
                        raise GuestException("java.lang.NullPointerException")
                    pc += 1
                elif op == 0xCD:
                    stack.pop()
                    pc += 1
                elif 0x69 <= op <= 0x70:
                    cross = op in (0x6A, 0x6C, 0x6E, 0x70)
                    symbol = mod.relocations.get(pc + 1)
                    if symbol:
                        declared, field = symbol
                        if declared == "javax.microedition.khronos.egl.EGL10" and field in ("EGL_DEFAULT_DISPLAY", "EGL_NO_CONTEXT") and op in (0x6D, 0x6E):
                            stack.append(None)
                            pc += 4 + cross
                            continue
                        if declared == "java.lang.System" and field in ("out", "err") and op in (0x6D, 0x6E):
                            stack.append(self.static.setdefault((declared, field), Instance("java.io.PrintStream")))
                            pc += 4 + cross
                            continue
                        for owner in self.ancestors(declared):
                            other = self.owners[owner]
                            if field in other.static_fields[owner]:
                                key = (other.name, other.static_fields[owner][field])
                                break
                        else:
                            raise NotImplementedError(f"Static field {declared}.{field}")
                    else:
                        other = self.modules[mod.imports[code[pc + 1]]] if cross else mod
                        owner = other.classes[code[pc + 1 + cross]]
                        key = (other.name, word(code, pc + 2 + cross))
                    self.initialize(owner)
                    if op <= 0x6C:
                        self.static[key] = stack.pop()
                    else:
                        value = self.static.get(key, 0)
                        stack.append(Long(value) if op in (0x6F, 0x70) else value)
                    pc += 4 + cross
                elif 0x5F <= op <= 0x68:
                    wide = not op & 1
                    slot = mod.relocations.get(pc + 1, code[pc + 1] + (256 if wide else 0))
                    op -= int(wide)
                    if op in (0x67, 0x63, 0x65):
                        target = locals_[0] if op == 0x67 else stack.pop()
                        value = target.fields.get(slot, 0)
                        stack.append(Long(value) if op == 0x65 else value)
                    else:
                        value = stack.pop()
                        stack.pop().fields[slot] = value
                    pc += 2
                elif op in (0xBD, 0xBE, 0xC6, 0xC7, 0xC8, 0xC9):
                    value = stack[-1]
                    # The probe represents primitive and reference arrays as Python sequences.
                    is_array = isinstance(value, (list, bytes, bytearray))
                    if op in (0xBD, 0xC6, 0xC7):
                        stack[-1] = int(is_array)
                    elif value not in (0, None) and not is_array:
                        raise GuestException("java.lang.ClassCastException")
                    pc += 4 if op in (0xC7, 0xC9) else 3
                elif op in (0xBF, 0xC0, 0xC1, 0xC2, 0xC3, 0xC4):
                    expected = (
                        mod.classes[code[pc + 1]]
                        if op in (0xBF, 0xC1, 0xC3)
                        else self.external_class(mod, pc + 1)
                    )
                    value = stack[-1]
                    actual = (
                        "java.lang.String"
                        if isinstance(value, str)
                        else value.name
                        if isinstance(value, Instance)
                        else None
                    )
                    display_control = actual == "javax.microedition.lcdui.Display" and expected == "net.rim.device.api.lcdui.control.DirectionControl"
                    matches = (actual == expected or expected == "java.lang.Object"
                               or display_control or expected in self.ancestors(actual))
                    if op in (0xBF, 0xC0):
                        stack[-1] = int(value not in (None, 0) and matches)
                    elif op in (0xC3, 0xC4):
                        operand = pc + (2 if op == 0xC3 else 3)
                        if value not in (None, 0) and matches:
                            pc = operand + 2
                        else:
                            stack.pop()
                            pc = operand + struct.unpack_from("<h", code, operand)[0]
                        continue
                    elif value not in (None, 0) and not matches:
                        raise GuestException("java.lang.ClassCastException", f"{actual} to {expected}")
                    pc += 2 if op in (0xBF, 0xC1) else 3
                elif op in (0xB8, 0xB9, 0xBA, 0xBB):
                    external = op in (0xB9, 0xBB)
                    owner = (
                        self.external_class(mod, pc + 1)
                        if external
                        else mod.classes[code[pc + 1]]
                    )
                    self.initialize(owner)
                    if op in (0xB8, 0xB9):
                        stack.append(Instance(owner))
                    pc += 2 + external
                elif op == 0xD8 and code[pc + 1] < 0x1A:
                    real_instruction(code[pc + 1], stack)
                    pc += 2
                elif op == 0xD8 and code[pc + 1] == 0x1A:
                    count = word(code, pc + 2)
                    offsets = struct.unpack_from(f"<{count}H", code, pc + 4)
                    stack.append(
                        [
                            mod.data[o : mod.data.index(0, o)].decode("latin1")
                            for o in offsets
                        ]
                    )
                    pc += 4 + 2 * count
                elif op in (0xA6, 0xAA, 0xAB):
                    start = pc + {0xA6: 1, 0xAA: 2, 0xAB: 3}[op]
                    dimensions, rank = code[start : start + 2]
                    if not 0 < dimensions <= rank or dimensions > len(stack):
                        raise ValueError("Invalid multidimensional array rank")
                    sizes = stack[-dimensions:]
                    del stack[-dimensions:]

                    def allocate(depth):
                        if depth == dimensions:
                            return 0 if op == 0xA6 and dimensions == rank else None
                        length = sizes[depth]
                        if not 0 <= length <= 100000:
                            raise ValueError("Invalid array dimension")
                        return [allocate(depth + 1) for _ in range(length)]

                    stack.append(allocate(0))
                    pc += 5 if op == 0xAB else 4
                elif 0xB2 <= op <= 0xB7:
                    value, index, array = stack.pop(), stack.pop(), stack.pop()
                    if not 0 <= index < len(array):
                        raise GuestException(
                            "java.lang.ArrayIndexOutOfBoundsException", str(index)
                        )
                    if op == 0xB2:
                        value &= 255
                    elif op == 0xB3:
                        value &= 65535
                    elif op == 0xB4:
                        value = ((value + 32768) & 65535) - 32768
                    array[index] = value
                    pc += 1
                elif 0xAC <= op <= 0xB1:
                    index, array = stack.pop(), stack.pop()
                    if not 0 <= index < len(array):
                        raise GuestException(
                            "java.lang.ArrayIndexOutOfBoundsException", str(index)
                        )
                    value = array[index]
                    stack.append(((value + 128) & 255) - 128 if op == 0xAC else value)
                    pc += 1
                elif op == 0x2D:
                    kind, length, offset = struct.unpack_from("<BHH", code, pc + 1)
                    if kind == 2:
                        value = bytearray(mod.data[offset : offset + length])
                        if len(value) != length:
                            raise ValueError("Incomplete array literal")
                    else:
                        fmt = {1: "B", 3: "H", 4: "h", 5: "i", 6: "q"}[kind]
                        width = struct.calcsize("<" + fmt)
                        if length % width:
                            raise ValueError("Unaligned primitive array literal")
                        value = list(
                            struct.unpack_from(
                                f"<{length // width}{fmt}", mod.data, offset
                            )
                        )
                    stack.append(value)
                    pc += 6
                elif op in (0xA5, 0xA8, 0xA9):
                    length = stack.pop()
                    if not 0 <= length <= 1_000_000:
                        raise ValueError("Invalid array length")
                    stack.append([0 if op == 0xA5 else None] * length)
                    pc += 3 if op == 0xA9 else 2
                elif op in (0x7A, 0x7C, 0x7E, 0x84, 0x86, 0x88):
                    right, left = stack.pop(), stack.pop()
                    calc = {
                        0x7A: operator.add,
                        0x7C: operator.sub,
                        0x7E: operator.mul,
                        0x84: operator.and_,
                        0x86: operator.or_,
                        0x88: operator.xor,
                    }[op]
                    num = calc(left, right)
                    stack.append((num + 0x80000000) % 0x100000000 - 0x80000000)
                    pc += 1
                elif op in (0x91, 0x92, 0x95, 0x94, 0x97, 0x99, 0x9B, 0x9D):
                    right, left = stack.pop(), stack.pop()
                    loop = self.copy_loops[mod].get(pc) if op == 0x99 and left < right else None
                    if loop:
                        field, row, src, base, index = loop
                        rows = locals_[0].fields.get(field)
                        source, start = locals_[src], locals_[base]
                        if (isinstance(rows, list) and 0 <= locals_[row] < len(rows)
                                and isinstance(source, (list, bytearray, bytes))):
                            target = rows[locals_[row]]
                            if (isinstance(target, (list, bytearray)) and target is not source
                                    and 0 <= left <= right <= len(target)
                                    and 0 <= start+left <= start+right <= len(source)):
                                target[left:right] = bytes(v & 255 for v in source[start+left:start+right])
                                locals_[index] = right
                                pc += 18
                                continue
                    if op == 0x99 and left < right and (vertex := self.vertex_loops[mod].get(pc)):
                        advance = copy_vertex_range(vertex, locals_, left, right)
                        if advance:
                            pc += advance
                            continue
                    compare = {
                        0x91: operator.eq,
                        0x92: operator.is_,
                        0x95: operator.is_not,
                        0x94: operator.ne,
                        0x97: operator.gt,
                        0x99: operator.ge,
                        0x9B: operator.lt,
                        0x9D: operator.le,
                    }[op]
                    pc = (
                        pc + 1 + struct.unpack_from("b", code, pc + 1)[0]
                        if compare(left, right)
                        else pc + 2
                    )
                elif op in (0x98, 0x9A, 0x9C, 0x9E):
                    value = stack.pop()
                    compare = {
                        0x98: operator.gt,
                        0x9A: operator.ge,
                        0x9C: operator.lt,
                        0x9E: operator.le,
                    }[op]
                    pc = (
                        pc + 1 + struct.unpack_from("b", code, pc + 1)[0]
                        if compare(value, 0)
                        else pc + 2
                    )
                elif op in (0xA3, 0xA4, 0x2F):
                    value = stack.pop()
                    length = word(code, pc + 1)
                    cursor = pc + 3
                    if op == 0x2F:
                        low = struct.unpack_from("<i", code, cursor)[0]
                        table = cursor + 4
                        # The first label is the default. Case labels start at low + 1.
                        index = value - low
                        cursor = table + (2 * index if 0 < index < length else 0)
                    else:
                        fmt, width = ("<h", 2) if op == 0xA3 else ("<i", 4)
                        for _ in range(length):
                            key = struct.unpack_from(fmt, code, cursor)[0]
                            cursor += width
                            if value == key:
                                break
                            cursor += 2
                    pc = cursor + struct.unpack_from("<h", code, cursor)[0]
                elif op == 0xA2:
                    pc += 1 + struct.unpack_from("<h", code, pc + 1)[0]
                elif op in (0x93, 0x96, 0x9F, 0xA0, 0xA1):
                    jump = True
                    if op != 0xA1:
                        zero = stack.pop() in (None, 0)
                        jump = zero if op in (0x93, 0x9F) else not zero
                    pc = (
                        pc + 1 + struct.unpack_from("b", code, pc + 1)[0]
                        if jump
                        else pc + 2
                    )
                elif op == 0xDE or (op == 1 and pc + 1 not in mod.relocations):
                    slot, words = (
                        (code[pc + 1] >> 2, 1 + (code[pc + 1] & 3))
                        if op == 0xDE
                        else (word(code, pc + 1), code[pc + 3])
                    )
                    if not 0 < words <= len(stack):
                        raise ValueError("Invalid virtual call receiver")
                    arguments = stack[-words:]
                    del stack[-words:]
                    receiver = arguments[0]
                    if receiver is None or receiver == 0:
                        raise GuestException("java.lang.NullPointerException")
                    guest_target = None
                    if isinstance(receiver, Instance) and receiver.name in self.owners:
                        if slot < 3:
                            object_method = ("hashCode", "equals", "toString")[slot]
                            params = ((0, "java.lang.Object"),) if slot == 1 else ()
                            guest_target = self.callback_method(receiver, object_method, params)
                        else:
                            guest_target = self.guest_slot(receiver.name, slot)
                    if guest_target is not None:
                        defining, target = guest_target
                        result = self.execute(defining, target.entry, arguments)
                    elif slot == 0 and words == 1:
                        if isinstance(receiver, str):
                            h = 0
                            raw = receiver.encode("utf-16-be", errors="surrogatepass")
                            for (unit,) in struct.iter_unpack(">H", raw):
                                h = (31 * h + unit) & 0xffffffff
                        else:
                            h = id(receiver) & 0xffffffff
                        result = (h ^ 0x80000000) - 0x80000000
                    elif slot == 1 and words == 2:
                        if (
                            isinstance(receiver, str)
                            or isinstance(receiver, Instance)
                            and receiver.name == "java.lang.String"
                        ):
                            result = self.system_call(
                                "java.lang.String", "equals", arguments, ()
                            )
                        else:
                            result = int(receiver is arguments[1])
                    elif slot == 2 and words == 1 and isinstance(receiver, str):
                        result = receiver
                    elif slot == 2 and words == 1 and isinstance(receiver, Instance) and receiver.name.endswith(("Exception", "Error")):
                        message = receiver.fields.get("message")
                        result = receiver.name + (": " + message if message else "")
                    elif (
                        slot == 2
                        and words == 1
                        and isinstance(receiver, Instance)
                        and receiver.name
                        in ("java.lang.StringBuffer", "java.lang.String")
                    ):
                        result = receiver.fields["text"]
                    elif slot == 2 and words == 1 and isinstance(receiver, Instance):
                        result = f"{receiver.name}@{id(receiver) & 0xffffffff:x}"
                    else:
                        raise NotImplementedError(
                            f"Virtual method slot {slot} of {getattr(receiver, 'name', type(receiver).__name__)}"
                        )
                    if result is not VOID:
                        stack.append(result)
                    pc += 2 if op == 0xDE else 4
                elif op == 2:
                    site = (mod, pc)
                    descriptor = self.interface_calls.get(site)
                    if descriptor is None:
                        offset = word(code, pc + 1)
                        name, prototype = struct.unpack_from("<HH", mod.data, offset + 2)
                        descriptor = identifier(mod.data, name), mod.types(prototype)
                        self.interface_calls[site] = descriptor
                    member, types = descriptor
                    count = len(types)
                    if not 0 < count <= len(stack):
                        raise ValueError("Invalid interface call stack")
                    actuals = stack[-count:]
                    del stack[-count:]
                    receiver = actuals[0]
                    if receiver.name in self.owners:
                        match = self.callback_method(receiver, member, types[1:])
                        if match is None:
                            raise NotImplementedError(f"Missing interface method {receiver.name}.{member}{types[1:]}")
                        defining, target = match
                        result = self.execute(defining, target.entry, actuals)
                    else:
                        result = self.system_call(receiver.name, member, actuals, types)
                    if result is not VOID:
                        stack.append(result)
                    pc += 6
                elif op in (1, 3, 4, 5, 6, 7, 8, 12, 13):
                    result = self.invoke(mod, pc, op, stack, locals_)
                    if op in (12, 13):
                        return result
                    pc += 5 if op in (4, 6, 8) else 4
                else:
                    raise NotImplementedError(f"RIM opcode 0x{op:02x}")
            except GuestException as exc:
                site = f"{method.owner}.{method.name} at 0x{pc:04x}"
                exc.add_note(site)
                for caught, handler in mod.handlers(method, pc):
                    if exc.matches(caught):
                        if not hasattr(exc.value, "throw_sites"):
                            exc.value.throw_sites = tuple(exc.__notes__)
                        stack[:] = [exc.value]
                        pc = handler
                        break
                else:
                    raise
            except (NotImplementedError, KeyError, ValueError, IndexError, TypeError) as exc:
                exc.add_note(f"{method.owner}.{method.name} at 0x{pc:04x}")
                raise
        raise ValueError("Routine ended without return")


def join_resource_chunks(resources):
    chunks = {}
    for key, data in resources.items():
        if isinstance(key, str) and key.startswith("__"):
            base, separator, offset = key[2:].rpartition("@")
            if (
                separator
                and offset.isascii()
                and offset.isdecimal()
                and base in resources
            ):
                chunks.setdefault(base, []).append((int(offset), data))
    for base, parts in chunks.items():
        parts.sort(key=lambda part: part[0])
        if parts[0] != (0, resources[base]):
            continue
        joined = bytearray()
        for offset, data in parts:
            if offset != len(joined):
                raise ValueError(
                    f"Incomplete COD resource {base} at byte {len(joined)}"
                )
            joined.extend(data)
        resources[base] = joined


def start_application(vm, database):
    for module in vm.modules.values():
        for entry in module.entries:
            if entry["method"] != "main":
                continue
            owner = ".".join(filter(None, (entry["package"], entry["type"])))
            if owner == "javax.microedition.midlet.MIDletMain":
                return start_midlet(vm, database)
            target = vm.modules.get(entry["module"])
            if target and owner in target.classes:
                vm.stores = RecordStores(database, module.name)
                vm.manifest = {}
                vm.rim = RimUi(vm)
                for provider in vm.owners:
                    if provider.endswith("RIMResources"):
                        vm.initialize(provider)
                for table in vm.static.values():
                    if isinstance(table, Instance) and table.name == "java.util.Hashtable":
                        vm.resources.update({key: value for key, value in table.fields.items()
                                             if isinstance(value, (bytes, bytearray))})
                join_resource_chunks(vm.resources)
                vm.initialize(owner)
                return vm.execute(target, vm.find(owner, "main").entry, [[]])
    return start_midlet(vm, database)


def start_midlet(vm, database):
    providers = [name for name in vm.owners if name.endswith("RIMResources")]
    if len(providers) != 1:
        raise ValueError("Expected one RIMResources provider")
    provider = providers[0]
    vm.stores = RecordStores(database, vm.owners[provider].name)
    vm.initialize(provider)
    tables = [
        v
        for v in vm.static.values()
        if isinstance(v, Instance) and v.name == "java.util.Hashtable"
    ]
    entries = {k: v for t in tables for k, v in t.fields.items()}
    manifest = next(
        v for k, v in entries.items() if k.upper().lstrip("/") == "META-INF/MANIFEST.MF"
    )
    vm.manifest = message_from_bytes(manifest)
    cls = vm.manifest["MIDlet-1"].split(",")[-1].strip()
    vm.resources = next(
        t.fields
        for t in tables
        if any(k.upper().lstrip("/") == "META-INF/MANIFEST.MF" for k in t.fields)
    )
    join_resource_chunks(vm.resources)
    mod = vm.owners[provider]
    factory = Instance(provider)
    vm.execute(mod, vm.find(provider, "<init>").entry, [factory])
    midlet = vm.execute(
        mod, vm.find(provider, "instantiateMIDlet").entry, [factory, cls]
    )
    vm.execute(vm.owners[midlet.name], vm.find(midlet.name, "startApp").entry, [midlet])


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("bundle", type=Path)
    parser.add_argument(
        "--frame",
        type=Path,
        help="run the guest thread and save the requested nonblack presentation",
    )
    parser.add_argument(
        "--data",
        default=":memory:",
        help="SQLite file for persistent per-suite RMS records",
    )
    parser.add_argument(
        "--presentation",
        type=int,
        default=1,
        help="earliest guest presentation to capture",
    )
    parser.add_argument(
        "--key",
        type=int,
        nargs=2,
        action="append",
        default=[],
        metavar=("FRAME", "KEYCODE"),
        help="press a MIDP key after a frame, then release on the following frame",
    )
    parser.add_argument("--width", type=int, default=352)
    parser.add_argument("--height", type=int, default=416)
    args = parser.parse_args()
    if min(args.presentation, args.width, args.height) < 1:
        parser.error("Presentation number and screen dimensions must be positive")
    parts = [Module(b) for b in modules_in(args.bundle.name, args.bundle.read_bytes())]
    vm = Runtime(parts, args.width, args.height, args.presentation)
    vm.key_events = sorted(
        (frame + delta, callback, key)
        for frame, key in args.key
        for delta, callback in ((0, "keyPressed"), (1, "keyReleased"))
    )
    try:
        start_application(vm, args.data)
        if args.frame:
            vm.run_threads()
    except FrameReady:
        if args.frame:
            vm.buffer.save(args.frame)
            print(f"Guest presented frame {vm.presents} at {vm.width} × {vm.height}")
        return
    except SessionEnded:
        pass
    finally:
        vm.close_threads()
        if hasattr(vm, "gles"):
            vm.gles.close()
        if hasattr(vm, "stores"):
            vm.stores.db.close()
    if args.frame:
        raise ValueError("Guest exited without presenting the requested frame")


if __name__ == "__main__":
    main()
