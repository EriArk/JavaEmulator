// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"

namespace gph {
// Programs with an inlined SDL image loader call RWops function pointers
// directly. These addresses point to the same ARM traps as dynamic imports.
static U callback(Guest &g,Name name) {
    auto it=std::find(g.imports.begin(),g.imports.end(),name);
    U index=U(it-g.imports.begin());
    if (it==g.imports.end()) {
        if (index>=MaxSymbols) { g.fail("Too many Motorola imports"); return 0; }
        g.imports.emplace_back(name);
        g.write(Gate+index*8,0xef000000|(Service+index));
        g.write(Gate+index*8+4,0xe12fff1e);
    }
    return Gate+index*8;
}

bool rwCall(Guest &g, Name name, const U *a, U &out) {
    if (name=="SDL_RWFromFile") {
        auto mode=g.stringAt(a[1]);
        if (mode.empty() || mode[0]!='r') return true;
        U member=g.fileIndex(g.stringAt(a[0]));
        if (!member) return true;
        U stream=g.alloc(32);
        if (!stream) return true;
        g.write(stream,callback(g,"SDL_RWseek"));
        g.write(stream+4,callback(g,"SDL_RWread"));
        g.write(stream+8,callback(g,"SDL_RWwrite"));
        g.write(stream+12,callback(g,"SDL_FreeRW"));
        g.write(stream+16,0x31574f52);
        g.write(stream+20,member);
        out=stream;
        return true;
    }
    if (name!="SDL_RWseek" && name!="SDL_RWread" && name!="SDL_RWwrite") return false;
    if (!g.valid(a[0],32) || g.read(a[0]+16)!=0x31574f52) return true;
    U member=g.read(a[0]+20), cursor=g.read(a[0]+24);
    U size=g.fileSize(member);
    if (name=="SDL_RWseek") {
        int64_t pos=int64_t(int32_t(a[1]))+(a[2]==1 ? cursor : a[2]==2 ? size : 0);
        if (pos<0 || pos>size || a[2]>2) out=~0u;
        else g.write(a[0]+24,out=U(pos));
    } else if (name=="SDL_RWread" && cursor<size && a[2]) {
        U n=std::min(a[3],(size-cursor)/a[2]);
        auto data=g.content(member);
        if (n && data.size()==size && g.valid(a[1],n*a[2])) {
            std::memcpy(g.at(a[1]),data.data()+cursor,n*a[2]);
            g.write(a[0]+24,cursor+n*a[2]);
            out=n;
        }
    }
    return true;
}
}
