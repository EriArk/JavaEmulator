// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"
#include "math_state.h"

#include <algorithm>
#include <cstdint>

namespace exn {
namespace {
constexpr Word objectClass = 29, classClass = 30, stringClass = 33;
constexpr Word bufferClass = 35, cloneableClass = 41, catalogClass = 52, propertyClass = 53;
constexpr Word byteType = 0x90, charType = 0x55, longType = 0x6e, referenceType = 0x99;
constexpr Word bufferLimit = 0x4000;

void checkArguments(Word index, Args args) {
    // Includes the receiver for instance methods and both halves of longs.
    static constexpr Byte math[] = {1, 1, 2, 1, 0, 1, 1, 1, 1, 1, 1, 0, 1};
    static constexpr Byte language[] = {
        1, 0, 0, 1,                   // 147 Debug
        1, 1, 1, 3,                   // 151 Object
        1, 1, 1,                      // 155 Class
        1, 1, 1, 2, 2, 2, 2, 1,       // 158 String
        2, 1, 1, 2, 2, 2, 2, 3, 1,    // 166 StringBuffer
        0, 2, 0,                      // 175 Runtime
        2, 2, 1, 2, 2, 2, 1           // 178 Catalog and GameProperty
    };
    if (index >= 110 && index <= 122) {
        require(args.size() == math[index - 110], "Invalid Math argument count");
    } else {
        require(index >= 147 && index <= 184, "Unknown language native");
        require(args.size() == language[index - 147], "Invalid language argument count");
    }
}

Word magnitude(Word x) {
    return std::int32_t(x) < 0 ? 0u - x : x;
}

Word squareRoot(std::uint64_t value) {
    Word root = 0;
    for (Word bit = 1u << 31; bit; bit >>= 1) {
        const Word candidate = root | bit;
        if (std::uint64_t(candidate) * candidate <= value) root = candidate;
    }
    return root;
}

// Only the caller's simulator supplies the quarter wave. No table is embedded.
std::int32_t cosine(Bytes system, Word angle) {
    const Word phase = angle & 2047;
    const Word half = phase & 1023;
    const Word offset = half <= 512 ? half : 1024 - half;
    const auto sample = std::int32_t(u16(system, 0x567f8 + 2 * offset));
    return phase >= 512 && phase < 1536 ? -sample : sample;
}

Word angleOf(Bytes system, Word x, Word y) {
    if (!y) return std::int32_t(x) < 0 ? 1024 : 0;
    if (!x) return std::int32_t(y) < 0 ? 1536 : 512;
    // Scale short vectors before taking the integer root to preserve direction.
    Word dx = magnitude(x), dy = magnitude(y);
    while (std::max(dx, dy) < 65536) {
        dx <<= 1;
        dy <<= 1;
    }
    const Word length = squareRoot(std::uint64_t(dx) * dx + std::uint64_t(dy) * dy);
    const auto target = std::int32_t((std::uint64_t(dx) << 16) / length);
    Word low = 0, high = 512;
    while (high - low > 1) {
        const Word mid = (low + high) / 2;
        if (cosine(system, mid) > target) low = mid;
        else high = mid;
    }
    const Word angle = std::int32_t(x) < 0 ? 1024 - low : low;
    return (std::int32_t(y) < 0 ? 0u - angle : angle) & 2047;
}

Word periodic(Bytes system, Word index, Word x, Word period) {
    require(std::int32_t(period) > 0, "Invalid Math period");
    const Word shift = index == 115 || index == 118 ? 512 : 0;
    if (index <= 116) {
        const auto phase = std::int32_t(x << 11) / std::int32_t(period);
        return cosine(system, Word(phase) - shift);
    }
    const std::uint64_t scaled = std::uint64_t(magnitude(x)) << 11;
    const Word phase = Word(scaled / period) - shift;
    const auto weight = std::int32_t((scaled % period) * 256 / period);
    const auto value = (cosine(system, phase) * (255 - weight)
                      + cosine(system, phase + 1) * weight) / 255;
    return shift && std::int32_t(x) < 0 ? -value : value;
}

// Two native words follow the declared exen.Math static fields. They belong
// to the VM, never to a process-wide generator or the gamelet timer.
std::span<Word> mathState(VM &vm) {
    require(mathClass < vm.program.classes.size() && mathClass < vm.state.statics.size(),
            "Missing Math class");
    const Word fields = vm.program.classes[mathClass].statics;
    auto &slots = vm.state.statics[mathClass];
    require(fields <= UINT16_MAX && slots.size() >= fields, "Missing Math statics");
    if (slots.size() == fields) {
        slots.resize(fields + mathStateWords);
        slots[fields] = 1;
        slots[fields + 1] = vm.state.seed = 0xc800;
    }
    require(slots.size() == fields + mathStateWords, "Invalid Math state");
    return std::span<Word>(slots).subspan(fields);
}

Result mathNative(VM &vm, Word index, Args args) {
    const Bytes system = vm.program.system;
    const Word x = args.empty() ? 0 : args[0];
    auto &seed = vm.state.seed;
    switch (index) {
    case 110: return cosine(system, x - 512);
    case 111: return cosine(system, x);
    case 112: return angleOf(system, x, args[1]);
    case 113:
        if (std::int32_t(x) > 0) mathState(vm)[0] = x;
        return {};
    case 114: return mathState(vm)[0];
    case 115: case 116: case 117: case 118:
        return periodic(system, index, x, mathState(vm)[0]);
    case 119: return magnitude(x);
    case 120:
        mathState(vm)[1] = x;
        seed = x;
        return {};
    case 121: {
        auto &aux = mathState(vm)[1];
        Word bits = seed;
        // A set sign bit survives each shift, as does an outgoing low bit.
        for (Word i = aux & 31; i; --i)
            bits = (bits >> 1) | (bits & 0x80000000u) | (bits << 31);
        aux = seed ^ 0x05960395u;
        seed = bits + aux + 0x7921u;
        return seed;
    }
    case 122: return std::int32_t(x) < 2 ? x : squareRoot(x);
    default: throw Error("Unknown Math native");
    }
}

Object &instance(VM &vm, Word handle, Word type) {
    auto &obj = vm.object(handle);
    require(!obj.element && (obj.type == type || vm.program.instance(obj.type, type)),
            "Unexpected native argument type");
    return obj;
}

const Words &characters(VM &vm, Word handle, Word type) {
    const auto &array = vm.arrayObject(handle);
    require(array.element == type || (type == charType && array.element == 0x50),
            "Invalid character array type");
    require(array.slots.size() <= UINT16_MAX, "Oversized character array");
    return array.slots;
}

std::string arrayText(VM &vm, Word handle, Word type) {
    const auto &input = characters(vm, handle, type);
    std::string text(input.size(), '\0');
    for (size_t i = 0; i < input.size(); ++i) text[i] = char(Byte(input[i]));
    return text;
}

const std::string &stringText(VM &vm, Word handle) {
    const auto &text = instance(vm, handle, stringClass).text;
    require(text.size() <= UINT16_MAX, "Oversized String");
    return text;
}

Word textArray(VM &vm, std::string_view text, Word type) {
    const Word handle = vm.array(type, Word(text.size()));
    auto &slots = vm.arrayObject(handle).slots;
    require(slots.size() == text.size(), "Invalid text array length");
    for (size_t i = 0; i < text.size(); ++i) {
        const Byte ch = Byte(text[i]);
        slots[i] = type == byteType ? Word(std::int8_t(ch)) : Word(ch);
    }
    return handle;
}

Word compare(std::string_view left, std::string_view right) {
    const size_t length = std::min(left.size(), right.size());
    const int diff = left.substr(0, length).compare(right.substr(0, length));
    if (diff) return diff < 0 ? Word(-1) : 1;
    // ExEn orders a longer string before its own prefix.
    if (left.size() == right.size()) return 0;
    return left.size() > right.size() ? Word(-1) : 1;
}

Result stringNative(VM &vm, Word index, Args args) {
    if (index == 165) return vm.string(std::to_string(std::int32_t(args[0])));
    auto &text = instance(vm, args[0], stringClass).text;
    require(text.size() <= UINT16_MAX, "Oversized String");
    switch (index) {
    case 158: return Word(text.size());
    case 159: return textArray(vm, text, charType);
    case 160: return textArray(vm, text, byteType);
    case 161: return compare(text, stringText(vm, args[1]));
    case 162: text = stringText(vm, args[1]); return {};
    case 163: text = arrayText(vm, args[1], charType); return {};
    case 164: text = arrayText(vm, args[1], byteType); return {};
    default: throw Error("Unknown String native");
    }
}

void append(Object &buffer, std::string_view text, size_t reserve = 0) {
    const size_t need = std::max(text.size(), reserve);
    require(need <= bufferLimit - buffer.text.size(), "StringBuffer overflow");
    const Word capacity = Word(buffer.text.size() + need);
    buffer.text.append(text);
    buffer.auxiliary = std::max(buffer.auxiliary, capacity);
}

Result bufferNative(VM &vm, Word index, Args args) {
    auto &buffer = instance(vm, args[0], bufferClass);
    if (index == 166) {
        require(args[1] && args[1] <= bufferLimit, "Invalid StringBuffer capacity");
        buffer.text.clear();
        buffer.auxiliary = args[1];
        return {};
    }
    require(buffer.auxiliary <= bufferLimit && buffer.text.size() <= buffer.auxiliary,
            "Invalid StringBuffer state");
    switch (index) {
    case 167: return Word(buffer.text.size());
    case 168: return buffer.auxiliary;
    case 169:
        if (args[1]) append(buffer, stringText(vm, args[1]));
        break;
    case 170: append(buffer, arrayText(vm, args[1], charType)); break;
    case 171: {
        const char ch = char(Byte(args[1]));
        append(buffer, std::string_view(&ch, 1));
        break;
    }
    case 172: append(buffer, std::to_string(std::int32_t(args[1])), 11); break;
    case 173: {
        const auto value = std::int64_t((std::uint64_t(args[2]) << 32) | args[1]);
        append(buffer, std::to_string(value), 11);
        break;
    }
    case 174: return vm.string(buffer.text);
    default: throw Error("Unknown StringBuffer native");
    }
    return args[0];
}

struct Primitive {
    Word type;
    char descriptor;
    Word wrapper;
};

constexpr Primitive primitives[] = {
    {byteType, 'B', 39}, {charType, 'C', 40}, {0x15, 'S', 47},
    {0x59, 'I', 43}, {longType, 'J', 44}, {0xd0, 'Z', 38},
    {0x50, 'C', 40}, {0xd5, 'Z', 38}
};

Word makeClass(VM &vm, Word type, std::string_view name = {}) {
    require(type < vm.program.classes.size(), "Invalid reflected type");
    const Word handle = vm.allocate(classClass);
    auto &result = vm.object(handle);
    result.auxiliary = type;
    // Preserve an array descriptor or a name absent from a stripped game class.
    if (name.starts_with('[') || vm.program.classes[type].name.empty()) result.text = name;
    return handle;
}

Word typeForName(const Program &program, std::string_view name) {
    require(!name.empty() && name.find_first_of("[];") == name.npos
            && name.find('\0') == name.npos, "Invalid class name");
    const Word type = program.lookup(classHash(name));
    require(type < program.classes.size(), "Class not found");
    return type;
}

Word forName(VM &vm, std::string_view name) {
    if (!name.starts_with('[')) return makeClass(vm, typeForName(vm.program, name), name);
    const size_t dimensions = name.find_first_not_of('[');
    require(dimensions <= 255, "Invalid array class dimensions");
    const auto component = name.substr(dimensions);
    if (component.starts_with('L') && component.ends_with(';')) {
        const auto base = component.substr(1, component.size() - 2);
        return makeClass(vm, typeForName(vm.program, base), name);
    }
    for (auto primitive : primitives)
        if (component.size() == 1 && component[0] == primitive.descriptor)
            return makeClass(vm, primitive.wrapper, name);
    throw Error("Unknown array class");
}

Word classOf(VM &vm, const Object &obj) {
    if (!obj.element) return makeClass(vm, obj.type);
    if (obj.element == referenceType) {
        // Reference arrays in the portable heap have no component class.
        return makeClass(vm, objectClass, "[Ljava.lang.Object;");
    }
    for (auto primitive : primitives) {
        if (primitive.type == obj.element) {
            const char descriptor[] = {'[', primitive.descriptor};
            return makeClass(vm, primitive.wrapper, std::string_view(descriptor, 2));
        }
    }
    throw Error("Unknown array element");
}

Word cloneObject(VM &vm, const Object &source) {
    Word handle;
    if (source.element) {
        const size_t width = source.element == longType ? 2 : 1;
        require(source.slots.size() % width == 0 && source.slots.size() / width <= UINT16_MAX,
                "Invalid array clone length");
        handle = vm.array(source.element, Word(source.slots.size() / width));
    } else {
        require(vm.program.instance(source.type, cloneableClass), "Object is not Cloneable");
        handle = vm.allocate(source.type);
    }
    auto &copy = vm.object(handle);
    require(copy.slots.size() == source.slots.size(), "Invalid clone layout");
    copy.slots = source.slots;
    return handle;
}

Result objectNative(VM &vm, Word index, Args args) {
    if (index == 155) return forName(vm, stringText(vm, args[0]));
    if (index == 156 || index == 157) {
        const auto &cls = instance(vm, args[0], classClass);
        const Word type = cls.auxiliary;
        require(type < vm.program.classes.size(), "Invalid Class object");
        const auto &target = vm.program.classes[type];
        if (index == 157) {
            if (!cls.text.empty()) return vm.string(cls.text);
            if (target.name.empty() && type == vm.program.entry) return vm.string(vm.program.title);
            return vm.string(target.name);
        }
        require(!cls.text.starts_with('[') && !(target.flags & 0x600),
                "Cannot instantiate this Class");
        // Class.newInstance allocates only. Guest constructors are separate.
        return vm.allocate(type);
    }
    const auto &receiver = vm.object(args[0]);
    switch (index) {
    case 151: return classOf(vm, receiver);
    case 152: return args[0];
    case 153: return cloneObject(vm, receiver);
    case 154:
        require(std::int32_t(args[2]) >= 0, "Negative wait duration");
        return {};
    default: throw Error("Unknown Object native");
    }
}

Word parseDecimal(std::string_view text) {
    while (text.starts_with(' ')) text.remove_prefix(1);
    const bool negative = text.starts_with('-');
    if (negative) text.remove_prefix(1);
    if (text.empty() || text.front() < '0' || text.front() > '9') return Word(-1);
    Word value = 0;
    for (char ch : text) {
        if (ch < '0' || ch > '9') break;
        value = value * 10 + Word(ch - '0');
    }
    return negative ? 0u - value : value;
}
} // namespace

Result VM::language(Word index, Args args) {
    checkArguments(index, args);
    if (index <= 122) return mathNative(*this, index, args);
    if (index >= 151 && index <= 157) return objectNative(*this, index, args);
    if (index >= 158 && index <= 165) return stringNative(*this, index, args);
    if (index >= 166 && index <= 174) return bufferNative(*this, index, args);
    if (index >= 178) instance(*this, args[0], index == 184 ? propertyClass : catalogClass);
    switch (index) {
    case 147:
        characters(*this, args[0], charType);
        return {};
    case 148: case 149: case 150: return {}; // Debug has no host log or input.
    case 175: return {}; // The VM collects after the current event.
    case 176:
        require(args[1] <= characters(*this, args[0], byteType).size(),
                "Invalid temporary class length");
        return 0;
    case 177: return state.now;
    case 178: case 179: return 0; // No catalog or external launcher.
    case 180: return u32(state.eeprom, 0) == 0 && u32(state.eeprom, 0x1e) != 0;
    case 181: case 182: case 184: return {};
    case 183: return parseDecimal(stringText(*this, args[1]));
    default: throw Error("Unknown language native");
    }
}
} // namespace exn
