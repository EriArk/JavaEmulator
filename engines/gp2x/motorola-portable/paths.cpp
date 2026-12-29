// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"

namespace gph {
static bool samePath(Name left, Name right) {
    if (left.size()!=right.size()) return false;
    auto fold=[](char c) { return c>='A' && c<='Z' ? c+32 : int(c); };
    for (size_t i=0;i<left.size();++i) if (fold(left[i])!=fold(right[i])) return false;
    return true;
}

static bool directoryExists(const Guest &g, const std::string &dir) {
    auto prefix=dir+"/";
    auto it=g.directory.lower_bound(prefix);
    return it!=g.directory.end() && starts(it->first,prefix);
}

void Guest::initHandset() {
    const auto &exe=paths[1];
    auto cut=exe.rfind('/')+1;
    home=exe.substr(0,cut);
    std::string cwd=home;
    if (model==Ezx) {
        auto stem=exe.substr(cut);
        if (stem.size()>4 && stem.compare(stem.size()-4,4,".ezx")==0) stem.resize(stem.size()-4);
        auto dir="games/data/"+stem;
        if (directoryExists(*this,dir)) cwd=dir+"/";
    }
    dataDir=home+(directoryExists(*this,home+".data") ? ".data" : "data");
    auto absolute=[](std::string prefix) {
        if (!prefix.empty()) prefix.pop_back();
        return prefix.empty() ? "/game" : "/game/"+prefix;
    };
    copyString(Home,absolute(home),2048);
    copyString(Cwd,absolute(cwd),2048);
    copyString(DataDir,"/game/"+dataDir,2048);
}

// Map virtual paths to normalized package members. Resolve the stored
// spelling on a MAGX FAT card, but reject ambiguous case-only matches.
std::string Guest::resolve(Name name) const {
    if (name=="/proc/self/exe") return paths[1];
    if (name.empty() || name.size()>4096) return {};
    std::string root;
    if (starts(name,"/game/")) name.remove_prefix(6);
    else if (model==Ezx && starts(name,"/mmc/mmca1/games/")) name.remove_prefix(11);
    else if (name.front()=='/') {
        if (model!=Magx) return {};
        bool mapped=false;
        for (Name path:{"/mmc/mmca1/games/","/ezxlocal/download/mystuff/games/",
                        "/mmc/mmca1/mpkgbox/","/mmc/mmca1/.Programs/","/mmc/mmca1/.Games/"}) {
            if (!starts(name,path)) continue;
            name.remove_prefix(path.size());
            if (path!="/mmc/mmca1/games/" && path!="/ezxlocal/download/mystuff/games/") {
                size_t slash=name.find('/');
                if (slash==Name::npos || !samePath(name.substr(0,slash),Name(paths[1]).substr(home.size())))
                    return {};
                name.remove_prefix(slash+1);
            }
            root=home;
            mapped=true;
            break;
        }
        if (!mapped) return {};
    } else {
        const char *cwd=reinterpret_cast<const char*>(ram.get()+Cwd);
        const char *end=static_cast<const char*>(std::memchr(cwd,0,2048));
        if (!end) return {};
        Name prefix(cwd,size_t(end-cwd));
        if (prefix!="/game") {
            if (!starts(prefix,"/game/")) return {};
            root=std::string(prefix.substr(6))+"/";
        }
    }
    while (starts(name,"./")) name.remove_prefix(2);
    if (name.empty()) return {};
    std::string candidate=root+std::string(name);
    if (!pathOk(candidate)) return {};
    if (model==Ezx || lookup(candidate)) return candidate;
    std::string match;
    auto accept=[&](const std::string &path) {
        if (!samePath(candidate,path)) return true;
        if (!match.empty() && match!=path) return false;
        match=path;
        return true;
    };
    for (auto &change:changes) if (!accept(change.first)) return {};
    for (auto &item:directory) if (!accept(item.first)) return {};
    return match.empty() ? candidate : match;
}

U Guest::fileIndex(Name name) const {
    return lookup(resolve(name));
}
}
