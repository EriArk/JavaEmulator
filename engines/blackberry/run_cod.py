# SPDX-License-Identifier: GPL-3.0-only
"""Execute RIM MIDlet startup bytecode on the development host."""

from argparse import ArgumentParser
from email import message_from_bytes
from pathlib import Path
import struct
import operator

from cod_runtime import Module, word
from inspect_cod import identifier, modules_in
from rms import RecordStores
from rim_ui import RimUi
from midp_host import FrameReady, GuestException, Instance, Long, MidpHost, SessionEnded, VOID


class Runtime(MidpHost):
    def __init__(self, modules, width, height, presentation=1):
        self.modules = {m.name: m for m in modules}
        self.owners = {name: m for m in modules for name in m.classes}
        self.static = {}
        self.initialized = set()
        self.call_sites = {}
        self.rim = None
        self.instructions = 0
        self.last_presentation = 0
        self.last_frame_instruction = 0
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

    def callback_method(self, receiver, name):
        for owner in self.ancestors(receiver.name):
            mod = self.owners[owner]
            for entry in mod.virtuals[owner]:
                if mod.methods[entry].name == name:
                    return mod, mod.methods[entry]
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

    def execute(self, mod, entry, args):
        code = mod.code
        method = mod.methods[entry]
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
            if self.last_presentation != self.presents:
                self.last_presentation = self.presents
                self.last_frame_instruction = self.instructions
            if self.instructions - self.last_frame_instruction > 5_000_000:
                raise RuntimeError(
                    "Game executed five million instructions without presenting a frame"
                )
            op = code[pc]
            try:
                if op in (14, 15, 16, 0xDD, 0x14):
                    pc += 1
                elif op == 0x13:
                    pc += 2
                elif op in (0x1F, 0x20, 0x21):
                    return VOID
                elif op in (0x18, 0x1B, 0x1E):
                    return stack.pop()
                elif op in (0x22, 0x23, 0x2C):
                    stack.append({0x22: None, 0x23: 0, 0x2C: 1}[op])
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
                    stack.append(len(stack.pop()))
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
                    locals_.extend([None] * (slot + 1 - len(locals_)))
                    locals_[slot] = stack.pop()
                    pc += 2
                elif 0x37 <= op <= 0x46:
                    stack.append(locals_[(op - 0x37) % 8])
                    pc += 1
                elif 0x4D <= op <= 0x5C:
                    slot = (op - 0x4D) % 8
                    locals_.extend([None] * (slot + 1 - len(locals_)))
                    locals_[slot] = stack.pop()
                    pc += 1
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
                elif op in (0x19, 0x1C):
                    return locals_[0].fields.get(
                        mod.relocations.get(pc + 1, code[pc + 1]), 0
                    )
                elif op == 0x5D:
                    if pc == entry and method.end == entry + 2:
                        target, value = locals_[:2]
                    else:
                        value, target = stack.pop(), stack.pop()
                    target.fields[mod.relocations.get(pc + 1, code[pc + 1])] = value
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
                elif op in (0x67, 0x63, 0x65, 0x5F, 0x61):
                    slot = mod.relocations.get(pc + 1, code[pc + 1])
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
                elif op in (0xC1, 0xC2):
                    expected = (
                        mod.classes[code[pc + 1]]
                        if op == 0xC1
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
                    if value not in (None, 0) and expected not in (
                        actual,
                        "java.lang.Object",
                    ):
                        raise NotImplementedError(f"cast {actual} to {expected}")
                    pc += 2 if op == 0xC1 else 3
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
                        if not low <= value < low + length:
                            pc = table + 2 * length
                            continue
                        cursor = table + 2 * (value - low)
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
                    if slot == 1 and words == 2:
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
                    elif (
                        slot == 2
                        and words == 1
                        and isinstance(receiver, Instance)
                        and receiver.name
                        in ("java.lang.StringBuffer", "java.lang.String")
                    ):
                        result = receiver.fields["text"]
                    else:
                        raise NotImplementedError(
                            f"Virtual method slot {slot} of {getattr(receiver, 'name', type(receiver).__name__)}"
                        )
                    stack.append(result)
                    pc += 2 if op == 0xDE else 4
                elif op == 2:
                    offset = word(code, pc + 1)
                    _, _, name, prototype, _ = struct.unpack_from(
                        "<BBHHH", mod.data, offset
                    )
                    types = mod.types(prototype)
                    count = len(types)
                    if not 0 < count <= len(stack):
                        raise ValueError("Invalid interface call stack")
                    actuals = stack[-count:]
                    del stack[-count:]
                    receiver = actuals[0]
                    member = identifier(mod.data, name)
                    if receiver.name in self.owners:
                        result = self.callback(receiver, member, *actuals[1:])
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
            except (NotImplementedError, KeyError, ValueError, IndexError) as exc:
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
            while vm.threads:
                target = vm.threads.pop(0)
                vm.execute(vm.owners[target.name], vm.find(target.name, "run").entry, [target])
    except FrameReady:
        if args.frame:
            vm.buffer.save(args.frame)
            print(f"Guest presented frame {vm.presents} at {vm.width} × {vm.height}")
        return
    except SessionEnded:
        pass
    finally:
        if hasattr(vm, "stores"):
            vm.stores.db.close()
    if args.frame:
        raise ValueError("Guest exited without presenting the requested frame")


if __name__ == "__main__":
    main()
