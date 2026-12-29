// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>
#include <limits>
#include <type_traits>

namespace exn {
namespace {
using Long = std::uint64_t;
using Int = std::int32_t;
constexpr Word isStatic = 8;
constexpr Word reference = 0x99, longType = 0x6e;

Word signedByte(Word value) { return static_cast<std::int8_t>(value); }
Word signedShort(Word value) { return static_cast<std::int16_t>(value); }

// A frame owns its arguments and all temporary words. Taking arguments just
// moves the stack cursor, so the span remains valid throughout a nested call.
struct Frame {
    Bytes block;
    Word pc, handlers, locals, sp, resume = 0;
    Words words;

    Frame(Bytes bytes, Word header, Args args) : block(bytes) {
        require(block.size() <= 65536, "Oversize ExEn class");
        const Bytes info = part(block, header, 6);
        pc = header + 6;
        handlers = u16(info, 4);
        sp = locals = u16(info, 2);
        const Word size = locals + u16(info, 0);
        require(size <= 4096 && args.size() <= locals, "Invalid ExEn frame size");
        words.resize(size);
        std::copy(args.begin(), args.end(), words.begin());
    }

    Byte next() {
        require(pc < block.size(), "Missing ExEn instruction or operand");
        return block[pc++];
    }
    Word operand() {
        pc = (pc + 1) & ~Word(1);
        const Word value = u16(block, pc);
        pc += 2;
        return value;
    }
    void jump(Word target) {
        require(target != 0 && target < block.size(), "Invalid ExEn branch");
        pc = target;
    }

    void push(Word value) {
        require(sp < words.size(), "ExEn stack overflow");
        words[sp++] = value;
    }
    Word pop() {
        require(sp > locals, "ExEn stack underflow");
        return words[--sp];
    }
    Args take(Word count) {
        require(count <= sp - locals, "Missing ExEn operands");
        sp -= count;
        return Args(words).subspan(sp, count);
    }
    void pushLong(Long value) {
        push(Word(value));
        push(Word(value >> 32));
    }
    Long popLong() {
        const Long high = pop();
        return (high << 32) | pop();
    }
    Word &local(Word index) {
        require(index < locals, "Invalid ExEn local");
        return words[index];
    }
    void transfer(Word index, bool store, bool wide) {
        if (store) {
            if (wide) local(index + 1) = pop();
            local(index) = pop();
        } else {
            push(local(index));
            if (wide) push(local(index + 1));
        }
    }
    void duplicate(Byte op) {
        const Word width = op < 0x5c ? 1 : 2;
        const Word below = (op - 0x59) % 3;
        require(width + below <= sp - locals, "ExEn dup underflow");
        require(width <= words.size() - sp, "ExEn dup overflow");
        auto end = words.begin() + sp;
        std::copy(end - width, end, end);
        std::rotate(end - width - below, end, end + width);
        sp += width;
    }

    void select(Byte op) {
        const Int key = Int(pop());
        const Word fallback = operand();
        const bool compact = op == 0xcc || op == 0xcd;
        const bool lookup = op == 0xab || op == 0xcc;
        Word count = lookup ? operand() : 0;
        if (!compact) pc = (pc + 3) & ~Word(3);
        const auto readKey = [&]() -> Int {
            if (compact) return std::int16_t(operand());
            const Word value = u32(block, pc);
            pc += 4;
            return Int(value);
        };

        Word index = none;
        if (lookup) {
            for (Word i = 0; i < count; ++i) {
                if (readKey() == key && index == none) index = i;
            }
        } else {
            const Int low = readKey(), high = readKey();
            const std::int64_t length = std::int64_t(high) - low + 1;
            require(length > 0 && length <= 32768, "Invalid ExEn switch range");
            count = Word(length);
            if (key >= low && key <= high) index = Word(key) - Word(low);
        }
        const Bytes targets = part(block, pc, count * 2);
        jump(index == none ? fallback : u16(targets, index * 2));
    }

    bool catchException(VM &vm, Word owner, Word handle) {
        if (!handlers) return false;
        const Word count = u16(block, handlers);
        const Bytes table = part(block, handlers + 2, count * 8);
        for (Word i = 0; i < table.size(); i += 8) {
            if (pc < u16(table, i) || pc > u16(table, i + 2)) continue;
            const Word ref = u16(table, i + 6);
            if (ref && !vm.program.instance(vm.object(handle).type, vm.program.resolve(owner, ref)))
                continue;
            jump(u16(table, i + 4));
            push(handle);
            return true;
        }
        return false;
    }
};

[[noreturn]] void fault(VM &vm, const char *name) {
    const Word type = vm.program.lookup(classHash(name));
    // The stock class set lacks several VM exception classes.
    if (type >= vm.program.classes.size()) throw Error(name);
    vm.initialize(type);
    const Word handle = vm.allocate(type);
    const Word init = vm.program.classes[type].init;
    if (init) vm.invoke(vm.program.localMethod(type, init), Args(&handle, 1));
    throw Thrown{handle};
}

Word nonnull(VM &vm, Word handle) {
    if (!handle) fault(vm, "java.lang.NullPointerException");
    return handle;
}

template<class U>
U calculate(VM &vm, Byte op, U left, U right) {
    using S = std::make_signed_t<U>;
    switch (op) {
    case 0x60: return left + right;
    case 0x64: return left - right;
    case 0x68: return left * right;
    case 0x6c: case 0x70:
        if (!right) fault(vm, "java.lang.ArithmeticException");
        // Java defines both results even when the signed quotient won't fit.
        if (S(left) == std::numeric_limits<S>::min() && S(right) == -1)
            return op == 0x6c ? left : 0;
        return op == 0x6c ? U(S(left) / S(right)) : U(S(left) % S(right));
    case 0x7e: return left & right;
    case 0x80: return left | right;
    case 0x82: return left ^ right;
    default: throw Error("Unsupported ExEn arithmetic");
    }
}

bool compare(Byte op, Int a, Int b) {
    switch (op) {
    case 0x99: case 0x9f: case 0xa5: case 0xc6: return a == b;
    case 0x9a: case 0xa0: case 0xa6: case 0xc7: return a != b;
    case 0x9b: case 0xa1: return a < b;
    case 0x9c: case 0xa2: return a >= b;
    case 0x9d: case 0xa3: return a > b;
    case 0x9e: case 0xa4: return a <= b;
    default: throw Error("Invalid ExEn comparison");
    }
}

Word arrayLength(const Object &a) {
    const Word stride = a.element == longType ? 2 : 1;
    require(a.slots.size() % stride == 0 && a.slots.size() / stride <= 65535,
            "Invalid ExEn array size");
    return Word(a.slots.size() / stride);
}

void accessArray(VM &vm, Frame &f, Byte op) {
    const bool store = op >= 0x4f;
    const Word kind = op - (store ? 0x4f : 0x2e);
    constexpr Word masks[] = {0x59, longType, 0, 0, 0, 0x90, 0x50, 0x15};
    const bool wide = kind == 1;
    const Word high = store && wide ? f.pop() : 0;
    Word value = store ? f.pop() : 0;
    const Word index = f.pop();
    Object &a = vm.object(nonnull(vm, f.pop()));
    if (!a.element || (a.element & masks[kind]) != masks[kind])
        fault(vm, "java.lang.Exception");
    if (index >= arrayLength(a)) fault(vm, "java.lang.ArrayIndexOutOfBoundsException");
    const Word slot = a.element == longType ? index * 2 : index;
    if (wide) require(a.element == longType, "Invalid ExEn long array");
    if (!store) value = a.slots[slot];
    switch (kind) {
    case 5: value = signedByte(value); break;
    case 6: value &= 255; break;
    case 7: value = signedShort(value); break;
    }
    if (store) {
        a.slots[slot] = value;
        if (wide) a.slots[slot + 1] = high;
    } else {
        f.push(value);
        if (wide) f.push(a.slots[slot + 1]);
    }
}

Word makeArray(VM &vm, Word element, Args lengths) {
    const Word count = lengths.front();
    if (lengths.size() == 1) return vm.array(element, count);
    const Word handle = vm.array(reference, count);
    for (Word &child : vm.arrayObject(handle).slots)
        child = makeArray(vm, element, lengths.subspan(1));
    return handle;
}

void createArray(VM &vm, Frame &f, Word owner, bool multi) {
    const Word dimensions = multi ? f.next() : 1;
    require(dimensions && dimensions <= 16, "Invalid ExEn array rank");
    const Word element = Byte(f.operand());
    switch (element) {
    case reference: vm.program.resolve(owner, f.operand()); break;
    case 0x50: case 0x55: case 0x90: case 0x15: case 0x59:
    case longType: case 0xd0: case 0xd5: break;
    default: throw Error("Unknown ExEn array type");
    }
    const Args input = f.take(dimensions);
    std::array<Word, 16> lengths{};
    Long nodes = 1, total = 0;
    for (Word i = 0; i < dimensions; ++i) {
        const Word length = multi ? signedShort(input[i]) : input[i];
        if (Int(length) < 0) fault(vm, "java.lang.NegativeArraySizeException");
        require(length <= 0xffeb, "ExEn array too large");
        lengths[i] = length;
        total += nodes;
        nodes *= length;
        require(total <= 65536 && nodes <= 1048576, "ExEn array tree too large");
    }
    f.push(makeArray(vm, element, Args(lengths).first(dimensions)));
}

struct MemberRef {
    Word hash, info, type;
    MemberRef(const Program &program, const Frame &frame, Word owner, Word offset)
        : hash(u32(frame.block, offset)), info(u16(frame.block, offset + 4)),
          type(program.resolve(owner, u16(frame.block, offset + 6))) {}
};

void call(VM &vm, Frame &f, Word owner, Byte op) {
    const Word offset = f.operand();
    const bool stat = op >= 0xf1;
    const Method *target;
    Args args;
    if (op == 0xed || op == 0xef || op == 0xf1) {
        target = &vm.program.localMethod(owner, offset);
        require(target->args <= 65535, "Invalid ExEn argument count");
        args = f.take(target->args + !stat);
        if (!stat) {
            const Word type = vm.object(nonnull(vm, args.front())).type;
            require(vm.program.instance(type, owner), "Invalid ExEn local receiver");
        }
    } else {
        const MemberRef ref(vm.program, f, owner, offset);
        args = f.take(ref.info + !stat);
        Word type = ref.type;
        if (!stat) {
            const Word receiver = vm.object(nonnull(vm, args.front())).type;
            require(vm.program.instance(receiver, ref.type), "Invalid ExEn receiver");
            if (op == 0xee) type = receiver;
        }
        target = &vm.program.method(type, ref.hash);
        require(target->args == ref.info, "Inconsistent ExEn method arguments");
    }
    require(bool(target->flags & isStatic) == stat, "Wrong ExEn invocation kind");
    const Result result = vm.invoke(*target, args);
    require(result.count <= 2, "Invalid ExEn method result");
    if (result.count) f.push(result.lo);
    if (result.count == 2) f.push(result.hi);
}

void initializeForAccess(VM &vm, const Method &method, Word type) {
    if (type == method.owner && method.offset &&
        method.offset == vm.program.classes[type].clinit) return;
    vm.initialize(type);
}

void accessField(VM &vm, Frame &f, const Method &method, Byte op) {
    const Word offset = f.operand();
    const bool stat = op == 0xf3 || op == 0xf4 || op == 0xf7 || op == 0xf8;
    const bool store = !(op & 1);
    const Field *field;
    if (op <= 0xf6) {
        field = &vm.program.localField(method.owner, offset);
    } else {
        const MemberRef ref(vm.program, f, method.owner, offset);
        Word type = ref.type;
        if (!stat) {
            // The receiver is under the value on a put. ExEn searches from
            // that object's most-derived class for external instance fields.
            const Word width = store ? (ref.info == longType ? 2 : 1) : 0;
            require(f.sp - f.locals > width, "Missing ExEn field receiver");
            type = vm.object(nonnull(vm, f.words[f.sp - width - 1])).type;
            require(vm.program.instance(type, ref.type), "Invalid ExEn field receiver");
        }
        field = &vm.program.field(type, ref.hash);
        require(field->type == ref.info, "Inconsistent ExEn field type");
        if (field->flags & 2) fault(vm, "java.lang.IllegalAccessException");
    }
    require(bool(field->flags & isStatic) == stat, "Wrong ExEn field access kind");
    const bool wide = field->type == longType;
    if (stat) initializeForAccess(vm, method, field->owner);
    const Word high = store && wide ? f.pop() : 0;
    Word value = store ? f.pop() : 0;
    const Word handle = stat ? 0 : nonnull(vm, f.pop());
    Word &low = vm.cell(handle, *field);
    if (!store) value = low;
    if (field->type < 256) {
        switch (field->type) {
        case 0x90: case 0xd5: case 0x50: case 0x55: value &= 255; break;
        case 0x15: if (!store) value = signedShort(value); break;
        case 0x59: case reference: case longType: break;
        default: throw Error("Unsupported ExEn field type");
        }
    }
    if (store) {
        if (wide) vm.cell(handle, *field, 1) = high;
        low = value;
    } else {
        f.push(value);
        if (wide) f.push(vm.cell(handle, *field, 1));
    }
}

} // namespace

Result VM::execute(const Method &method, Args args) {
    const Word owner = method.owner;
    require(owner < program.classes.size() && !(method.flags & 0x500),
            "Invalid ExEn bytecode method");
    const Class &cls = program.classes[owner];
    Frame f(cls.block, method.code, args);
    for (;;) {
        require(budget != 0, "ExEn instruction budget exhausted");
        --budget;
        const Byte op = f.next();
        try {
            if (op >= 0xd5 && op <= 0xe8) {
                const Word index = op < 0xd9 ? f.next() : (op - 0xd9) / 4;
                const Word mode = (op - 0xd5) % 4;
                f.transfer(index, mode & 1, mode & 2);
                continue;
            }
            if ((op >= 0x99 && op <= 0xa6) || op == 0xc6 || op == 0xc7) {
                const Word target = f.operand();
                const Int right = op >= 0x9f && op <= 0xa6 ? Int(f.pop()) : 0;
                if (compare(op, Int(f.pop()), right)) f.jump(target);
                continue;
            }
            switch (op) {
            case 0x00: break;
            case 0x01: f.push(0); break;
            case 0x02: case 0x03: case 0x04: case 0x05: case 0x06: case 0x07: case 0x08:
                f.push(Word(op) - 3);
                break;
            case 0x09: case 0x0a: f.pushLong(op - 9); break;
            case 0x10: f.push(signedByte(f.next())); break;
            case 0x11: f.push(signedShort(f.operand())); break;
            case 0x12: case 0x14: {
                const Word pos = f.operand();
                f.push(u32(f.block, pos));
                if (op == 0x14) f.push(u32(f.block, pos + 4));
                break;
            }
            case 0x19: f.transfer(f.next(), false, false); break;
            case 0x2a: case 0x2b: case 0x2c: case 0x2d:
                f.transfer(op - 0x2a, false, false);
                break;
            case 0x3a: f.transfer(f.next(), true, false); break;
            case 0x4b: case 0x4c: case 0x4d: case 0x4e:
                f.transfer(op - 0x4b, true, false);
                break;
            case 0x2e: case 0x2f: case 0x32: case 0x33: case 0x34: case 0x35:
            case 0x4f: case 0x50: case 0x53: case 0x54: case 0x55: case 0x56:
                accessArray(*this, f, op);
                break;
            case 0x57: f.pop(); break;
            case 0x58: f.take(2); break;
            case 0x59: case 0x5a: case 0x5b: case 0x5c: case 0x5d: case 0x5e:
                f.duplicate(op);
                break;
            case 0x5f: {
                const Word top = f.pop(), next = f.pop();
                f.push(top);
                f.push(next);
                break;
            }
            case 0x60: case 0x64: case 0x68: case 0x6c: case 0x70:
            case 0x7e: case 0x80: case 0x82: {
                const Word right = f.pop();
                f.push(calculate(*this, op, f.pop(), right));
                break;
            }
            case 0x61: case 0x65: case 0x69: case 0x6d: case 0x71:
            case 0x7f: case 0x81: case 0x83: {
                const Long right = f.popLong();
                f.pushLong(calculate(*this, op - 1, f.popLong(), right));
                break;
            }
            case 0x74: f.push(0 - f.pop()); break;
            case 0x75: f.pushLong(0 - f.popLong()); break;
            case 0x78: case 0x7a: case 0x7c: {
                const Word shift = f.pop() & 31, value = f.pop();
                if (op == 0x78) f.push(value << shift);
                if (op == 0x7a) f.push(Word(Int(value) >> shift));
                if (op == 0x7c) f.push(value >> shift);
                break;
            }
            case 0x79: case 0x7b: case 0x7d: {
                const Word shift = f.pop();
                const Long value = f.popLong();
                // Only the unsigned long shift wraps the count in ExEn.
                if (op == 0x79) f.pushLong(shift < 64 ? value << shift : 0);
                if (op == 0x7b) f.pushLong(Long(std::int64_t(value) >> std::min<Word>(63, shift)));
                if (op == 0x7d) f.pushLong(value >> (shift & 63));
                break;
            }
            case 0x84: {
                const Word index = f.next();
                f.local(index) += signedByte(f.next());
                break;
            }
            case 0x85: f.pushLong(Long(Int(f.pop()))); break;
            case 0x88: f.push(Word(f.popLong())); break;
            case 0x91: f.push(signedByte(f.pop())); break;
            case 0x92: f.push(f.pop() & 255); break;
            case 0x93: f.push(signedShort(f.pop())); break;
            case 0x94: {
                const std::int64_t b = std::int64_t(f.popLong()), a = std::int64_t(f.popLong());
                f.push(Word((a > b) - (a < b)));
                break;
            }
            case 0xa7: f.jump(f.operand()); break;
            case 0xa8: {
                const Word target = f.operand();
                f.resume = f.pc;
                f.push(0);
                f.jump(target);
                break;
            }
            case 0xa9: f.jump(f.resume); f.push(0); break;
            case 0xaa: case 0xab: case 0xcc: case 0xcd: f.select(op); break;
            case 0xb0: case 0xe9: return Result(f.pop());
            case 0xb1: return {};
            case 0xea: {
                const Word high = f.pop();
                return Result(f.pop(), high);
            }
            case 0xbb: {
                const Word type = program.resolve(owner, f.operand());
                initializeForAccess(*this, method, type);
                f.push(allocate(type));
                break;
            }
            case 0xbc: case 0xc5: createArray(*this, f, owner, op == 0xc5); break;
            case 0xbe: {
                const Object &a = object(nonnull(*this, f.pop()));
                if (!a.element) fault(*this, "java.lang.Exception");
                f.push(arrayLength(a));
                break;
            }
            case 0xbf: {
                const Word handle = nonnull(*this, f.pop());
                object(handle);
                throw Thrown{handle};
            }
            case 0xc0: case 0xc1: {
                const Word type = f.operand();
                const Word base = Byte(type) == reference ? program.resolve(owner, f.operand()) : none;
                const Word handle = f.pop();
                // ExEn checkcast consumes its descriptor but preserves the value.
                if (op == 0xc0) f.push(handle);
                else if (!handle) f.push(0);
                else if (type == reference) f.push(program.instance(object(handle).type, base));
                else f.push(object(handle).element != 0 && object(handle).element == Byte(type));
                break;
            }
            case 0xd0: {
                const Word pos = f.operand();
                const Bytes literal = part(f.block, pos + 2, u16(f.block, pos));
                f.push(string({reinterpret_cast<const char *>(literal.data()), literal.size()}));
                break;
            }
            case 0xed: case 0xee: case 0xef: case 0xf0: case 0xf1: case 0xf2:
                call(*this, f, owner, op);
                break;
            case 0xf3: case 0xf4: case 0xf5: case 0xf6:
            case 0xf7: case 0xf8: case 0xf9: case 0xfa:
                accessField(*this, f, method, op);
                break;
            default:
                throw Error("Unsupported ExEn opcode " + std::to_string(op) +
                            " in class " + std::to_string(owner) +
                            " at " + std::to_string(f.pc - 1));
            }
        } catch (const Thrown &exception) {
            if (!f.catchException(*this, owner, exception.object)) throw;
        }
    }
}

} // namespace exn
