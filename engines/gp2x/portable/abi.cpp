// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
#include <cmath>
#include <cstdlib>
#include <zlib.h>
namespace gph {
static float asFloat(U bits) {
    float f;
    std::memcpy(&f, &bits, 4);
    return f;
}
static U asWord(float f) {
    U bits;
    std::memcpy(&bits, &f, 4);
    return bits;
}

static std::string decimal(U value, bool sign, U base) {
    bool negative = sign && (value >> 31);
    U n = negative ? 0u - value : value;
    std::string str;
    do {
        str.push_back("0123456789abcdef"[n % base]);
        n /= base;
    } while (n);
    if (negative) str.push_back('-');
    std::reverse(str.begin(), str.end());
    return str;
}

// No guest format string or argument is forwarded to a host variadic call.
static bool formatText(Guest &game, std::string &result, U address, const U *args, U count) {
    // Keep the existing best-effort buffer formatting, but tell file callers
    // when a conversion or a bounded string could not be represented.
    bool supported = true;
    auto string = [&](U p) {
        auto value = game.stringAt(p);
        if (value.empty() && (!game.valid(p,1) || *game.at(p))) supported = false;
        return value;
    };
    auto format = string(address);
    U i = 0, arg = 0;
    while (i < format.size() && result.size() < 8192) {
        if (format[i] != '%') { result += format[i++]; continue; }
        ++i;
        if (i >= format.size()) return false;
        if (format[i] == '%') { result += '%'; ++i; continue; }
        char pad = format[i] == '0' ? '0' : ' ';
        U width = 0;
        while (i < format.size() && format[i] >= '0' && format[i] <= '9') {
            width = width * 10 + format[i++] - '0';
            if (width > 256) { supported = false; width = 256; }
        }
        if (i >= format.size() || arg == count) return false;
        char spec = format[i++];
        if (!std::strchr("scdiux",spec)) supported = false;
        U value = args[arg++];
        std::string field = spec == 's' ? string(value) : spec == 'c' ? std::string(1,char(value)) :
            decimal(value, spec == 'd' || spec == 'i', spec == 'x' ? 16 : 10);
        if (width > field.size()) {
            if (spec == 's' || spec == 'c') pad = ' ';
            // The sign counts toward the width and precedes any leading zeros.
            bool signedZeros = pad == '0' && field.front() == '-';
            field.insert(signedZeros ? 1 : 0, width - field.size(), pad);
        }
        result += field;
    }
    return supported && i == format.size() && result.size() <= 8192;
}

U Guest::library(Name name, const U *a) {
    if (name == "__libc_start_main") {
        U *r = arm_registers();
        r[1] = a[2]; r[2] = a[2] + (a[1]+1)*4; r[14] = BiosExit;
        arm_jump(a[0]);
        return a[1];
    }
    if (name == "exit" || name == "_exit" || name == "execl") { stopped = true; arm_suspend(); return 0; }
    if (name == "abort") { fail("ARM program aborted"); return 0; }
    if (name=="SDL_CreateSemaphore" || name=="SDL_DestroySemaphore" ||
            name=="SDL_SemWait" || name=="SDL_SemPost") return semaphore(name,a[0]);
    if (name=="SDL_CreateThread" || name=="SDL_WaitThread") return sdlThread(name,a);
    if (starts(name,"Mix_")) return sound(name,a);
    if (starts(name,"SDL_") || starts(name,"IMG_")) return video(name,a);
    if (name == "malloc" || name == "_Znaj" || name == "_Znwj") return alloc(a[0]);
    if (name == "_ZdaPv" || name == "_ZdlPv" || name == "free") {
        release(a[0]);
        return 0;
    }
    if (name == "__cxa_atexit" || name == "__aeabi_atexit" ||
            name == "_Unwind_SjLj_Register" || name == "_Unwind_SjLj_Unregister" || name == "munmap" ||
            name == "printf" || name == "vprintf" || name == "puts") return 0;
    if (name == "time") {
        U seconds = 946684800 + s.ticks/1000;
        if (a[0]) write(a[0],seconds);
        return seconds;
    }
    if (name=="ftime" || name=="gettimeofday") {
        bool millis=name=="ftime";
        if (!valid(a[0],millis ? 12 : 8)) return ~0u;
        write(a[0],946684800+s.ticks/1000);
        write(a[0]+4,(s.ticks%1000)*(millis ? 1 : 1000));
        if (millis) write(a[0]+8,0);
        return 0;
    }
    if (name=="signal") {
        if (a[0]-1>=64 || a[0]==9 || a[0]==19) return ~0u;
        U &handler=s.actions[a[0]-1][0], old=handler;
        handler=a[1];
        return old;
    }
    if (name == "__strdup" || name == "strdup") {
        if (!valid(a[0],1)) return 0;
        auto src = stringAt(a[0]);
        if (src.empty() && *at(a[0])) return 0;
        U dest = alloc(src.size()+1);
        if (dest) copyString(dest,src,src.size()+1);
        return dest;
    }
    if (name == "strchr" || name == "strrchr") {
        auto str = stringAt(a[0]);
        auto pos = name == "strchr" ? str.find(char(a[1])) : str.rfind(char(a[1]));
        return a[1] == 0 ? a[0]+str.size() : pos==str.npos ? 0 : a[0]+pos;
    }
    if (name == "strncmp") return stringAt(a[0]).substr(0,a[2]).compare(stringAt(a[1]).substr(0,a[2]));
    if (name == "strcasecmp" || name == "strncasecmp") {
        auto left = stringAt(a[0]), right = stringAt(a[1]);
        auto lower = [](unsigned char c) { return c >= 'A' && c <= 'Z' ? c + 32 : int(c); };
        for (U i=0; name == "strcasecmp" || i<a[2]; ++i) {
            int l=lower(left[i]), r=lower(right[i]);
            if (!l || l!=r) return l-r;
        }
        return 0;
    }
    if (name == "getenv") return 0; // No host process environment in the guest.
    if (name == "strspn" || name == "strcspn") {
        auto text=stringAt(a[0],8193), chars=stringAt(a[1]);
        auto n=name=="strspn" ? text.find_first_not_of(chars) : text.find_first_of(chars);
        return n==text.npos ? text.size() : n;
    }
    if (name == "memcmp") {
        if (!valid(a[0],a[2]) || !valid(a[1],a[2])) return ~0u;
        return std::memcmp(at(a[0]),at(a[1]),a[2]);
    }
    if (name == "setvbuf") {
        // Guest transfers already go directly to the package or save overlay.
        // Never retain a caller buffer or attach a host stream.
        return a[2]<=2 && (a[0]<3 || (a[0]<64 && s.files[a[0]].index)) ? 0 : ~0u;
    }
    if (name == "isatty") return 0;
    if (name == "sync") return flush() ? 0 : ~0u;
    if (name == "__errno_location") return Input+7000+4*s.current;
    if (name == "getcwd") {
        if (a[1]<2 || !valid(a[0],2)) return 0;
        copyString(a[0],"/",2);
        return a[0];
    }
    if (name == "sscanf") {
        auto text=stringAt(a[0]), fmt=stringAt(a[1]);
        if (fmt!="%d" && fmt!="%i" && fmt!="%u" && fmt!="%x") return 0;
        if (text.empty()) return ~0u;
        char *end=nullptr;
        long n=std::strtol(text.c_str(),&end,fmt=="%i" ? 0 : fmt=="%x" ? 16 : 10);
        if (end==text.c_str() || !valid(a[2],4)) return 0;
        write(a[2],U(n));
        return 1;
    }
    if (name == "strtol" || name == "__strtol_internal") {
        if (a[2]==1 || a[2]>36) return 0;
        auto value = stringAt(a[0]);
        char *end = nullptr;
        long n = std::strtol(value.c_str(),&end,a[2]);
        if (a[1]) write(a[1],a[0]+U(end-value.c_str()));
        return U(std::clamp<long>(n,INT32_MIN,INT32_MAX));
    }
    if (name == "uncompress") {
        U length = read(a[1]);
        if (!valid(a[0],length) || !valid(a[2],a[3])) return U(Z_DATA_ERROR);
        uLongf n = length;
        int result = uncompress(at(a[0]),&n,at(a[2]),a[3]);
        write(a[1],U(n));
        return U(result);
    }
    if (name == "cos" || name == "sin" || name == "log" || name == "floor" || name == "pow") {
        double x,y;
        std::memcpy(&x,a,8);
        std::memcpy(&y,a+2,8);
        x = name=="cos" ? std::cos(x) : name=="sin" ? std::sin(x) : name=="log" ? std::log(x) :
            name=="floor" ? std::floor(x) : std::pow(x,y);
        U words[2];
        std::memcpy(words,&x,8);
        arm_registers()[1] = words[1];
        return words[0];
    }
    if (name == "__ctype_toupper_loc" || name == "__ctype_tolower_loc" || name == "__ctype_b_loc") {
        bool toLower = name == "__ctype_tolower_loc";
        U root = Input + (name == "__ctype_b_loc" ? 1024 : toLower ? 5120 : 2048);
        if (!read(root)) {
            U base = root + 8, bytes = name == "__ctype_b_loc" ? 2 : 4;
            write(root,base+128*bytes);
            for (int c=-128; c<=255; ++c) {
                bool lower=c>='a' && c<='z', upper=c>='A' && c<='Z', digit=c>='0' && c<='9';
                U value = bytes==4 ? U(toLower ? (upper ? c+32 : c) : (lower ? c-32 : c)) :
                    U((upper?256:0)|(lower?512:0)|((lower||upper)?1024:0)|(digit?2048:0)|
                    ((digit||upper||lower)?8:0)|((c==32||(c>=9&&c<=13))?8192:0));
                write(base + (c+128)*bytes,value,bytes);
            }
        }
        return root;
    }
    if (name == "calloc") return uint64_t(a[0])*a[1] > RamEnd ? 0 : alloc(a[0]*a[1]);
    if (name == "chdir") return 0;
    if (name == "memset" || name == "memcpy" || name == "memmove") {
        if (!valid(a[0],a[2]) || (name != "memset" && !valid(a[1],a[2]))) return 0;
        if (name == "memset") std::memset(at(a[0]), a[1],a[2]);
        else std::memmove(at(a[0]), at(a[1]), a[2]);
        return a[0];
    }
    if (name == "strlen") return stringAt(a[0]).size();
    if (name == "strcat") {
        auto dest=stringAt(a[0]), src=stringAt(a[1]);
        if (!valid(a[0],dest.size()+src.size()+1)) return 0;
        copyString(a[0]+dest.size(),src,src.size()+1);
        return a[0];
    }
    if (name == "strcpy" || name == "strncpy") {
        auto src = stringAt(a[1]);
        U n = name == "strcpy" ? src.size()+1 : a[2];
        if (!valid(a[0],n)) return 0;
        std::memcpy(at(a[0]),src.data(),std::min<size_t>(src.size(),n));
        if (src.size()<n) std::memset(at(a[0])+src.size(),0,n-src.size());
        return a[0];
    }
    if (name == "strcmp") return stringAt(a[0]).compare(stringAt(a[1]));
    if (name == "fprintf" || name == "snprintf" || name == "sprintf" ||
            name == "vfprintf" || name == "vsnprintf" || name == "vsprintf") {
        bool bounded = name == "snprintf" || name == "vsnprintf";
        U first = bounded ? 3 : 2;
        const U *args=a+first;
        U values[12], count=12-first;
        if (name.front()=='v') {
            // ARM va_list points at successive guest words.
            count=0;
            while (count<12 && valid(a[first],(count+1)*4)) {
                values[count]=read(a[first]+count*4);
                ++count;
            }
            args=values;
        }
        std::string text;
        bool complete = formatText(*this,text,a[first-1],args,count);
        if (name == "fprintf" || name == "vfprintf") {
            // Reject unsupported or incomplete records before changing the file.
            if (!complete || writeFile(*this,a[0],text.data(),text.size()) != text.size()) return ~0u;
            return text.size();
        }
        return copyString(a[0],text,bounded ? a[1] : std::min(8192u,RamEnd-a[0]));
    }
    if (name == "clock") return 1000 * s.ticks;
    if (name == "usleep") { sleepMicros(a[0]); return 0; }
    if (name == "srand") { s.random = a[0]; return 0; }
    if (name == "rand") { s.random = 1103515245u*s.random + 12345; return s.random & 0x7fffffff; }
    if (name == "__divsi3" || name == "__modsi3") {
        int64_t x = int32_t(a[0]), y = int32_t(a[1]);
        return !y ? 0 : name == "__divsi3" ? U(x / y) : U(x % y);
    }
    if (name == "__udivsi3" || name == "__umodsi3") {
        if (!a[1]) return 0;
        return name == "__udivsi3" ? a[0]/a[1] : a[0]%a[1];
    }
    if (name == "__mulsf3") return asWord(asFloat(a[0])*asFloat(a[1]));
    if (name == "__eqsf2") return asFloat(a[0]) != asFloat(a[1]);
    if (name == "__fixsfsi") {
        double x = asFloat(a[0]);
        return std::isfinite(x) && x >= -2147483648. && x < 2147483648. ? U(int32_t(x)) : 0;
    }
    if (name == "mmap") return mapDevice(a[4],a[5],a[1]);
    if (name == "ioctl") return deviceCommand(a[0],a[1],a[2]);
    if (name=="open" || name=="close" || name=="read" || name=="write" || name=="lseek" ||
            name=="opendir" || name=="readdir" || name=="closedir" || name=="__xstat" ||
            name=="rewind" || starts(name,"f")) return fileCall(name,a);
    fail("Unsupported library call: " + std::string(name));
    return 0;
}

U Guest::syscall(U id, U *r) {
    U number = id == 0 ? r[7] : id >= 0x900000 ? id-0x900000 : id;
    if (number==174 || number==67 || number==42 || number==120 || number==37 || number==179 || number==72 ||
            number==162 || number==168 || number==158 || number==29 || number==114 ||
            (number==1 && s.current) || ((number==3 || number==4 || number==6) &&
             r[0]>=PipeFd && r[0]<PipeFd+MaxPipes*2)) return threadCall(number,r);
    if (number == 1 || number == 248) {
        if (r[0] && !s.flips) fail("ARM program exited during startup");
        else { stopped = true; arm_suspend(); }
        return 0;
    }
    if (number == 55 || number == 221) {
        if (r[0]==SoundFd || r[0]==MixerFd || r[0]==KeysFd) {
            if (r[1]==3) return 2;
            if (r[1]==4 || r[1]==2 || r[1]==1) return 0;
        }
        return U(-22);
    }
    if (number==4 && r[0]==SoundFd) {
        U n=std::min(r[2],AudioCapacity);
        if (!valid(r[1],n)) return U(-14);
        // A blocking OSS write transfers the whole fragment. Reporting
        // partial writes made old clients drop most of every sound buffer.
        if (s.queued>AudioCapacity-n || s.queued>s.fragment) { suspend(1,true); return r[0]; }
        std::memmove(at(AudioBuffer+s.queued),at(r[1]),n);
        s.queued+=n;
        // OSS writers can immediately grab the mix lock again on underrun.
        // Give waiting SDL tasks a timeslice after accepting each fragment.
        if (n) suspend(0,false);
        return n;
    }
    if (number == 13) {
        U value = 946684800+s.ticks/1000;
        if (r[0]) write(r[0],value);
        return value;
    }
    if (number == 3 && r[0]==KeysFd) {
        U n=std::min(4u,r[2]);
        if (!valid(r[1],n)) return U(-14);
        write(r[1],s.buttons,n);
        return n;
    }
    if (number == 54) return deviceCommand(r[0],r[1],r[2]);
    if (number==142 && r[0]<=1 && !r[2] && !r[3] && r[4]) {
        // A terminal with no pending keyboard input.
        if (r[1]) write(r[1],0);
        if (!valid(r[4],8)) return U(-14);
        U seconds=read(r[4]),us=read(r[4]+4);
        if (seconds>3600 || us>999999) return U(-22);
        write(r[4],0);
        write(r[4]+4,0);
        if (seconds || us) suspend(seconds*60+(us*60+999999)/1000000,false);
        return 0;
    }
    if (number == 45) {
        U top=imports.size()==1 ? s.limit : s.heap;
        if (r[0] >= 4096 && r[0] < top) s.brk = r[0];
        return s.brk;
    }
    if (number == 192 || number == 90) {
        U args[6];
        if (number == 90) {
            if (!valid(r[0], 24)) return U(-14);
            std::memcpy(args, at(r[0]), 24);
        } else std::memcpy(args,r,24);
        U base = args[0], size = args[1], flags = args[3];
        if (!size || size > Gate) return U(-22);
        if (!(flags & 32) && (args[4]==FrameFd || args[4]==DeviceFd))
            return mapDevice(args[4],number==192 ? args[5]<<12 : args[5],size);
        size = (size + 4095) & ~4095u;
        // LinuxThreads requires an aligned stack at the requested hint.
        // Keep the high reservations clear of the low anonymous heap.
        bool high=!(flags&16) && base>=s.mapping && base<s.ceiling &&
                  size<=s.ceiling-base && !(base&4095);
        if (!(flags&16) && !high) base=s.mapping;
        if ((base&4095) || !valid(base,size) || base+size>s.ceiling) return U(-12);
        if (!(flags & 32)) return U(-9);
        std::memset(at(base),0,size);
        if (high) s.ceiling=base;
        else if (!(flags & 16)) s.mapping = base + size;
        return base;
    }
    if (number == 91 || number == 125) return valid(r[0],r[1]) ? 0 : U(-22);
    if (number == 85 && stringAt(r[0]) == "/proc/self/exe") {
        const auto &name = paths[1];
        U n = std::min<U>(r[2],name.size());
        if (!valid(r[1],n)) return U(-14);
        std::memcpy(at(r[1]),name.data(),n);
        return n;
    }
    if (number == 5) {
        auto path = stringAt(r[0]);
        if (path == "/lib/ld-linux.so.2" || path == "/lib/ld-linux.so.3") {
            if (!enterDynamic()) fail("Unsupported ARM dynamic executable");
            return 0;
        }
        return openFile(path,r[1]);
    }
    if (number == 3 || (number == 4 && r[0]>2)) return transfer(r[0],r[1],r[2],number==4);
    if (number == 6) {
        if (r[0]<64) s.files[r[0]] = {};
        return 0;
    }
    if (number == 19) return seekFile(r[0],int32_t(r[1]),r[2]);
    if (number == 140) {
        if (!valid(r[3],8)) return U(-14);
        U pos = seekFile(r[0],(int64_t(int32_t(r[1]))*4294967296LL)+r[2],r[4]);
        if (pos >= U(-4095)) return pos;
        write(r[3],pos);
        write(r[3]+4,0);
        return 0;
    }
    if (number == 197 || number == 108) {
        U fd = r[0], buf = r[1];
        if (fd>=64 || (fd>2 && !s.files[fd].index)) return U(-9);
        // ARM OABI aligns long long to four bytes. Writing an EABI stat64
        // over its smaller stack object corrupts the caller's saved registers.
        bool oabi=id>=0x900000;
        U n = number==197 ? (oabi ? 96 : 104) : 64;
        if (!valid(buf,n)) return U(-14);
        std::memset(at(buf),0,n);
        write(buf+(number==197 ? 16 : 8),fd>2 ? 0100644 : 0020666,2);
        write(buf+(number==197 ? (oabi ? 44 : 48) : 20),fileSize(s.files[fd].index));
        write(buf+(number==197 ? (oabi ? 52 : 56) : 24),4096);
        return 0;
    }
    if (number == 122 && valid(r[0],6*65)) {
        const char *info[] = {"Linux","localhost","3.4.0","AbyssME","armv5tel",""};
        for (U i=0; i<6; ++i) copyString(r[0]+i*65,info[i],65);
        return 0;
    }
    if (number==78) {
        if (r[0]) { write(r[0],946684800+s.ticks/1000); write(r[0]+4,(s.ticks%1000)*1000); }
        if (r[1]) { write(r[1],0); write(r[1]+4,0); }
        return 0;
    }
    if (number==175 || number==48 || number==126) return 0;
    if (number==24 || number==47 || number==49 || number==50 || (number>=199 && number<=202)) return 1000;
    if (number==20 || number==224) return 100+s.current;
    if (number==64) return s.current ? 100 : 1;
    if (number == 4 && r[0]<=2) {
        return r[2];
    }
    if (number == 0xf0002) return 0; // Cache maintenance in an interpreted address space.
    return U(-38);
}
}
