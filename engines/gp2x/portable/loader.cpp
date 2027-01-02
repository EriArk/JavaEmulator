// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
#include <zlib.h>

namespace gph {
// Import names can reach the Android error dialog. Accept only the
// printable single-byte names used by the ARM system libraries.
bool symbolOk(Name name) {
    return !name.empty() && name.size() <= 255 &&
        std::all_of(name.begin(),name.end(),[](unsigned char ch) { return ch >= 33 && ch < 127; });
}

// The frontend resolves a launcher into an ARM executable and regular
// members. No archive name is ever passed to a host filesystem operation.
bool pathOk(Name name) {
    if (name.empty() || name.size() > 1024 || name.find('\\') != name.npos) return false;
    for (unsigned char ch : name) if (ch < 32 || ch == 127) return false;
    for (;;) {
        auto slash = name.find('/');
        auto component = name.substr(0, slash);
        if (component.empty() || component == "." || component == "..") return false;
        if (slash == name.npos) return true;
        name.remove_prefix(slash + 1);
    }
}

bool Guest::load(const char *path) {
    pack.reset(std::fopen(path, "rb"));
    if (!pack) return false;
    FILE *in = pack.get();
    auto take = [&](void *out, U n) {
        if (std::fread(out, 1, n, in) != n) return false;
        identity = crc32(identity, static_cast<uint8_t*>(out), n);
        return true;
    };
    U header[3];
    if (!take(header, sizeof(header)) || header[0] != 0x31485047 ||
            header[1] < F100 || header[1] > Caanoo || !header[2] || header[2] > MaxFiles) return false;
    model = header[1];
    paths.emplace_back();
    std::array<uint8_t, 32768> buffer{};
    uint64_t total = 0;
    for (U id = 1; id <= header[2]; ++id) {
        U meta[2];
        if (!take(meta, sizeof(meta)) || !meta[0] || meta[0] > 1024 ||
                (total += meta[1]) > 256u * 1024 * 1024 || (id == 1 && meta[1] > 16u * 1024 * 1024)) return false;
        std::string name(meta[0], 0);
        if (!take(name.data(), meta[0]) || !pathOk(name)) return false;
        long offset = std::ftell(in);
        if (offset < 0 || !directory.emplace(name, Member{id, U(offset), meta[1]}).second) return false;
        paths.emplace_back(std::move(name));
        for (U left = meta[1]; left;) {
            U n = std::min<U>(left, buffer.size());
            if (!take(buffer.data(), n)) return false;
            left -= n;
        }
    }
    if (std::fgetc(in) != EOF || std::ferror(in)) return false;
    ram.reset(static_cast<uint8_t *>(std::calloc(RamEnd,1)));
    if (!ram) return false;
    return executable(content(1));
}

U Guest::fileIndex(Name name) const {
    if (name == "/proc/self/exe") return 1;
    while (starts(name, "./")) name.remove_prefix(2);
    if (!pathOk(name)) return 0;
    for (U i=0; i<changes.size(); ++i)
        if (changes[i].first == name) return MaxFiles + 1 + i;
    auto found = directory.find(name);
    return found == directory.end() ? 0 : found->second.index;
}
Bytes Guest::content(U index) {
    if (index > MaxFiles && index-MaxFiles-1 < changes.size()) return changes[index-MaxFiles-1].second;
    if (!index || index >= paths.size()) return {};
    const Member &file = directory.at(paths[index]);
    if (file.bytes > (32u << 20)) return {};
    Bytes out(file.bytes);
    if (std::fseek(pack.get(), file.offset, SEEK_SET) ||
            std::fread(out.data(), 1, out.size(), pack.get()) != out.size()) fail("Could not read game asset");
    return out;
}

// ELF32 little-endian ARM. Use program headers so stripped releases and
// binaries with no section table follow the same loading path.
bool Guest::executable(const Bytes &data) {
    if (data.size() < 52 || std::memcmp(data.data(), "\177ELF\1\1\1", 7)) return false;
    auto get = [&](U offset, U n = 4) { return little(data.data() + offset, n); };
    U type = get(16, 2), ph = get(28), count = get(44, 2);
    if ((type != 2 && type != 3) || get(18, 2) != 40 || get(20) != 1 || get(42, 2) != 32 ||
            count == 0 || count > 128 || uint64_t(ph) + count * 32 > data.size()) return false;
    const U bias = type == 3 ? 0x10000 : 0;
    U dynamic = 0, dynSize = 0, headers = 0, end = 0;
    if (get(24) >= Gate - bias) return false;
    U entry = get(24) + bias;
    bool code = false;
    for (U i = 0; i < count; ++i) {
        U p = ph + i * 32;
        U kind = get(p);
        if (kind != 1 && kind != 2) continue;
        U off = get(p + 4), va = get(p + 8), size = get(p + 16), len = get(p + 20);
        if (size > len || uint64_t(off) + size > data.size() || uint64_t(va) + bias + len > Gate) return false;
        va += bias;
        if (!len) continue;
        if (!valid(va, len)) return false;
        if (kind == 2) { dynamic = va; dynSize = size; continue; }
        if (off == 0 && size >= 52) base = va;
        if (off <= ph && ph + 32 * count <= off + size) headers = va + ph - off;
        if ((get(p + 24) & 1) && entry >= va && entry < va + size) code = true;
        std::memcpy(at(va), data.data() + off, size);
        std::memset(at(va + size), 0, len - size);
        end = std::max(end, va + len);
    }
    if (!code || end >= 24u << 20) return false;
    s.brk = (end + 4095) & ~4095u;
    s.heap = std::max(4u << 20, s.brk);
    s.limit = 32u << 20;
    s.mapping = s.limit;
    s.ceiling = Gate;
    s.random = 1;
    s.tasks[0].active=1;
    s.dspRate=22050;
    s.dspChannels=2;
    s.dspFormat=16;
    s.fragment=4096;
    imports.emplace_back("exit");
    write(BiosExit, 0xef000000 | Service);
    write(BiosExit + 4, 0xe12fff1e);
    if (dynamic && !relocate(dynamic, dynSize, bias)) return false;
    initStack(entry, headers, count);
    return !stopped;
}

bool Guest::relocate(U dynamic, U length, U bias) {
    if (length > 65536 || !valid(dynamic, length)) return false;
    U strings = 0, symbols = 0, strsz = 0, rel = 0, bytes = 0, plt = 0, pltsz = 0;
    for (U p = dynamic; p + 8 <= dynamic + length; p += 8) {
        U tag = read(p), value = read(p + 4);
        if (!tag) break;
        switch (tag) {
        case 2: pltsz = value; break;
        case 5: strings = value + bias; break;
        case 6: symbols = value + bias; break;
        case 10: strsz = value; break;
        case 11: if (value != 16) return false; break;
        case 17: rel = value + bias; break;
        case 18: bytes = value; break;
        case 19: if (value != 8) return false; break;
        case 20: if (value != 17) return false; break;
        case 23: plt = value + bias; break;
        }
    }
    auto patch = [&](U address, U size) {
        if (!size) return true;
        if (size % 8 || size > 1024u * 1024 || !valid(address, size)) return false;
        for (U p = address; p < address + size; p += 8) {
            U target = read(p) + bias, info = read(p + 4), kind = info & 255, sym = info >> 8;
            if (!kind) continue;
            if (!valid(target, 4) || target >= Gate) return false;
            if (kind == 23 && !sym) { write(target, read(target) + bias); continue; }
            if (kind != 20 && kind != 21 && kind != 22 && kind != 2) return false;
            U slot = symbols + 16 * sym;
            if (!valid(slot, 16) || !valid(strings, strsz)) return false;
            U offset = read(slot);
            if (offset >= strsz) return false;
            U value = read(slot + 4) + bias;
            if (kind == 20) {
                // Old GP2X glibc ports copy the three FILE* objects into .bss.
                // The guest stdio ABI uses descriptor numbers, never host pointers.
                if (!sym || value != target || (target & 3) || read(slot + 8) != 4 ||
                        (read(slot + 12, 1) & 15) != 1 || !read(slot + 14, 2)) return false;
                auto name = stringAt(strings + offset, std::min<U>(strsz - offset, 256));
                if (name == "stdin") write(target, 0);
                else if (name == "stdout") write(target, 1);
                else if (name == "stderr") write(target, 2);
                else return false;
                continue;
            }
            if (!read(slot + 14, 2)) {
                auto name = stringAt(strings + offset, std::min<U>(strsz - offset, 256));
                if (!symbolOk(name) || imports.size() >= MaxSymbols) return false;
                if ((read(slot + 12, 1) >> 4) == 2 && kind != 22) value = 0;
                else {
                    U index = imports.size();
                    value = Gate + index * 8;
                    imports.emplace_back(std::move(name));
                    write(value, 0xef000000 | (Service + index));
                    write(value + 4, 0xe12fff1e);
                }
            }
            write(target, value + (kind == 2 ? read(target) : 0));
        }
        return !stopped;
    };
    return patch(rel, bytes) && patch(plt, pltsz);
}

// Some ARM executables map a second ELF at their own base and request a
// system interpreter. Link that mapped image against the same service table.
// No host dynamic loader or file outside the game archive is accessible.
bool Guest::enterDynamic() {
    if (!base || imports.size() != 1 || !valid(base,52) || std::memcmp(at(base), "\177ELF\1\1\1",7) ||
            read(base + 16,2) != 2 || read(base + 18,2) != 40 || read(base + 42,2) != 32) return false;
    U count = read(base+44,2), offset = read(base+28), entry = read(base+24);
    if (!valid(entry,4) || !count || count > 128 || offset > 65536 || !valid(base+offset,count*32)) return false;
    U dynamic = 0, size = 0;
    bool executable = false;
    for (U i=0; i<count; ++i) {
        U ph = base + offset + i*32;
        U type = read(ph), start = read(ph+8), len = read(ph+20);
        if (type == 2) { dynamic = start; size = read(ph+16); }
        if (type == 1 && valid(start,len) && (read(ph+24)&1) && entry >= start && entry < start+len)
            executable = true;
    }
    if (!executable || !dynamic || !size || !relocate(dynamic,size,0)) return false;
    arm_registers()[13] = Stack-2304;
    arm_registers()[14] = BiosExit;
    arm_jump(entry);
    return true;
}

void Guest::initStack(U entry, U headers, U count) {
    U filename = Stack - 2048;
    copyString(filename, paths[1], 1025);
    U sp = filename - 256;
    U words[] = {1, filename, 0, 0, 3, headers, 4, 32, 5, count, 6, 4096, 9, entry,
                 11, 1000, 12, 1000, 13, 1000, 14, 1000, 31, filename, 0, 0};
    std::memcpy(at(sp), words, sizeof(words));
    arm_begin(ArmBus{[](U a, unsigned n){return guest->read(a,n);},
                     [](U a, U v, unsigned n){guest->write(a,v,n);},
                     [](U id, U *r) {
        U gate = id - Service;
        if (gate==ThreadReturn && r[15]==Gate+8*gate+4 && guest->s.current &&
                guest->read(ThreadHandles+4*guest->s.current)) {
            guest->write(guest->read(ThreadHandles+4*guest->s.current),r[0]);
            guest->s.tasks[guest->s.current].active=0;
            arm_suspend();
        } else if (gate==MaxSymbols+1 && r[15]==Gate+8*gate+4 &&
                guest->s.tasks[guest->s.current].interruptedPc) {
            guest->s.tasks[guest->s.current].returning=1;
            arm_suspend();
        } else if (gate == MaxSymbols && guest->inCallback && r[15]==Gate+8*gate+4) {
            guest->inCallback=false;
            arm_suspend();
        } else if (gate < guest->imports.size() && r[15] == Gate + 8 * gate + 4) {
            U args[12] = {r[0],r[1],r[2],r[3]};
            if (guest->valid(r[13],32)) std::memcpy(args + 4, guest->at(r[13]), 32);
            r[0] = guest->library(guest->imports[gate], args);
        } else {
            r[0] = guest->syscall(id, r);
        }
        return true;
    }}, entry, 0x10, sp);
}
}
