// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"
#include <cmath>

namespace gph {
bool Guest::copyObject(U address, Name name, U size) {
    if (!valid(address,size) || !size || size>64 || address>Gate-size) return false;
    if (size==4 && (name=="stdin" || name=="stdout" || name=="stderr")) {
        write(address,name=="stderr" ? 2 : name=="stdout" ? 1 : 0);
        return true;
    }
    // The GCC 3.3 stream constructors reference template tables in .bss.
    // The stream calls below use guest virtual files, with no host vtables.
    if (model!=Ezx) return false;
    if (name=="_ZTVSt9basic_iosIcSt11char_traitsIcEE" ||
        name=="_ZTVSt15basic_streambufIcSt11char_traitsIcEE" ||
        name=="_ZTVSt13basic_filebufIcSt11char_traitsIcEE") return true;
    if (name=="_ZTVSt14basic_ifstreamIcSt11char_traitsIcEE" ||
        name=="_ZTVSt14basic_ofstreamIcSt11char_traitsIcEE") return size==40;
    if (name=="_ZTTSt14basic_ifstreamIcSt11char_traitsIcEE" ||
        name=="_ZTTSt14basic_ofstreamIcSt11char_traitsIcEE") {
        if (size!=16) return false;
        for (U i=0;i<16;i+=4) write(address+i,Handset+6400);
        return true;
    }
    return false;
}

static U bits(double value) {
    U words[2];
    std::memcpy(words,&value,8);
    arm_registers()[1]=words[1];
    return words[0];
}

// Parse bounded text fields in score and settings files. All destinations
// are ARM addresses. No format string is passed to the host's scanf.
static U scan(Guest &g,const U *a) {
    U fd=a[0], n=g.transfer(fd,TextBuffer,8192,false);
    if (!n || n>8192) return ~0u;
    std::string data(reinterpret_cast<char*>(g.at(TextBuffer)),n);
    auto format=g.stringAt(a[1]);
    U pos=0, count=0;
    auto space=[](char c) { return c==' ' || (c>=9 && c<=13); };
    auto skip=[&] { while (pos<n && space(data[pos])) ++pos; };
    for (size_t i=0;i<format.size() && count<10;) {
        char spec=format[i++];
        if (space(spec)) { skip(); continue; }
        if (spec!='%') {
            if (pos>=n || data[pos]!=spec) break;
            ++pos;
            continue;
        }
        U width=0;
        while (i<format.size() && format[i]>='0' && format[i]<='9')
            width=std::min(8192u,width*10+format[i++]-'0');
        if (i==format.size()) break;
        spec=format[i++];
        if (spec!='c') skip();
        if (pos>=n) break;
        U dest=a[2+count], start=pos;
        if (spec=='s' || spec=='c') {
            if (!width) width=spec=='s' ? 4095 : 1;
            while (pos<n && pos-start<width && (spec=='c' || !space(data[pos]))) ++pos;
            if (start==pos || !g.valid(dest,pos-start+(spec=='s'))) break;
            std::memcpy(g.at(dest),data.data()+start,pos-start);
            if (spec=='s') g.write(dest+pos-start,0,1);
        } else if (spec=='i' || spec=='d' || spec=='u' || spec=='x') {
            auto token=data.substr(pos,width ? width : 64);
            char *end=nullptr;
            long value=std::strtol(token.c_str(),&end,spec=='i' ? 0 : spec=='x' ? 16 : 10);
            if (end==token.c_str()) break;
            pos+=U(end-token.c_str());
            g.write(dest,U(value));
        } else { g.fail("Unsupported Motorola text conversion"); break; }
        ++count;
    }
    if (pos<n) g.seekFile(fd,int64_t(pos)-n,1);
    return !count && pos==n ? ~0u : count;
}

bool Guest::handsetCall(Name name, const U *a, U &out) {
    if (name=="_ZN12ZApplicationC1ERiPPcN12QApplication4TypeE" ||
        name=="_ZN12ZApplicationD1Ev") {
        // Native SDL wrappers construct and release the phone application
        // around SDL_main. The frontend already owns the display and input.
        out=a[0];
    } else if (name=="getcwd") {
        auto cwd=stringAt(Cwd,2048);
        U n=a[1] ? a[1] : a[0] ? 0 : U(cwd.size()+1);
        U dest=a[0] ? a[0] : alloc(n);
        if (n>cwd.size() && valid(dest,n)) { copyString(dest,cwd,n); out=dest; }
    } else if (name=="getenv") {
        auto key=stringAt(a[0]);
        if (key=="HOME") out=Home;
        else if (key=="DATA_DIR" && model==Magx) out=DataDir;
        else if (key=="PWD") out=Cwd;
    } else if (name=="strcat") {
        auto result=stringAt(a[0])+stringAt(a[1]);
        if (valid(a[0],result.size()+1)) { copyString(a[0],result,result.size()+1); out=a[0]; }
    } else if (name=="__strdup" || name=="strdup") {
        auto value=stringAt(a[0]);
        out=alloc(value.size()+1);
        if (out) copyString(out,value,value.size()+1);
    } else if (name=="strtok") {
        U cursor=a[0] ? a[0] : read(Token);
        auto source=stringAt(cursor), delim=stringAt(a[1]);
        auto first=source.find_first_not_of(delim);
        write(Token,0);
        if (first!=source.npos) {
            out=cursor+first;
            auto last=source.find_first_of(delim,first);
            if (last!=source.npos) {
                write(cursor+last,0,1);
                write(Token,cursor+last+1);
            }
        }
    } else if (name=="__strtod_internal") {
        auto value=stringAt(a[0]);
        char *end=nullptr;
        out=bits(std::strtod(value.c_str(),&end));
        if (a[1]) write(a[1],a[0]+U(end-value.c_str()));
    } else if (name=="__floatsidf") out=bits(int32_t(a[0]));
    else if (name=="__divdf3" || name=="sqrt" || name=="atan") {
        double x,y;
        std::memcpy(&x,a,8);
        std::memcpy(&y,a+2,8);
        out=bits(name=="sqrt" ? std::sqrt(x) : name=="atan" ? std::atan(x) : x/y);
    } else if (name=="sqrtf") {
        float f;
        std::memcpy(&f,a,4);
        f=std::sqrt(f);
        std::memcpy(&out,&f,4);
    } else if (name=="__aeabi_idiv") out=library("__divsi3",a);
    else if (name=="Mix_VolumeChunk") {
        if (!samples.count(a[0])) out=~0u;
        else {
            out=s.chunkVolume[a[0]];
            if (int32_t(a[1])>=0) s.chunkVolume[a[0]]=std::min(128u,a[1]);
        }
    } else if (name=="Mix_GroupAvailable") {
        out=~0u;
        if (a[0]==~0u) for (U i=0;i<s.channelCount;++i) if (!s.channels[i].clip) { out=i; break; }
    } else if (name=="Mix_SetPanning") {
        if (a[0]<s.channelCount) {
            write(Pan+4*a[0],0x10000|(a[1]&255)|((a[2]&255)<<8));
            out=1;
        }
    } else if (name=="Mix_FadeOutChannel") out=sound("Mix_HaltChannel",a);
    else if (name=="Mix_SuspendAudio") write(Pan+64,1);
    else if (name=="Mix_ResumeAudio") write(Pan+64,0);
    else if (name=="Mix_PauseMusic") s.musicPaused=1;
    else if (name=="Mix_ResumeMusic") s.musicPaused=0;
    else if (name=="Mix_PausedMusic") out=s.musicPaused;
    else if (name=="SDL_SetEventFilter") {
        if (a[0] && !valid(a[0]&~1u,4)) fail("Invalid ARM event filter");
        else write(EventFilter,a[0]);
    } else if (name=="SDL_GetEventFilter") out=read(EventFilter);
    else if (name=="SDL_GetRelativeMouseState") {
        if (a[0]) write(a[0],0);
        if (a[1]) write(a[1],0);
        out=s.mouse>>31;
    } else if (name=="SDL_GetKeyName") {
        std::string key="unknown key";
        if (a[0]>=33 && a[0]<=126) key=char(a[0]);
        if (a[0]>=273 && a[0]<=276) {
            constexpr const char *arrows[]={"up","down","right","left"};
            key=arrows[a[0]-273];
        }
        if (a[0]==13) key="return";
        if (a[0]==27) key="escape";
        if (a[0]==32) key="space";
        copyString(KeyText,key,64);
        out=KeyText;
    } else if (name=="SDL_GetModState") out=read(Modifiers);
    else if (name=="SDL_EnableUNICODE") {
        out=read(Unicode);
        if (a[0]<=1) write(Unicode,a[0]);
    } else if (name=="SDL_NumJoysticks" || name=="SDL_JoystickOpen") out=0;
    else if (name=="SDL_VideoModeOK") out=a[0] && a[1] && a[0]<=2048 && a[1]<=2048 ? 16 : 0;
    else if (name=="SDL_WaitEvent") {
        if (!s.eventCount) {
            if (inCallback) { fail("Unexpected event wait inside ARM callback"); return true; }
            // Retry the same ARM service gate on the next slice.
            s.resume=arm_registers()[15]-4;
            arm_suspend();
            out=a[0];
        } else out=video("SDL_PollEvent",a);
    } else if (name=="SDL_WM_GrabInput" || name=="SDL_SetError" || name=="SDL_FreeCursor") out=0;
    else if (name=="SDL_GetCursor" || name=="SDL_CreateCursor") out=Handset+6600;
    else if (name=="perror") out=0;
    else if (name=="strerror") out=Input+64;
    else if (name=="fopen64") out=fileCall("fopen",a);
    else if (name=="fscanf") out=scan(*this,a);
    else if (name=="__errno_location") out=Errno;
    else if (name=="getgid" || name=="getuid") out=1000;
    else if (name=="setresgid") {
        // The virtual process has a fixed unprivileged identity. -1 leaves a field alone.
        for (U i=0;i<3;++i) if (a[i]!=1000 && a[i]!=~0u) { write(Errno,1); out=~0u; }
    }
    else if (name=="dcgettext") out=a[1];
    else if (name=="setlocale" || name=="bindtextdomain") out=a[1];
    else if (name=="textdomain") out=a[0];
    else if (name=="putchar") out=a[0]&255;
    else if (name=="socket") { write(Errno,97); out=~0u; }
    else if (starts(name,"_Z")) return streamCall(*this,name,a,out);
    else if (starts(name,"png_") || name=="_setjmp") return pngCall(*this,name,a,out);
    else if (starts(name,"SDL_RW")) return rwCall(*this,name,a,out);
    else return directoryCall(*this,name,a,out);
    return true;
}
}
