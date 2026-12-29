// SPDX-License-Identifier: GPL-3.0-only
// Selected pre-C++11 GNU ARM string, stream and node operations. The guest
// owns all persistent objects. No host pointers or C++ objects cross the ABI.
#include "phone.h"

namespace nokia {
namespace {
// Some older games construct several thousand small C++ objects before
// main. Keep fixed-size free lists in the checkpointed guest memory. This
// avoids exhausting the general allocator's block table on small strings.
constexpr U Lists=Vram+(2u<<20), Pool=Lists+4096, PoolEnd=Pool+(12u<<20);
constexpr U Live=0x4c495645;
U allocate(U n) {
    auto &g=*guest;
    if (n>8184) return g.alloc(n);
    U size=32, slot=Lists+4;
    while (size<n+8) { size*=2; slot+=4; }
    U base=g.read(slot);
    if (base) {
        if (base<Pool || base>PoolEnd-size || (base&31) || g.read(base+4)!=size) return 0;
        g.write(slot,g.read(base));
    } else {
        base=g.read(Lists);
        if (!base) base=Pool;
        if (base<Pool || base>PoolEnd-size || (base&31)) return 0;
        g.write(Lists,base+size);
    }
    g.write(base,Live);
    g.write(base+4,size);
    std::memset(g.at(base+8),0,size-8);
    return base+8;
}
void dispose(U addr) {
    auto &g=*guest;
    if (addr<Pool+8 || addr>=PoolEnd) { g.release(addr); return; }
    U base=addr-8, size=g.read(base+4);
    if ((base&31) || size<32 || size>8192 || (size&(size-1)) || g.read(base)!=Live) return;
    U slot=Lists+4+4*(__builtin_ctz(size)-5);
    g.write(base,g.read(slot));
    g.write(slot,base);
}
std::string text(U object) {
    auto &g=*guest;
    U p=g.read(object);
    if (p<12) return {};
    U len=g.read(p-12);
    if (len>TextLimit || !g.valid(p,len)) return {};
    return std::string(reinterpret_cast<char *>(g.at(p)),len);
}
U assign(U object,Name value,bool construct=false) {
    auto &g=*guest;
    if (!g.valid(object,4) || value.size()>TextLimit) {
        g.fail("Invalid guest string");
        return 0;
    }
    U base=allocate(13+value.size());
    if (!base) { g.fail("No room for guest string"); return 0; }
    g.write(base,value.size());
    g.write(base+4,value.size());
    if (!value.empty()) std::memcpy(g.at(base+12),value.data(),value.size());
    if (!construct) dispose(g.read(object)-12);
    g.write(object,base+12);
    return object;
}

U stringCall(Name n,const U *a) {
    auto &g=*guest;
    U o=a[0], arg=a[1];
    if (n=="_ZNSsC1Ev") return assign(o,{},true);
    if (n=="_ZNSsC1EPKcRKSaIcE") return assign(o,g.stringAt(arg),true);
    if (n=="_ZNSsC1ERKSs") return assign(o,text(arg),true);
    if (n=="_ZNSsD1Ev") { dispose(g.read(o)-12); g.write(o,0); return 0; }
    if (n=="_ZNSsaSERKSs") return assign(o,text(arg));
    if (n=="_ZNSsaSEPKc") return assign(o,g.stringAt(arg));
    if (n=="_ZNSs7reserveEj") return o;
    if (n=="_ZNKSs5c_strEv" || n=="_ZNKSs4dataEv" || n=="_ZNSs5beginEv" || n=="_ZNKSs5beginEv")
        return g.read(o);
    if (n=="_ZNSsixEj" || n=="_ZNKSsixEj") return g.read(o)+arg;
    if (n=="_ZNKSs6substrEjj") {
        auto s=text(arg);
        return assign(o,s.substr(std::min<size_t>(s.size(),a[2]),a[3]),true);
    }
    auto s=text(o);
    if (n=="_ZNKSs4sizeEv" || n=="_ZNKSs6lengthEv") return s.size();
    if (n=="_ZNSs3endEv" || n=="_ZNKSs3endEv") return g.read(o)+s.size();
    if (n=="_ZNKSs7compareERKSs") return s.compare(text(arg));
    if (n=="_ZNKSs7compareEPKc") return s.compare(g.stringAt(arg));
    if (n=="_ZNKSs4findEcj") return U(s.find(char(arg),a[2]));
    if (n=="_ZNKSs4findEPKcj") return U(s.find(g.stringAt(arg),a[2]));
    if (n=="_ZNSs6resizeEj") {
        if (arg>TextLimit) { g.fail("Guest string too long"); return 0; }
        s.resize(arg);
        return assign(o,s);
    }
    if (n=="_ZNSspLEc") return assign(o,s+char(arg));
    if (n=="_ZNSs6appendERKSs" || n=="_ZNSspLERKSs") return assign(o,s+text(arg));
    if (n=="_ZNSs6appendEPKc" || n=="_ZNSspLEPKc") return assign(o,s+g.stringAt(arg));
    if (n=="_ZNSs6appendEPKcj" && a[2]<=TextLimit && g.valid(arg,a[2])) {
        s.append(reinterpret_cast<char *>(g.at(arg)),a[2]);
        return assign(o,s);
    }
    g.fail("Unsupported string operation " + std::string(n));
    return 0;
}

// Store a file descriptor or a string inside the guest stream. The
// basic_ios subobject in the armel file streams is at offset 144.
constexpr U InputFile=0x494e5054, OutputFile=0x4f555450, StringStream=0x5354524d;
U fileStream(Name n,const U *a,bool input) {
    auto &g=*guest;
    U obj=a[0];
    if (n.find("C1E")!=n.npos) {
        auto key=path(g.stringAt(a[1]));
        U flags=input ? 0 : 1|64|((a[2]&1) ? 1024 : 512);
        U fd=key.empty() ? ~0u : g.openFile(key,flags);
        g.write(obj,input ? InputFile : OutputFile);
        g.write(obj+4,fd);
        g.write(obj+144,fd);
        g.write(obj+148,fd>=64);
        return obj;
    }
    if (n.find("D1E")!=n.npos || n.find("5closeE")!=n.npos) {
        U fd=g.read(obj+4);
        if (fd>=3 && fd<64) g.s.files[fd]={};
        g.write(obj+4,~0u);
        g.write(obj+144,~0u);
        return 0;
    }
    g.fail("Unsupported file stream operation");
    return 0;
}

U line(U stream,U string) {
    auto &g=*guest;
    U fd=g.read(stream+4);
    U args[]={Scratch,TextLimit,fd};
    U result=g.fileCall("fgets",args);
    auto value=result ? g.stringAt(Scratch) : std::string();
    if (!value.empty() && value.back()=='\n') value.pop_back();
    else if (!result || fd>=64 || (g.s.files[fd].flags&Eof)) g.write(stream+148,1);
    assign(string,value);
    return stream;
}

U print(Name n,const U *a) {
    auto &g=*guest;
    U stream=a[0], tag=g.read(stream);
    if (tag!=StringStream && tag!=OutputFile) return stream; // stdout/stderr
    std::string value;
    if (n.find("RKSb")!=n.npos) value=text(a[1]);
    else if (n.find("PKc")!=n.npos) value=g.stringAt(a[1]);
    else if (n=="_ZNSolsEi") value=std::to_string(int32_t(a[1]));
    else if (n=="_ZNSolsEj") value=std::to_string(a[1]);
    else if (n=="_ZNSolsEf" || n=="_ZNSolsEd") {
        double number;
        if (n=="_ZNSolsEf") {
            float f;
            std::memcpy(&f,a+1,4);
            number=f;
        } else std::memcpy(&number,a+2,8);
        char buffer[64];
        std::snprintf(buffer,sizeof(buffer),"%.6g",number);
        value=buffer;
    } else if (n=="_ZNSolsEPFRSoS_E") value="\n";
    else if (n.back()=='c') value=char(a[1]);
    else { g.fail("Unsupported stream insertion"); return stream; }
    if (tag==StringStream) {
        U object=g.read(stream+4);
        assign(object,text(object)+value);
    } else if (!value.empty()) {
        g.copyString(Scratch,value,TextLimit+1);
        if (g.transfer(g.read(stream+4),Scratch,value.size(),true)!=value.size())
            g.write(stream+148,1);
    }
    return stream;
}

U stringStream(Name n,const U *a) {
    auto &g=*guest;
    U stream=a[0];
    if (n.find("C1E")!=n.npos) {
        // stringstream exposes the ostream base eight bytes into the object.
        for (U offset : {0u,8u}) {
            g.write(stream+offset,StringStream);
            g.write(stream+offset+4,stream+16);
        }
        assign(stream+16,{},true);
        return stream;
    }
    if (n.find("D1E")!=n.npos) { dispose(g.read(stream+16)-12); return 0; }
    if (n.find("3strEv")!=n.npos) return assign(stream,text(a[1]+16),true);
    g.fail("Unsupported string stream operation");
    return 0;
}

// A guest tree node starts with color, parent, left and right. The template
// code in the program compares keys and selects the insertion position.
constexpr U Parent=4, Left=8, Right=12;
U node(U p,U field) { return guest->read(p+field); }
void link(U p,U field,U value) { guest->write(p+field,value); }
void rotate(U root,U dir,U header) {
    U other=dir==Left ? Right : Left;
    U top=node(root,dir), middle=node(top,other), parent=node(root,Parent);
    link(root,dir,middle);
    if (middle) link(middle,Parent,root);
    link(top,Parent,parent);
    if (parent==header) link(header,Parent,top);
    else link(parent,node(parent,Left)==root ? Left : Right,top);
    link(top,other,root);
    link(root,Parent,top);
}

void insert(bool left,U p,U parent,U header) {
    auto &g=*guest;
    link(p,Parent,parent);
    link(p,Left,0);
    link(p,Right,0);
    g.write(p,0);
    if (parent==header) {
        link(header,Parent,p);
        link(header,Right,p);
        link(header,Left,p);
    } else {
        U side=left ? Left : Right;
        link(parent,side,p);
        if (node(header,side)==parent) link(header,side,p);
    }
    for (U step=0;step<64 && p!=node(header,Parent) && !g.stopped;++step) {
        parent=node(p,Parent);
        if (g.read(parent)) break;
        U grand=node(parent,Parent);
        bool first=node(grand,Left)==parent;
        U side=first ? Left : Right, other=first ? Right : Left, uncle=node(grand,other);
        g.write(grand,0);
        if (uncle && !g.read(uncle)) {
            g.write(parent,1);
            g.write(uncle,1);
            p=grand;
            continue;
        }
        if (p==node(parent,other)) {
            rotate(parent,other,header);
            parent=p;
        }
        g.write(parent,1);
        rotate(grand,side,header);
        break;
    }
    g.write(node(header,Parent),1);
}

U adjacent(U x,bool forward) {
    U dir=forward ? Right : Left, other=forward ? Left : Right;
    if (!forward && !guest->read(x) && node(x,Parent) && node(node(x,Parent),Parent)==x)
        return node(x,Right);
    if (U next=node(x,dir)) {
        for (U count=0;count<64;++count) {
            U child=node(next,other);
            if (!child) return next;
            next=child;
        }
    } else {
        U p=node(x,Parent);
        for (U count=0;count<64;++count) {
            if (x!=node(p,dir)) return forward && node(x,Right)==p ? x : p;
            x=p;
            p=node(x,Parent);
        }
    }
    guest->fail("Invalid guest tree");
    return 0;
}
}

U cpp(Name n,const U *a) {
    auto &g=*guest;
    if (n=="_Znwj" || n=="_Znaj") {
        U p=allocate(a[0]);
        if (!p) g.fail("Guest C++ heap exhausted");
        return p;
    }
    if (n=="_ZdlPv" || n=="_ZdaPv") { dispose(a[0]); return 0; }
    if (starts(n,"_ZNSs") || starts(n,"_ZNKSs")) return stringCall(n,a);
    if (starts(n,"_ZNSaIcE") || starts(n,"_ZNSt8ios_base4Init")) return 0;
    if (n.find("basic_ifstream")!=n.npos) return fileStream(n,a,true);
    if (n.find("basic_ofstream")!=n.npos) return fileStream(n,a,false);
    if (n.find("basic_ostringstream")!=n.npos || n.find("basic_stringstream")!=n.npos)
        return stringStream(n,a);
    if (starts(n,"_ZSt7getline")) return line(a[0],a[1]);
    if (starts(n,"_ZNKSt9basic_ios")) {
        bool bad=g.read(a[0])>=64 || g.read(a[0]+4);
        return n.find("3eof")!=n.npos ? bad : !bad;
    }
    if (starts(n,"_ZStls") || starts(n,"_ZNSols")) return print(n,a);
    if (n=="_ZNSt15_List_node_base4hookEPS_") {
        U prev=g.read(a[1]+4);
        g.write(a[0],a[1]);
        g.write(a[0]+4,prev);
        g.write(prev,a[0]);
        g.write(a[1]+4,a[0]);
        return 0;
    }
    if (n=="_ZNSt15_List_node_base6unhookEv") {
        U next=g.read(a[0]),prev=g.read(a[0]+4);
        g.write(prev,next);
        g.write(next+4,prev);
        return 0;
    }
    if (starts(n,"_ZSt29_Rb_tree_insert_and_rebalance")) {
        insert(a[0],a[1],a[2],a[3]);
        return 0;
    }
    if (starts(n,"_ZSt18_Rb_tree_increment")) return adjacent(a[0],true);
    if (starts(n,"_ZSt18_Rb_tree_decrement")) return adjacent(a[0],false);
    g.fail("Unsupported C++ operation " + std::string(n));
    return 0;
}
}
