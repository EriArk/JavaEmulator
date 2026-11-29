# SPDX-License-Identifier: GPL-3.0-only
"""Execute RIM MIDlet startup bytecode on the development host."""

from argparse import ArgumentParser
from email import message_from_bytes
from pathlib import Path
import struct
import operator

from cod_runtime import Module, word
from inspect_cod import modules_in
from rms import RecordStores
from midp_host import FrameReady, Instance, Long, MidpHost, VOID


class Runtime(MidpHost):
    def __init__(self, modules, width, height, presentation=1):
        self.modules = {m.name: m for m in modules}
        self.owners = {name: m for m in modules for name in m.classes}
        self.static = {}
        self.initialized = set()
        self.instructions = 0
        super().__init__(width, height, presentation)

    def callback(self, receiver, method, *args):
        return self.execute(
            self.owners[receiver.name],
            self.find(receiver.name, method).entry,
            [receiver, *args],
        )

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
            matches = [m for m in matches if (m.prototype, m.result) == signature]
        if len(matches) != 1:
            raise ValueError(f"Cannot resolve {owner}.{name} {signature}")
        return matches[0]

    def invoke(self, mod, pc, op, stack, locals_):
        code = mod.code
        symbol = mod.relocations.get(pc + 1)
        target = None
        tail = op in (12, 13)
        if symbol:
            owner, name = symbol
            if owner in self.owners:
                signature = mod.prototypes.get(pc + 1)
                if self.owners[owner] is mod:
                    target = self.find(owner, name, signature)
                else:
                    other = self.owners[owner]
                    params, result = (mod.types(i) for i in signature)
                    matches = [
                        m
                        for m in other.methods.values()
                        if m.owner == owner
                        and m.name == name
                        and other.types(m.prototype) == params
                        and other.types(m.result) == result
                    ]
                    if len(matches) != 1:
                        raise ValueError(
                            f"Cannot resolve sibling call {owner}.{name} {params}"
                        )
                    target = matches[0]
            if target:
                count = target.parameters
            elif tail:
                count = len(locals_)
            elif op == 8:
                count = len(mod.types(mod.prototypes[pc + 1][0]))
            else:
                count = code[pc + {1: 3, 6: 4, 4: 4}[op]]
        else:
            cross = op in (4, 6, 8, 13)
            other = self.modules[mod.imports[code[pc + 1]]] if cross else mod
            address_at = pc + 1 + int(cross or op == 7) + int(op == 8)
            target = other.methods[word(code, address_at)]
            owner, name, count = target.owner, target.name, target.parameters
        if tail:
            args = locals_[:count]
        else:
            if count > len(stack):
                raise ValueError("Operand stack underflow on invoke")
            args = stack[-count:] if count else []
            if count:
                del stack[-count:]
        if target:
            if op in (7, 8):
                self.initialize(owner)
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
        if len(args) != method.parameters:
            raise ValueError(f"Incorrect argument count for {method}")
        # Local variables are initialised by bytecode before being read.
        locals_ = list(args)
        stack = []
        pc = entry
        while pc < method.end:
            self.instructions += 1
            if self.instructions > 1_000_000:
                raise RuntimeError("Startup instruction budget exhausted")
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
                elif op == 0x74:
                    stack.append(Long(stack.pop()))
                    pc += 1
                elif op in (0x7B, 0x7D, 0x89, 0x85, 0x87, 0x8B, 0x8D, 0x8F):
                    right, left = stack.pop(), stack.pop()
                    if op in (0x8B, 0x8D, 0x8F):
                        right &= 63
                    if op == 0x8F:
                        left &= (1 << 64) - 1
                    calc = {
                        0x7B: operator.add,
                        0x7D: operator.sub,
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
                elif op in (0x80, 0x82):
                    right, left = stack.pop(), stack.pop()
                    quotient = abs(left) // abs(right)
                    if (left < 0) != (right < 0):
                        quotient = -quotient
                    stack.append(quotient if op == 0x80 else left - quotient * right)
                    pc += 1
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
                elif op == 0xD0:
                    if isinstance(stack[-1], Long):
                        stack.append(stack[-1])
                    else:
                        stack.extend(stack[-2:])
                    pc += 1
                elif op == 0xCF:
                    stack.append(stack[-1])
                    pc += 1
                elif op == 0xCD:
                    stack.pop()
                    pc += 1
                elif 0x69 <= op <= 0x70:
                    cross = op in (0x6A, 0x6C, 0x6E, 0x70)
                    other = self.modules[mod.imports[code[pc + 1]]] if cross else mod
                    key = (other.name, word(code, pc + 2 + cross))
                    self.initialize(other.classes[code[pc + 1 + cross]])
                    if op <= 0x6C:
                        self.static[key] = stack.pop()
                    else:
                        value = self.static.get(key, 0)
                        stack.append(Long(value) if op in (0x6F, 0x70) else value)
                    pc += 4 + cross
                elif op in (0x67, 0x63, 0x5F):
                    slot = mod.relocations.get(pc + 1, code[pc + 1])
                    if op in (0x67, 0x63):
                        target = locals_[0] if op == 0x67 else stack.pop()
                        stack.append(target.fields.get(slot, 0))
                    else:
                        value = stack.pop()
                        stack.pop().fields[slot] = value
                    pc += 2
                elif op in (0xC1, 0xC2):
                    expected = (
                        mod.classes[code[pc + 1]]
                        if op == 0xC1
                        else mod.relocations[pc + 1]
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
                        mod.relocations[pc + 1]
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
                elif op == 0xA6:
                    dimensions, rank = code[pc + 1 : pc + 3]
                    sizes = stack[-dimensions:]
                    del stack[-dimensions:]

                    def allocate(depth):
                        if depth == dimensions:
                            return 0 if dimensions == rank else None
                        length = sizes[depth]
                        if not 0 <= length <= 100000:
                            raise ValueError("Invalid array dimension")
                        return [allocate(depth + 1) for _ in range(length)]

                    stack.append(allocate(0))
                    pc += 4
                elif 0xB2 <= op <= 0xB7:
                    value, index, array = stack.pop(), stack.pop(), stack.pop()
                    if not 0 <= index < len(array):
                        raise IndexError("Array store outside guest array")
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
                        raise IndexError("Array load outside guest array")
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
                        value = list(
                            struct.unpack_from(f"<{length}{fmt}", mod.data, offset)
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
                elif op in (0x91, 0x94, 0x97, 0x99, 0x9B, 0x9D):
                    right, left = stack.pop(), stack.pop()
                    compare = {
                        0x91: operator.eq,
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
                elif op in (1, 3, 4, 5, 6, 7, 8, 12, 13):
                    result = self.invoke(mod, pc, op, stack, locals_)
                    if op in (12, 13):
                        return result
                    pc += 5 if op in (4, 6, 8) else 4
                else:
                    raise NotImplementedError(f"RIM opcode 0x{op:02x}")
            except (NotImplementedError, KeyError, ValueError, IndexError) as exc:
                exc.add_note(f"{method.owner}.{method.name} at 0x{pc:04x}")
                raise
        raise ValueError("Routine ended without return")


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
    providers = [name for name in vm.owners if name.endswith("RIMResources")]
    if len(providers) != 1:
        raise ValueError("Expected one RIMResources provider")
    provider = providers[0]
    vm.key_events = sorted(
        (frame + delta, callback, key)
        for frame, key in args.key
        for delta, callback in ((0, "keyPressed"), (1, "keyReleased"))
    )
    vm.stores = RecordStores(args.data, vm.owners[provider].name)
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
    cls = message_from_bytes(manifest)["MIDlet-1"].split(",")[-1].strip()
    vm.resources = next(
        t.fields
        for t in tables
        if any(k.upper().lstrip("/") == "META-INF/MANIFEST.MF" for k in t.fields)
    )
    mod = vm.owners[provider]
    factory = Instance(provider)
    vm.execute(mod, vm.find(provider, "<init>").entry, [factory])
    midlet = vm.execute(
        mod, vm.find(provider, "instantiateMIDlet").entry, [factory, cls]
    )
    print(
        f"{len(parts)} COD modules, {len(vm.resources)} resources, MIDlet {midlet.name}",
        flush=True,
    )
    vm.execute(vm.owners[midlet.name], vm.find(midlet.name, "startApp").entry, [midlet])
    print(
        f"Display {vm.canvas.name}, {len(vm.threads)} queued thread(s), {vm.instructions} instructions"
    )
    if args.frame:
        try:
            for target in vm.threads:
                vm.execute(
                    vm.owners[target.name], vm.find(target.name, "run").entry, [target]
                )
        except FrameReady:
            vm.buffer.save(args.frame)
            print(f"Guest presented frame {vm.presents} at {vm.width} × {vm.height}")
        else:
            raise ValueError("Guest threads returned without presenting a frame")


if __name__ == "__main__":
    main()
