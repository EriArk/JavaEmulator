// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
#include <cerrno>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

namespace gph {
namespace {
constexpr U Files=0x31465347, Snapshot=0x31535347, Page=65536;
using Overlay=decltype(Guest::changes);
using Handle=std::unique_ptr<FILE,int(*)(FILE*)>;

struct Output {
    std::string path, temp;
    Handle file{nullptr,fclose};
    U crc=0;
    explicit Output(std::string name) : path(std::move(name)),temp(path+".XXXXXX") {
        int fd=mkstemp(temp.data());
        if (fd<0) { temp.clear(); return; }
        file.reset(fdopen(fd,"wb"));
        if (!file) close(fd);
    }
    ~Output() { if (!temp.empty()) unlink(temp.c_str()); }
    bool put(const void *bytes,U length) {
        if (!length) return true;
        if (!file || std::fwrite(bytes,1,length,file.get())!=length) return false;
        crc=crc32(crc,static_cast<const uint8_t*>(bytes),length);
        return true;
    }
    bool number(U value) { return put(&value,sizeof(value)); }
    template<class T> bool bytes(const T &data) { return number(data.size()) && put(data.data(),data.size()); }
    bool finish() {
        if (!file || std::fwrite(&crc,1,4,file.get())!=4 || std::fflush(file.get()) ||
                fsync(fileno(file.get())) || std::fclose(file.release())) return false;
        if (std::rename(temp.c_str(),path.c_str())) return false;
        temp.clear();
        return true;
    }
};

struct InputFile {
    Handle file{nullptr,fclose};
    U crc=0;
    bool missing=false;
    explicit InputFile(const std::string &path) {
        int fd=open(path.c_str(),O_RDONLY|O_CLOEXEC|O_NOFOLLOW|O_NONBLOCK);
        if (fd<0) { missing=errno==ENOENT; return; }
        struct stat st{};
        if (!fstat(fd,&st) && S_ISREG(st.st_mode) && st.st_size<=(128ll<<20))
            file.reset(fdopen(fd,"rb"));
        if (!file) close(fd);
    }
    bool get(void *bytes,U length) {
        if (!length) return true;
        if (!file || std::fread(bytes,1,length,file.get())!=length) return false;
        crc=crc32(crc,static_cast<uint8_t*>(bytes),length);
        return true;
    }
    bool number(U &value) { return get(&value,sizeof(value)); }
    bool expect(U value) { U actual; return number(actual) && actual==value; }
    template<class T> bool bytes(T &data,U limit) {
        U n;
        if (!number(n) || n>limit) return false;
        data.resize(n);
        return get(data.data(),n);
    }
    bool finish() {
        U expected;
        return file && std::fread(&expected,1,4,file.get())==4 && crc==expected &&
               std::fgetc(file.get())==EOF && !std::ferror(file.get());
    }
};

bool writeOverlay(Output &out,const Guest &game,U kind) {
    if (!out.number(kind) || !out.number(game.model) || !out.number(game.identity) ||
        !out.number(game.changes.size())) return false;
    for (const auto &item:game.changes)
        if (!out.bytes(item.first) || !out.bytes(item.second)) return false;
    return true;
}
bool readOverlay(InputFile &in,const Guest &game,U kind,Overlay &overlay) {
    U count;
    if (!in.expect(kind) || !in.expect(game.model) || !in.expect(game.identity) ||
            !in.number(count) || count>MaxSaves) return false;
    U remaining=MaxSaveBytes;
    for (U i=0;i<count;++i) {
        std::string name;
        if (!in.bytes(name,1024) || !pathOk(name) || name==game.paths[1]) return false;
        for (auto &item:overlay) if (item.first==name) return false;
        Bytes data;
        if (!in.bytes(data,std::min(MaxSave,remaining))) return false;
        remaining-=data.size();
        overlay.emplace_back(std::move(name),std::move(data));
    }
    return true;
}

// Store nonzero pages independently. Loading a damaged or foreign slot
// cannot overwrite the running guest or the last completed file save.
bool writePages(Output &out,const uint8_t *ram) {
    static const uint8_t zero[Page]{};
    Bytes buffer(compressBound(Page));
    for (U p=0;p<RamEnd;p+=Page) {
        if (!std::memcmp(ram+p,zero,Page)) continue;
        uLongf length=buffer.size();
        if (compress2(buffer.data(),&length,ram+p,Page,Z_BEST_SPEED)!=Z_OK ||
                !out.number(p) || !out.number(length) || !out.put(buffer.data(),length)) return false;
    }
    return out.number(RamEnd);
}
bool readPages(InputFile &in,uint8_t *ram) {
    U next=0;
    Bytes page;
    for (;;) {
        U p;
        if (!in.number(p)) return false;
        if (p==RamEnd) return true;
        if (p<next || p>RamEnd-Page || p%Page || !in.bytes(page,compressBound(Page))) return false;
        uLongf length=Page;
        if (uncompress(ram+p,&length,page.data(),page.size())!=Z_OK || length!=Page) return false;
        next=p+Page;
    }
}

bool validState(const State &s,const Guest &game,const Overlay &overlay,const std::map<U,Sample> &bank) {
    if (s.heap!=game.s.heap || s.limit!=game.s.limit || s.heap>s.limit || s.blockCount>MaxBlocks ||
            s.mapping<s.limit || s.mapping>s.ceiling || s.ceiling>Gate || s.brk>s.limit ||
            s.sleepFraction>=1000000 || s.eventCount>64 || s.current>=MaxThreads ||
            (s.mixRate && (s.mixRate<4000 || s.mixRate>96000 || !s.mixChannels || s.mixChannels>2)) ||
            s.hookRemainder>=60 || s.channelCount>16 || s.dspRate<4000 || s.dspRate>96000 ||
            !s.dspChannels || s.dspChannels>2 || (s.dspFormat!=8 && s.dspFormat!=16) ||
            s.fragment<64 || s.fragment>AudioCapacity || s.queued>AudioCapacity || s.dspPhase>=Rate ||
            (s.hook && !game.valid(s.hook&~1u,4))) return false;
    U next=s.heap;
    for (U i=0;i<s.blockCount;++i) {
        auto b=s.blocks[i];
        if (b.address<next || b.address>=s.limit || !b.bytes || b.bytes>s.limit-b.address) return false;
        next=b.address+b.bytes;
    }
    for (const auto &pipe:s.pipes) if (pipe.ends>3 || pipe.used>sizeof(pipe.bytes)) return false;
    for (const auto &task:s.tasks)
        if (task.deliver>64 || task.active>1 || task.returning>1 || task.suspended>1) return false;
    for (const auto &f:s.files) {
        if (f.index<=MaxFiles ? f.index>=game.paths.size() : f.index-MaxFiles-1>=overlay.size()) return false;
        if ((f.flags&Writable) && f.index<=MaxFiles) return false;
    }
    for (const auto &ch:s.channels) if (ch.volume>128 || (ch.clip && !bank.count(ch.clip))) return false;
    return true;
}
}

bool Guest::mount() {
    InputFile in(saves+"/gph.files");
    if (in.missing) return true;
    Overlay saved;
    if (!readOverlay(in,*this,Files,saved) || !in.finish()) {
        error="Cannot read saved game files for this cartridge";
        return false;
    }
    changes.swap(saved);
    return true;
}
bool Guest::flush() {
    if (!changed) return true;
    Output out(saves+"/gph.files");
    if (!writeOverlay(out,*this,Files) || !out.finish()) return false;
    changed=false;
    return true;
}
bool Guest::checkpoint(bool save) {
    if (stopped || inCallback || !flush()) return false;
    auto path=saves+"/slot.gphstate";
    if (save) {
        arm_save(&s.cpu);
        Output out(path);
        if (!writeOverlay(out,*this,Snapshot) || !out.number(sizeof(State)) || !out.put(&s,sizeof(s)) ||
                !out.number(imports.size())) return false;
        for (const auto &name:imports) if (!out.bytes(name)) return false;
        if (!out.number(samples.size())) return false;
        for (const auto &entry:samples) if (!out.number(entry.first) || !out.bytes(entry.second.raw)) return false;
        return writePages(out,ram.get()) && out.finish();
    }

    InputFile in(path);
    Overlay overlay;
    auto state=std::make_unique<State>();
    U n;
    if (!readOverlay(in,*this,Snapshot,overlay) || !in.expect(sizeof(State)) ||
            !in.get(state.get(),sizeof(State)) || !in.number(n) || !n || n>MaxSymbols) return false;
    std::vector<std::string> names(n);
    for (auto &name:names) if (!in.bytes(name,255) || !symbolOk(name)) return false;
    if (names.front()!="exit" || !in.number(n) || n>MaxSounds) return false;
    std::map<U,Sample> bank;
    U remaining=MaxAudioData;
    for (U i=0;i<n;++i) {
        U id;
        Bytes raw;
        if (!in.number(id) || !in.bytes(raw,remaining)) return false;
        remaining-=raw.size();
        if (!decodeSample(bank,id,std::move(raw))) return false;
    }
    if (!validState(*state,*this,overlay,bank)) return false;
    decltype(ram) memory(static_cast<uint8_t*>(std::calloc(RamEnd,1)),std::free);
    if (!memory || !readPages(in,memory.get()) || !in.finish() || !arm_restore(&state->cpu)) return false;
    ram.swap(memory);
    imports.swap(names);
    samples.swap(bank);
    changes.swap(overlay);
    s=*state;
    return true;
}
}
extern "C" bool gph_flush() {
    try { return gph::guest && gph::guest->flush(); }
    catch (...) { return false; }
}
extern "C" bool gph_checkpoint(bool save) {
    try { return gph::guest && gph::guest->checkpoint(save); }
    catch (...) { return false; }
}
