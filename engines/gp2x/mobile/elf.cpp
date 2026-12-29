// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"

namespace nokia {
namespace {
struct Loader {
    Guest &g;
    U bias, end = 0;
    std::vector<Block> load, writable;
    static bool contains(const std::vector<Block> &blocks, U addr, U size) {
        for (auto &b : blocks)
            if (addr >= b.address && size <= b.bytes && addr - b.address <= b.bytes - size)
                return true;
        return false;
    }

    bool relocate(U dynamic,U length) {
        if (!length || length > 65536 || length % 8 || !contains(load,dynamic,length)) return false;
        U strings=0, symbols=0, strsz=0, rel=0, bytes=0, plt=0, pltsz=0;
        bool last = false;
        for (U p = dynamic; p < dynamic + length; p += 8) {
            U tag = g.read(p), value = g.read(p+4);
            if (!tag) { last = true; break; }
            switch (tag) {
                case 2: pltsz = value; break;
                case 5: strings = value+bias; break;
                case 6: symbols = value+bias; break;
                case 10: strsz = value; break;
                case 11: if (value != 16) return false; break;
                case 17: rel = value+bias; break;
                case 18: bytes = value; break;
                case 19: if (value != 8) return false; break;
                case 20: if (value != 17) return false; break;
                case 23: plt = value+bias; break;
            }
        }
        if (!last || !contains(load,strings,strsz) || !contains(load,symbols,16)) return false;
        auto patch = [&](U table,U size) {
            if (!size) return true;
            if (size % 8 || size > 65536 || !contains(load,table,size)) return false;
            for (U p = table; p < table+size; p += 8) {
                U addr=g.read(p)+bias, info=g.read(p+4), kind=info&255, id=info>>8;
                if (!kind) continue;
                if (!contains(writable,addr,4) || (addr&3)) return false;
                if (kind == 23 && !id) { g.write(addr,g.read(addr)+bias); continue; }
                U slot = symbols+16*id;
                if (!contains(load,slot,16) || g.read(slot) >= strsz) return false;
                U offset = g.read(slot);
                auto name = g.stringAt(strings+offset,std::min(256u,strsz-offset));
                if (!symbolOk(name)) return false;
                if (kind == 20) {
                    // These objects have identity only. Their stream operations
                    // use the guest ABI below. No host vtable is mapped.
                    if (name != "_ZSt4cerr" && name != "_ZSt4cout" && !starts(name,"_ZTI") &&
                            !starts(name,"_ZTV")) return false;
                    continue;
                }
                if (kind != 21 && kind != 22 && kind != 2) return false;
                U value = g.read(slot+4)+bias;
                if (!g.read(slot+14,2)) {
                    if (kind != 22 && (g.read(slot+12,1)>>4) == 2) value = 0;
                    else {
                        if (g.imports.size() >= MaxSymbols) return false;
                        value = Gate+8*g.imports.size();
                        g.imports.emplace_back(std::move(name));
                    }
                }
                g.write(addr,value+(kind==2 ? g.read(addr) : 0));
            }
            return true;
        };
        return patch(rel,bytes) && patch(plt,pltsz);
    }
};
}

bool image(const Bytes &elf) {
    Guest &g = *guest;
    g.error = "Expected a little-endian A32 soft-float Linux executable";
    if (elf.size() < 52 || std::memcmp(elf.data(),"\177ELF\1\1\1",7)) return false;
    auto get = [&](U p,U n=4) { return little(elf.data()+p,n); };
    U type=get(16,2), ph=get(28), count=get(44,2), flags=get(36);
    if ((type != 2 && type != 3) || get(18,2) != 40 || get(20) != 1 || (flags&0x400) ||
            get(42,2) != 32 || !count || count > 64 || uint64_t(ph)+32*count > elf.size())
        return false;
    U bias = type == 3 ? 65536u : 0;
    Loader loader{g,bias,0,{},{}};
    U dynamic = 0, length = 0;
    for (U i=0; i<count; ++i) {
        U p=ph+i*32, tag=get(p);
        if (tag != 1 && tag != 2) continue;
        U off=get(p+4), va=get(p+8), bytes=get(p+16), mem=get(p+20), permissions=get(p+24);
        if (bytes > mem || uint64_t(off)+bytes > elf.size() ||
                uint64_t(va)+bias+mem > (24u<<20)) return false;
        va += bias;
        if (!mem) continue;
        if (!g.valid(va,mem)) return false;
        if (tag == 2) {
            if (dynamic) return false;
            dynamic=va;
            length=bytes;
            continue;
        }
        for (auto &other : loader.load)
            if (va < other.address+other.bytes && va+mem > other.address) return false;
        loader.load.push_back({va,mem});
        if (permissions&1) phone.code.push_back({va,bytes});
        if (permissions&2) loader.writable.push_back({va,mem});
        std::memcpy(g.at(va),elf.data()+off,bytes);
        loader.end = std::max(loader.end,va+mem);
    }
    U entry = get(24)+bias;
    if (entry < bias || (entry&3) || !Loader::contains(phone.code,entry,4)) return false;
    g.imports.emplace_back("exit");
    if (!loader.relocate(dynamic,length)) {
        g.error = "Unsupported ARM dynamic relocation table";
        return false;
    }
    auto &s = g.s;
    s.brk=(loader.end+4095)&~4095u;
    s.heap=std::max(4u<<20,s.brk);
    s.limit=s.mapping=Gate;
    s.ceiling=Gate;
    s.dspRate=22050;
    s.dspChannels=2;
    s.dspFormat=16;
    s.fragment=4096;
    s.random=1;
    core={};
    core.r[15]=entry;
    core.r[14]=BiosExit;
    U sp=Stack-8192, str=sp+256;
    core.r[13]=sp;
    g.write(sp,phone.args.size());
    U p=sp+4;
    auto pushString = [&](Name arg) {
        g.write(p,str);
        p+=4;
        str+=g.copyString(str,arg,arg.size()+1)+1;
    };
    for (const auto &arg : phone.args) pushString(arg);
    p+=4;
    pushString("HOME=/home/user");
    pushString("USER=user");
    g.error.clear();
    return true;
}
}
