// SPDX-License-Identifier: GPL-3.0-only
#include "vm.h"

#include <algorithm>
#include <map>
#include <utility>

namespace exn {
namespace {
// Prelinked NEXE/4CVP layout and symbol conventions from FORMAT.md and CVP.md
// in zdiemer/exen-reloaded at 182627df7ed9d12cd9299e17e639cd520c9b05d9.
constexpr Word frameworkCount = 54, objectClass = 29, gameletClass = 14;
constexpr Word isStatic = 8, isNative = 0x100, isInterface = 0x200, isAbstract = 0x400;
constexpr Word maxGameSize = 16 * 1024 * 1024, maxClasses = 256;
constexpr Word classRefs = 0x22, fieldRefs = 0x24, methodRefs = 0x26;

Word reflectedCrc(const auto &s, Word value, Word polynomial) {
    for (unsigned char c : s) {
        value ^= c;
        for (int bit = 0; bit < 8; ++bit)
            value = (value >> 1) ^ ((value & 1) ? polynomial : 0);
    }
    return value;
}

Word crc16(std::string_view s) {
    return reflectedCrc(s, 0xffff, 0x8408);
}

Word crc32(const auto &data) {
    return ~reflectedCrc(data, 0xffffffff, 0xedb88320);
}

std::string mainName(Bytes game) {
    auto name = part(game, 0x14, 32);
    auto end = std::find(name.begin(), name.end(), 0);
    require(end != name.begin() && std::all_of(end, name.end(), [](Byte b) { return !b; }),
            "Invalid ExEn main class name");
    return {name.begin(), end};
}

void appendBlocks(Program &program, Bytes image) {
    require(image.size() <= 2 * 1024 * 1024, "ExEn code image too large");
    size_t pos = 0;
    while (pos < image.size()) {
        if (image.size() - pos <= 6) {
            require(std::all_of(image.begin() + pos, image.end(), [](Byte b) { return !b; }),
                    "Invalid ExEn class padding");
            break;
        }
        require(program.classes.size() < maxClasses, "Too many ExEn classes");
        require(u32(image, pos) == 0x50564334, "Expected 4CVP class");
        auto block = part(image, pos, u16(image, pos + 4));
        require(block.size() >= 0x28 && u16(block, 6) == 0x100 && u32(block, 8) == 0x27dd,
                "Unsupported ExEn class format");
        Word hash = u32(block, 0x0c);
        require(program.lookup(hash) == none, "Duplicate ExEn class");
        auto &c = program.classes.emplace_back();
        c.block.assign(block.begin(), block.end());
        c.flags = u16(block, 0x14);
        c.hash = hash;
        pos += (block.size() + 3) & ~size_t(3);
    }
}

// The final member ends after its ten data bytes. The next table may use
// the remaining two bytes of the twelve-byte stride for its count.
struct Table {
    Word first = 0, count = 0, end = 0;
};

Table table(Bytes block, Word header, Word stride) {
    Word offset = u16(block, header);
    if (!offset) return {};
    Word count = u16(block, offset);
    Word first = (offset + 5) & ~3u;
    Word end = first + stride * count - (stride == 12 ? 2 : 0);
    require(!(offset & 1) && count && end <= block.size(), "Invalid ExEn class table");
    return {first, count, end};
}

// Keep known structures disjoint even when their individual bounds are valid.
// Only the bytecode header and first instruction have a known minimum size.
struct Layout {
    Buffer used;

    void claim(Word start, Word length) {
        require(start <= used.size() && length <= used.size() - start,
                "ExEn structure outside class");
        for (Word i = start; i < start + length; ++i) {
            require(!used[i], "Overlapping ExEn class structures");
            used[i] = 1;
        }
    }

    Table records(Bytes block, Word header, Word stride) {
        Table t = table(block, header, stride);
        if (t.count) {
            Word start = u16(block, header);
            claim(start, t.end - start);
        }
        return t;
    }
};

void readFields(Program &program, Word owner, Layout &layout) {
    auto &c = program.classes[owner];
    Bytes b = c.block;
    auto t = layout.records(b, 0x1e, 12);
    require(c.slots <= 8192 && c.statics <= 8192, "Too many ExEn field slots");
    Buffer used(c.slots + c.statics);
    for (Word i = 0; i < t.count; ++i) {
        Word p = t.first + i * 12;
        Field f{owner, p, u32(b, p), u16(b, p + 4), u16(b, p + 6), u16(b, p + 8)};
        switch (f.type & 0xff) {
        case 0x15: case 0x50: case 0x55: case 0x59: case 0x6e: case 0x90: case 0x99:
            break;
        case 0xd5: case 0xd0:
            require((f.type == 0xd5) || (f.type > 0xff && (f.type & 0xff) == 0xd0),
                    "Invalid ExEn boolean field");
            break;
        default: throw Error("Unsupported ExEn field type");
        }
        Word words = f.type == 0x6e ? 2 : 1;
        bool shared = f.flags & isStatic;
        require(f.slot + words <= (shared ? c.statics : c.slots), "Invalid ExEn field slot");
        Word start = (shared ? c.slots : 0) + f.slot;
        for (Word j = 0; j < words; ++j) {
            require(!used[start + j], "Overlapping ExEn fields");
            used[start + j] = 1;
        }
        c.fields.push_back(f);
    }
}

void checkCode(const Program &program, const Method &m, Layout &layout) {
    Bytes b = program.classes[m.owner].block;
    if (m.flags & isAbstract) {
        require(!m.code && !(m.flags & (isStatic | isNative)) &&
                (program.classes[m.owner].flags & (isAbstract | isInterface)),
                "Invalid abstract ExEn method");
        return;
    }
    require(m.code && !(m.code & 1), "Invalid ExEn method offset");
    if (m.flags & isNative) {
        require(m.owner < frameworkCount && u32(b, m.code) < 185, "Unsupported ExEn native");
        layout.claim(m.code, 4);
        return;
    }
    layout.claim(m.code, 7);
    require(u16(b, m.code + 2) >= m.args + !(m.flags & isStatic), "Too few ExEn locals");
    Word handlers = u16(b, m.code + 4);
    if (!handlers) return;
    Word count = u16(b, handlers);
    layout.claim(handlers, 2 + 8 * count);
    for (Word i = 0; i < count; ++i) {
        Word p = handlers + 2 + 8 * i;
        Word start = u16(b, p), end = u16(b, p + 2), target = u16(b, p + 4);
        require(start >= m.code + 6 && start <= end && end < b.size() &&
                target >= m.code + 6 && target < b.size(), "Invalid ExEn handler");
        Word ref = u16(b, p + 6);
        if (ref) program.resolve(m.owner, ref);
    }
}

void readMethods(Program &program, Word owner, Layout &layout) {
    auto &c = program.classes[owner];
    Bytes b = c.block;
    auto t = layout.records(b, 0x20, 12);
    Word init = 0, clinit = 0;
    for (Word i = 0; i < t.count; ++i) {
        Word p = t.first + i * 12;
        Method m{owner, p, u32(b, p), u16(b, p + 4), u16(b, p + 6), u16(b, p + 8)};
        checkCode(program, m, layout);
        if (m.hash == memberHash("<init>", "()V")) {
            require(!m.args && !(m.flags & (isStatic | isAbstract)), "Invalid ExEn constructor");
            init = p;
        } else if (m.hash == memberHash("<clinit>", "()V")) {
            require(!m.args && (m.flags & isStatic), "Invalid ExEn class initializer");
            clinit = p;
        }
        c.methods.push_back(m);
    }
    require(c.init == init && c.clinit == clinit, "Invalid ExEn initializer offset");
}

void readClass(Program &program, Word owner) {
    auto &c = program.classes[owner];
    Bytes b = c.block;
    Layout layout{Buffer(b.size())};
    bool interface = c.flags & isInterface;
    layout.claim(0, interface ? 0x28 : 0x2e);
    Word name = u16(b, 0x16);
    if (name) {
        Word length = u16(b, name);
        layout.claim(name, 2 + length);
        auto text = part(b, name + 2, length);
        c.name.assign(text.begin(), text.end());
        require(length && classHash(c.name) == c.hash, "Invalid ExEn class name");
    } else {
        require(owner >= frameworkCount, "Missing ExEn framework class name");
    }

    auto refs = layout.records(b, classRefs, 4);
    for (Word i = 0; i < refs.count; ++i)
        require(u32(b, refs.first + 4 * i) < program.classes.size(), "Unlinked ExEn class");

    c.statics = u16(b, 0x18);
    c.clinit = u16(b, 0x1a);
    if (!interface) {
        Word parent = u16(b, 0x28);
        require((parent == 0) == (owner == objectClass), "Invalid ExEn superclass");
        if (parent) {
            c.parent = program.resolve(owner, parent);
            require(!(program.classes[c.parent].flags & (isInterface | 0x10)),
                    "Invalid ExEn superclass type");
        }
        c.slots = u16(b, 0x2a);
        c.init = u16(b, 0x2c);
    }

    Word list = u16(b, 0x1c);
    if (list) {
        Word count = u16(b, list);
        require(count && count <= program.classes.size(), "Invalid ExEn interface count");
        layout.claim(list, 2 + 2 * count);
        std::array<bool, maxClasses> seen{};
        for (Word i = 0; i < count; ++i) {
            Word id = program.resolve(owner, u16(b, list + 2 + 2 * i));
            require(!seen[id] && (program.classes[id].flags & isInterface),
                    "Invalid ExEn interface");
            seen[id] = true;
            c.interfaces.push_back(id);
        }
    }
    layout.records(b, fieldRefs, 8);
    layout.records(b, methodRefs, 8);
    readFields(program, owner, layout);
    readMethods(program, owner, layout);
}

void checkHierarchy(const Program &program, Word id, Buffer &state) {
    if (state[id] == 2) return;
    require(!state[id], "Cyclic ExEn class hierarchy");
    state[id] = 1;
    const auto &c = program.classes[id];
    if (c.parent != none) checkHierarchy(program, c.parent, state);
    for (Word base : c.interfaces) checkHierarchy(program, base, state);
    state[id] = 2;
}

void checkLinks(const Program &program) {
    // Index once during verification so repeated references cannot force
    // a full scan of the target's member table for every record.
    using Index = std::map<std::pair<Word, Word>, Word>;
    Index fields, methods;
    for (const auto &c : program.classes) {
        for (const auto &f : c.fields)
            require(fields.emplace(std::pair{f.owner, f.hash}, f.type).second,
                    "Duplicate ExEn field");
        for (const auto &m : c.methods)
            require(methods.emplace(std::pair{m.owner, m.hash}, m.args).second,
                    "Duplicate ExEn method");
    }
    Buffer state(program.classes.size());
    for (Word id = 0; id < program.classes.size(); ++id) {
        checkHierarchy(program, id, state);
        Bytes b = program.classes[id].block;
        for (Word header : {fieldRefs, methodRefs}) {
            const auto &index = header == fieldRefs ? fields : methods;
            auto t = table(b, header, 8);
            for (Word i = 0; i < t.count; ++i) {
                Word p = t.first + 8 * i;
                Word target = program.resolve(id, u16(b, p + 6));
                auto entry = index.find({target, u32(b, p)});
                require(entry != index.end() && entry->second == u16(b, p + 4),
                        "Invalid ExEn member reference");
            }
        }
    }
}

template<class T>
const T &inherited(const Program &program, Word type, Word hash, std::vector<T> Class::*members) {
    for (size_t i = 0; i < program.classes.size() && type != none; ++i) {
        require(type < program.classes.size(), "Invalid ExEn member class");
        const auto &c = program.classes[type];
        for (const auto &member : c.*members)
            if (member.hash == hash) return member;
        type = c.parent;
    }
    throw Error("Missing ExEn member");
}

template<class T>
const T &local(const std::vector<T> &members, Word offset) {
    auto it = std::lower_bound(members.begin(), members.end(), offset,
                               [](const T &m, Word key) { return m.offset < key; });
    require(it != members.end() && it->offset == offset, "Invalid ExEn member offset");
    return *it;
}
} // namespace

Word classHash(std::string_view dotted) {
    return crc32(dotted);
}

Word memberHash(std::string_view name, std::string_view descriptor) {
    return (crc16(descriptor) << 16) | crc16(name);
}

std::vector<Resource> directory(Bytes game) {
    require(game.size() <= maxGameSize && u32(game, 0) == 0x4558454e, "Invalid NEXE game");
    Word count = u32(game, 0x34);
    require(count <= 65535, "Too many ExEn resources");
    Word tags = 0x3c + 4 * count;
    auto types = part(game, tags, count);
    Word start = u32(game, 0x38);
    require(start >= tags + count && start <= maxGameSize, "Invalid ExEn directory");
    std::vector<Resource> out;
    // The icon reader can receive just a prefix. Validate every directory
    // entry, but expose only complete resources with their original indices.
    for (Word i = 0; i < count; ++i) {
        Word end = u32(game, 0x3c + 4 * i);
        require(start <= end && end <= maxGameSize, "Invalid ExEn resource offsets");
        if (end <= game.size()) out.push_back({start, end, types[i]});
        start = end;
    }
    return out;
}

void Program::load(Buffer exn, Buffer simulator) {
    Program next;
    next.resources = directory(exn);
    Word count = u32(exn, 0x34);
    Word code = u32(exn, 0x38 + 4 * count);
    require(code < exn.size() && !(code & 3), "Invalid ExEn code offset");
    next.title = mainName(exn);
    require(simulator.size() == 405504 && crc32(simulator) == 0x1911357b,
            "Unsupported ExEn simulator");
    appendBlocks(next, part(simulator, 0x494f0, 0xaf8c));
    require(next.classes.size() == frameworkCount, "Incomplete ExEn framework");
    appendBlocks(next, Bytes(exn).subspan(code));
    for (Word i = 0; i < next.classes.size(); ++i) readClass(next, i);
    checkLinks(next);
    next.entry = next.lookup(classHash(next.title));
    require(next.entry != none && next.entry >= frameworkCount &&
            next.instance(next.entry, gameletClass), "Missing ExEn gamelet");
    auto &main = next.classes[next.entry];
    require(main.init && !(main.flags & (isInterface | isAbstract)) &&
            (main.name.empty() || main.name == next.title), "Invalid ExEn gamelet");
    main.name = next.title;
    next.game = std::move(exn);
    next.system = std::move(simulator);
    *this = std::move(next);
}

Bytes Program::resource(Word index) const {
    require(index < resources.size(), "Invalid ExEn resource index");
    const auto &r = resources[index];
    return part(game, r.start, r.end - r.start);
}

Word Program::resolve(Word owner, Word offset) const {
    require(owner < classes.size(), "Invalid ExEn class");
    Bytes b = classes[owner].block;
    auto refs = table(b, classRefs, 4);
    require(offset >= refs.first && offset < refs.end && !(offset & 3),
            "Invalid ExEn class reference");
    Word target = u32(b, offset);
    require(target < classes.size(), "Unknown ExEn class");
    return target;
}

Word Program::lookup(Word hash) const {
    for (Word i = 0; i < classes.size(); ++i)
        if (classes[i].hash == hash) return i;
    return none;
}

bool Program::instance(Word type, Word base) const {
    require(classes.size() <= maxClasses && type < classes.size() && base < classes.size(),
            "Invalid ExEn instance type");
    if (base == objectClass || type == base) return true;
    std::array<bool, maxClasses> seen{};
    std::array<Word, maxClasses> work;
    size_t count = 0;
    auto visit = [&](Word id) {
        require(id < classes.size(), "Invalid ExEn ancestor");
        if (!seen[id]) {
            work[count++] = id;
            seen[id] = true;
        }
    };
    visit(type);
    while (count) {
        Word id = work[--count];
        if (id == base) return true;
        const auto &c = classes[id];
        if (c.parent != none) visit(c.parent);
        for (Word iface : c.interfaces) visit(iface);
    }
    return false;
}

const Method &Program::method(Word type, Word hash) const {
    return inherited(*this, type, hash, &Class::methods);
}

const Field &Program::field(Word type, Word hash) const {
    return inherited(*this, type, hash, &Class::fields);
}

const Method &Program::localMethod(Word type, Word offset) const {
    require(type < classes.size(), "Invalid ExEn method class");
    return local(classes[type].methods, offset);
}

const Field &Program::localField(Word type, Word offset) const {
    require(type < classes.size(), "Invalid ExEn field class");
    return local(classes[type].fields, offset);
}
} // namespace exn
