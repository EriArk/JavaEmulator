// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"
#include <sys/stat.h>
#include <cmath>

namespace nokia {
Phone phone;
static std::string lastError;

// One ARM branch can request a full surface copy or image decode. Yield
// after the current call when a slice has already done substantial host
// work. Calls run with PC set to LR, so a yield cannot repeat the operation.
struct Slice {
    uint64_t bytes=0, pixels=0;
    U loads=0, calls=0;
    void charge(Name name,const U *a) {
        auto &g=*guest;
        ++calls;
        if (name=="memcpy" || name=="memmove" || name=="memset" || name=="memcmp" ||
                name=="read" || name=="write") bytes+=a[2];
        else if (name=="malloc" || name=="_Znwj" || name=="_Znaj") bytes+=a[0];
        else if (name=="calloc") bytes+=std::min<uint64_t>(RamEnd,uint64_t(a[0])*a[1]);
        else if (name=="fread" || name=="fwrite") bytes+=std::min<uint64_t>(RamEnd,uint64_t(a[1])*a[2]);
        else if (name=="uncompress" && g.valid(a[1],4)) bytes+=g.read(a[1]);
        else if (name=="IMG_Load" || name=="IMG_Load_RW" || name=="IMG_LoadPNG_RW" ||
                 name=="SDL_LoadBMP_RW" || name=="Mix_LoadMUS" || name=="Mix_LoadWAV_RW") ++loads;
        else if (name=="SDL_CreateRGBSurface" || name=="SDL_SetVideoMode") {
            U i=name=="SDL_SetVideoMode" ? 0 : 1;
            pixels+=std::min(2048u,a[i])*std::min(2048u,a[i+1]);
        } else if (name=="SDL_UpperBlit" || name=="SDL_LowerBlit" || name=="SDL_FillRect" ||
                   name=="SDL_DisplayFormat" || name=="SDL_DisplayFormatAlpha" ||
                   name=="SDL_ConvertSurface") {
            if (g.valid(a[0],16)) {
                U w=std::min(2048u,g.read(a[0]+8)), h=std::min(2048u,g.read(a[0]+12));
                if (g.valid(a[1],8) && (name=="SDL_FillRect" || name=="SDL_UpperBlit" || name=="SDL_LowerBlit")) {
                    w=std::min(w,g.read(a[1]+4,2));
                    h=std::min(h,g.read(a[1]+6,2));
                }
                pixels+=w*h;
            }
        }
        if (bytes>=(128u<<20) || pixels>=(16u<<20) || loads>=64 || calls>=65536) arm_suspend();
    }
};
static Slice slice;

U invoke(Name name,const U *a) {
    auto &g=*guest;
    slice.charge(name,a);
    if (starts(name,"SDL_") || starts(name,"IMG_") || starts(name,"Mix_")) return media(name,a);
    if (starts(name,"_Z")) return cpp(name,a);
    if (name=="__gmon_start__" || name=="putenv") return 0;
    if (name=="memcmp") {
        if (!a[2]) return 0;
        if (!g.valid(a[0],a[2]) || !g.valid(a[1],a[2])) {
            g.fail("Invalid ARM memory comparison");
            return 0;
        }
        return U(std::memcmp(g.at(a[0]),g.at(a[1]),a[2]));
    }
    if (name=="getenv") {
        if (g.stringAt(a[0])!="HOME") return 0;
        g.copyString(Input+128,"/home/user",32);
        return Input+128;
    }
    if (name=="atoi" || name=="atoll") {
        auto value=std::strtoll(g.stringAt(a[0]).c_str(),nullptr,10);
        if (name=="atoll") core.r[1]=U(uint64_t(value)>>32);
        return U(value);
    }
    if (name=="toupper") return a[0]>='a' && a[0]<='z' ? a[0]-32 : a[0];
    if (name=="__aeabi_uidivmod" || name=="__aeabi_uidiv" ||
            name=="__aeabi_idivmod" || name=="__aeabi_idiv") {
        bool sign=name[8]=='i';
        int64_t x=sign ? int64_t(int32_t(a[0])) : a[0], y=sign ? int64_t(int32_t(a[1])) : a[1];
        core.r[1]=y ? U(x%y) : 0;
        return y ? U(x/y) : 0;
    }
    if (name=="atan" || name=="acos" || name=="asin" || name=="tan" || name=="atan2" || name=="sqrt") {
        double x,y;
        std::memcpy(&x,a,8);
        std::memcpy(&y,a+2,8);
        double z=name=="atan" ? std::atan(x) : name=="acos" ? std::acos(x) :
            name=="asin" ? std::asin(x) : name=="tan" ? std::tan(x) :
            name=="atan2" ? std::atan2(x,y) : std::sqrt(x);
        std::memcpy(core.r,&z,8);
        return core.r[0];
    }
    if (name=="lroundf" || name=="truncf") {
        float x;
        std::memcpy(&x,a,4);
        if (name=="lroundf") {
            double n=std::round(x);
            return n>=INT32_MIN && n<=INT32_MAX ? U(int32_t(n)) : 0;
        }
        x=std::trunc(x);
        U result;
        std::memcpy(&result,&x,4);
        return result;
    }
    if (name=="open" || name=="fopen") {
        auto key=path(g.stringAt(a[0]));
        if (key.empty()) return name=="open" ? ~0u : 0;
        g.copyString(Scratch,key,1025);
        U args[]={Scratch,a[1]};
        return g.fileCall(name,args);
    }
    if (name=="mmap" || name=="ioctl" || name=="execl" || name=="chdir") return ~0u;
    if ((name=="exit" || name=="_exit") && a[0] && !g.s.flips) {
        g.fail("The ARM program exited during startup");
        return 0;
    }
    return g.library(name,a);
}
}

using namespace nokia;
bool nokia_open(unsigned shelf,const char *deb,const char *args,const char *directory) {
    if (guest) return false;
    lastError.clear();
    struct stat dir{};
    if ((shelf!=NOKIA_N900 && shelf!=NOKIA_N9) || !deb || !args || !directory ||
            lstat(directory,&dir) || !S_ISDIR(dir.st_mode)) {
        lastError="Choose a Nokia shelf and a dedicated save directory";
        return false;
    }
    try {
        guest=std::make_unique<Guest>();
        guest->model=shelf;
        guest->saves=directory;
        if (package(deb,args)) return true;
        lastError=guest->error.empty() ? "Invalid Debian package or unsupported compression" : guest->error;
    } catch (...) { lastError="Could not load handset package"; }
    guest.reset();
    phone={};
    return false;
}
bool nokia_flush() { return gph_flush(); }
bool nokia_close() {
    if (!guest) return true;
    bool ok=nokia_flush();
    lastError=ok ? guest->error : "Could not save handset files";
    guest.reset();
    phone={};
    core={};
    return ok;
}
bool nokia_done() { return !guest || guest->stopped; }
const char *nokia_error() { return guest ? guest->error.c_str() : lastError.c_str(); }
unsigned nokia_width() { return !guest ? 0 : guest->model==NOKIA_N9 ? 854 : 800; }
uint64_t nokia_presented() { return phone.presented; }

bool nokia_screen(U *screen,size_t pixels) {
    size_t n=nokia_width()*NOKIA_HEIGHT;
    if (!guest || !guest->s.flips || !screen || pixels<n) return false;
    std::memcpy(screen,guest->at(Panel),n*4);
    return true;
}
bool nokia_step(U *screen,size_t pixels,int16_t *pcm,size_t samples) {
    if (!pcm || samples<NOKIA_STEREO_SAMPLES) return false;
    std::fill_n(pcm,NOKIA_STEREO_SAMPLES,0);
    if (nokia_done() || phone.paused || !screen || pixels<nokia_width()*NOKIA_HEIGHT) return false;
    auto &s=guest->s;
    U before=s.flips;
    try {
        slice={};
        s.ticks=U(uint64_t(++s.frames)*1000/60);
        if (s.delay) --s.delay;
        else {
            if (s.resume) { arm_jump(s.resume); s.resume=0; }
            arm_step(600000,false);
        }
        mix(pcm);
        if (s.flips==before) return false;
        ++phone.presented;
        return nokia_screen(screen,pixels);
    } catch (...) {
        guest->fail("Could not service ARM application");
        return false;
    }
}
bool nokia_pause(bool paused) {
    if (!guest) return false;
    phone.paused=paused;
    if (!paused) return true;
    releaseInputs();
    return nokia_flush();
}
bool nokia_checkpoint(bool save) {
    if (!gph_checkpoint(save)) return false;
    if (!save) releaseInputs();
    return true;
}
