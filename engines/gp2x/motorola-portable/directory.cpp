// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"

namespace gph {
// Use ARM dirent records and guest memory for cursors. No host directory
// is ever enumerated. Empty directories last until restart or checkpoint.
static constexpr U Dirs=Handset+8192, Count=32, Slot=1028, Entry=268;
static std::map<std::string,U> children(Guest &g,const std::string &path,bool &exists) {
    std::map<std::string,U> result;
    std::string prefix=path+"/";
    auto add=[&](Name item,bool dir) {
        if (!starts(item,prefix)) return;
        item.remove_prefix(prefix.size());
        auto slash=item.find('/');
        auto name=item.substr(0,slash);
        if (!name.empty() && name.size()<=255) result[std::string(name)]=dir || slash!=item.npos ? 4 : 8;
    };
    for (auto it=g.directory.lower_bound(prefix);it!=g.directory.end() && starts(it->first,prefix);++it)
        add(it->first,false);
    for (auto &item:g.changes) add(item.first,false);
    for (U i=0;i<Count;++i) {
        auto dir=g.stringAt(Dirs+i*Slot,Slot);
        if (dir==path) exists=true;
        add(dir,true);
    }
    exists=exists || !result.empty();
    return result;
}

bool directoryCall(Guest &g,Name name,const U *a,U &out) {
    if (name=="closedir") { g.release(a[0]); return true; }
    if (name=="readdir") {
        if (!g.valid(a[0],8)) return true;
        U index=g.read(a[0]), count=g.read(a[0]+4);
        if (index<count && count<=MaxFiles+MaxSaves+Count && g.valid(a[0],8+count*Entry)) {
            out=a[0]+8+index*Entry;
            g.write(a[0],index+1);
        }
        return true;
    }
    if (name!="opendir" && name!="mkdir" && name!="__xstat" && name!="chdir") return false;
    auto raw=g.stringAt(a[name=="__xstat" ? 1 : 0]);
    while (!raw.empty() && raw.back()=='/') raw.pop_back();
    if (raw==".") raw=g.stringAt(Cwd,2048);
    auto path=g.resolve(raw);
    auto error=[&](U number) { g.write(Errno,number); out=name=="opendir" ? 0 : ~0u; return true; };
    if (path.empty()) return error(2);
    U id=g.lookup(path);
    bool exists=false;
    auto items=children(g,path,exists);
    if (name=="mkdir") {
        if (id || exists) return error(17);
        for (U i=0;i<Count;++i) if (!g.read(Dirs+i*Slot,1)) {
            g.copyString(Dirs+i*Slot,path,Slot);
            return true;
        }
        return error(28);
    }
    if (name=="__xstat") {
        if (!id && !exists) return error(2);
        if (!g.valid(a[2],64)) return error(14);
        std::memset(g.at(a[2]),0,64);
        g.write(a[2]+8,id ? 0100644 : 0040755,2);
        g.write(a[2]+20,g.fileSize(id));
        return true;
    }
    if (!exists) return error(id ? 20 : 2);
    if (name=="chdir") {
        g.copyString(Cwd,"/game/"+path,2048);
        return true;
    }
    out=g.alloc(8+Entry*items.size());
    if (!out) return error(12);
    g.write(out+4,items.size());
    U index=0;
    for (const auto &item:items) {
        U slot=out+8+Entry*index++;
        g.write(slot,index);
        g.write(slot+4,index*Entry);
        g.write(slot+8,Entry,2);
        g.write(slot+10,item.second,1);
        g.copyString(slot+11,item.first,256);
    }
    return true;
}
}
