// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
namespace gph {
// Files in the package are immutable. Writes are confined to a small
// per-game overlay. The game never sees an Android path or file descriptor.
Bytes Guest::resource(U source) {
    if (source < 4096) return content(source);
    if (!valid(source,8)) return {};
    U memory = read(source), n = read(source+4);
    if (!valid(memory,n) || n > (32u<<20)) return {};
    return Bytes(at(memory),at(memory)+n);
}

U Guest::fileSize(U index) const {
    if (index>MaxFiles && index-MaxFiles-1<changes.size()) return changes[index-MaxFiles-1].second.size();
    return index && index<paths.size() ? directory.at(paths[index]).bytes : 0;
}

U Guest::openFile(Name name, U flags) {
    if (name=="/dev/mem") return DeviceFd;
    if (model==F100) {
        if (name=="/dev/fb0" || name=="/dev/fb/0") return FrameFd;
        if (name=="/dev/GPIO") return KeysFd;
        if (name=="/dev/dsp") return SoundFd;
        if (name=="/dev/mixer") return MixerFd;
    }
    while (starts(name,"./")) name.remove_prefix(2);
    U index = fileIndex(name);
    bool create = flags & 64, truncate = flags & 512, append = flags & 1024;
    U access = flags & 3;
    if (!index && !create) return U(-2);
    if (create && index && (flags & 128)) return U(-17);
    if (access==3 || (!access && truncate)) return U(-22);
    U fd = 3;
    while (fd<64 && s.files[fd].index) ++fd;
    if (fd==64) return U(-24);
    if (access || !index) {
        if (index==1 || !pathOk(name)) return U(-13);
        if (index<=MaxFiles) {
            size_t total = truncate ? 0 : fileSize(index);
            if (total>MaxSave || changes.size()>=MaxSaves) return U(-28);
            for (auto &item: changes) total += item.second.size();
            if (total>MaxSaveBytes) return U(-28);
            auto copy = truncate ? Bytes{} : content(index);
            changes.emplace_back(name,std::move(copy));
            U old = index;
            index = MaxFiles+changes.size();
            if (old) for (auto &open: s.files) if (open.index==old) open.index=index;
            if (!old || truncate) changed=true;
        } else if (truncate) {
            changes[index-MaxFiles-1].second.clear();
            changed=true;
        }
    }
    s.files[fd] = {index,0,(access ? U(Writable) : 0) | (access!=1 ? U(Readable) : 0) |
                             (append ? U(Append) : 0)};
    return fd;
}

U Guest::seekFile(U fd, int64_t offset, U whence) {
    if (fd>=64 || !s.files[fd].index) return U(-9);
    auto &f = s.files[fd];
    if (whence>2 || offset>INT32_MAX) return U(-22);
    int64_t pos = offset + (whence==1 ? f.position : whence==2 ? fileSize(f.index) : 0);
    if (pos<0 || pos>INT32_MAX) return U(-22);
    f.flags &= ~Eof;
    return f.position=U(pos);
}

// Formatted output and writes from guest RAM share the same overlay limits.
U writeFile(Guest &game, U fd, const void *data, U count) {
    if (fd>=64) return U(-9);
    auto &f = game.s.files[fd];
    if (!(f.flags & Writable) || f.index<=MaxFiles || f.index>MaxFiles+game.changes.size()) return U(-9);
    if (!count) return 0;
    auto &file = game.changes[f.index-MaxFiles-1].second;
    U pos = f.flags & Append ? file.size() : f.position;
    if (pos>MaxSave || count>MaxSave-pos) return U(-28);
    if (!data) return U(-14);
    if (pos+count>file.size()) {
        size_t total=pos+count-file.size();
        for (auto &item:game.changes) total+=item.second.size();
        if (total>MaxSaveBytes) return U(-28);
        file.resize(pos+count);
    }
    std::memcpy(file.data()+pos,data,count);
    f.position = pos+count;
    game.changed=true;
    return count;
}

U Guest::transfer(U fd, U data, U count, bool storing) {
    if (storing) return writeFile(*this,fd,valid(data,count) ? at(data) : nullptr,count);
    if (fd>=64) return U(-9);
    auto &f = s.files[fd];
    if (!f.index || !(f.flags & Readable)) return U(-9);
    if (!count) return 0;
    U length = fileSize(f.index);
    U n = std::min(count,length-std::min(f.position,length));
    if (n<count) f.flags |= Eof;
    if (!n) return 0;
    if (!valid(data,n)) return U(-14);
    if (f.index>MaxFiles) {
        const auto &file = changes.at(f.index-MaxFiles-1).second;
        std::memcpy(at(data),file.data()+f.position,n);
    } else {
        auto &member = directory.at(paths.at(f.index));
        if (std::fseek(pack.get(),member.offset+f.position,SEEK_SET) ||
                std::fread(at(data),1,n,pack.get())!=n) return U(-5);
    }
    f.position+=n;
    return n;
}

U Guest::fileCall(Name name, const U *a) {
    if (name=="open" || name=="fopen") {
        U flags=a[1];
        if (name=="fopen") {
            auto mode=stringAt(a[1]);
            if (mode.empty()) return 0;
            flags=mode.find('+')!=mode.npos ? 2 : mode[0]=='r' ? 0 : 1;
            if (mode[0]=='w') flags|=64|512;
            if (mode[0]=='a') flags|=64|1024;
        }
        auto path=stringAt(a[0]);
        U fd=openFile(path,flags);
        if (fd>=U(-4095)) return name=="fopen" ? 0 : ~0u;
        return fd;
    }
    if (name=="close" || name=="fclose") {
        if (a[0]<64) s.files[a[0]]={};
        return 0;
    }
    if (name=="read" || name=="write") {
        U n=transfer(a[0],a[1],a[2],name=="write");
        return n>=U(-4095) ? ~0u : n;
    }
    if (name=="fread" || name=="fwrite") {
        uint64_t bytes=uint64_t(a[1])*a[2];
        if (!bytes || bytes>UINT32_MAX) return 0;
        U n=transfer(a[3],a[0],U(bytes),name=="fwrite");
        return n>=U(-4095) ? 0 : n/a[1];
    }
    if (name=="fgets") {
        if (!a[1] || a[2]>=64 || !valid(a[0],a[1])) return 0;
        auto &fd=s.files[a[2]];
        U n=transfer(a[2],a[0],std::min(a[1]-1,65536u),false);
        if (!n || n>=U(-4095)) return 0;
        auto *p=at(a[0]);
        auto *newline=static_cast<uint8_t*>(std::memchr(p,10,n));
        if (newline) {
            U take=U(newline-p)+1;
            fd.position-=n-take;
            fd.flags&=~Eof;
            n=take;
        }
        p[n]=0;
        return a[0];
    }
    if (name=="feof") return a[0]>=64 || (s.files[a[0]].flags & Eof);
    if (name=="ftell") return a[0]>=64 ? ~0u : s.files[a[0]].position;
    if (name=="rewind") return seekFile(a[0],0,0);
    if (name=="lseek" || name=="fseek") {
        U pos=seekFile(a[0],int32_t(a[1]),a[2]);
        return pos>=U(-4095) ? ~0u : name=="lseek" ? pos : 0;
    }
    fail("Unsupported file call: "+std::string(name));
    return 0;
}
}
