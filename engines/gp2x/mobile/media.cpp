// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"

namespace nokia {
namespace {
struct Viewport {
    U width, height, w, h, x, y;
    bool set(U surface) {
        auto &g=*guest;
        if (!g.valid(surface,60)) return false;
        width=g.read(surface+8);
        height=g.read(surface+12);
        if (!width || !height || width>2048 || height>2048) return false;
        w=nokia_width();
        h=std::max(1u,w*height/width);
        if (h>NOKIA_HEIGHT) {
            h=NOKIA_HEIGHT;
            w=std::max(1u,h*width/height);
        }
        x=(nokia_width()-w)/2;
        y=(NOKIA_HEIGHT-h)/2;
        return true;
    }
};

struct Format {
    U mask[3]{}, shift[3]{}, top[3]{}, bytes=0;
    bool set(U p) {
        auto &g=*guest;
        if (!g.valid(p,40)) return false;
        bytes=g.read(p+5,1);
        if (bytes<2 || bytes>4) return false;
        for (U i=0;i<3;++i) {
            mask[i]=g.read(p+16+4*i);
            if (!mask[i]) return false;
            shift[i]=__builtin_ctz(mask[i]);
            top[i]=mask[i]>>shift[i];
            if (top[i]>255) return false;
        }
        return true;
    }
    U component(U pixel,U channel) const {
        return ((pixel&mask[channel])>>shift[channel])*255/top[channel];
    }
    U color(U pixel) const {
        if (mask[0]==0xff0000 && mask[1]==0xff00 && mask[2]==255) return pixel|0xff000000;
        return 0xff000000 | (component(pixel,0)<<16) | (component(pixel,1)<<8) | component(pixel,2);
    }
};

bool draw(U surface) {
    auto &g=*guest;
    Viewport v{};
    Format f;
    if (!v.set(surface) || !f.set(g.read(surface+4))) return false;
    U pitch=g.read(surface+16,2), base=g.read(surface+20);
    if (pitch<v.width*f.bytes || !g.valid(base,pitch*v.height) || base+pitch*v.height>Panel)
        return false;
    U *dest=reinterpret_cast<U *>(g.at(Panel));
    U width=nokia_width();
    if (v.x || v.y || v.w!=width || v.h!=NOKIA_HEIGHT)
        std::fill_n(dest,width*NOKIA_HEIGHT,0xff000000);
    U index[854];
    for (U x=0;x<v.w;++x) index[x]=(x*v.width/v.w)*f.bytes;
    for (U y=0;y<v.h;++y) {
        auto src=g.at(base+(y*v.height/v.h)*pitch);
        auto row=dest+(v.y+y)*width+v.x;
        for (U x=0;x<v.w;++x) row[x]=f.color(little(src+index[x],f.bytes));
    }
    ++g.s.flips;
    g.yield();
    return true;
}

Event &event(uint8_t type) {
    auto &s=guest->s;
    // The phone has no GPIO. Its button word holds SDL's disabled events.
    if (s.buttons&(1u<<type)) {
        static Event ignored;
        return ignored;
    }
    if (s.eventCount==64) {
        --s.eventCount;
        std::memmove(s.events,s.events+1,sizeof(Event)*63);
    }
    Event &e=s.events[s.eventCount++];
    e={};
    e.bytes[0]=type;
    return e;
}
void store(Event &e,U pos,U value,U n=4) { std::memcpy(e.bytes+pos,&value,n); }
U modifiers() {
    auto pressed=[](U key) { return guest->at(Keys)[key]!=0; };
    return pressed(304) | (pressed(303)<<1) | (pressed(306)<<6) | (pressed(305)<<7) |
        (pressed(308)<<8) | (pressed(307)<<9);
}

void key(U sym,bool down) {
    if (!sym || sym>=323 || bool(guest->at(Keys)[sym])==down) return;
    guest->at(Keys)[sym]=down;
    auto &e=event(down ? 2 : 3);
    e.bytes[2]=down;
    store(e,8,sym);
    store(e,12,modifiers());
    if (down && sym<128) store(e,16,sym,2);
}

void pointer(U x,U y,bool down) {
    U &old=guest->s.mouse;
    bool held=old>>31;
    U xy=x|(y<<16);
    if (down && xy!=(old&0x7fffffff)) {
        auto &motion=event(4);
        motion.bytes[2]=held;
        store(motion,4,xy);
        store(motion,8,x-(old&65535),2);
        store(motion,10,y-((old>>16)&32767),2);
    }
    if (held!=down) {
        auto &e=event(down ? 5 : 6);
        e.bytes[2]=1;
        e.bytes[3]=down;
        store(e,4,xy);
    }
    old=xy|(U(down)<<31);
}
}

void releaseInputs() {
    auto &s=guest->s;
    // A second pause or a restore of an already paused game must still
    // deliver releases to clients which only consume SDL events.
    U count=0;
    for (U i=0;i<s.eventCount;++i) {
        U type=s.events[i].bytes[0];
        if (type==3 || type==6) s.events[count++]=s.events[i];
    }
    s.eventCount=count;
    for (U i=1;i<323;++i) key(i,false);
    pointer(s.mouse&65535,(s.mouse>>16)&32767,false);
}

U media(Name name,const U *a) {
    auto &g=*guest;
    if (name=="SDL_Flip" || name=="SDL_UpdateRect" || name=="SDL_UpdateRects") {
        if (!draw(a[0])) g.fail("Invalid handset display surface");
        return 0;
    }
    if (name=="SDL_SetVideoMode") {
        if (g.s.screen) g.release(g.s.screen);
        U w=a[0] ? a[0] : nokia_width(), h=a[1] ? a[1] : U(NOKIA_HEIGHT);
        U screen=g.surface(w,h,a[2]);
        if (!screen) g.fail("Unsupported handset video mode");
        return g.s.screen=screen;
    }
    if (name=="SDL_GetRGB" || name=="SDL_GetRGBA") {
        Format fmt;
        if (!fmt.set(a[1])) return 0;
        for (U i=0;i<3;++i) g.write(a[2+i],fmt.component(a[0],i),1);
        if (name=="SDL_GetRGBA") {
            U alpha=g.read(a[1]+28);
            g.write(a[5],alpha ? (a[0]&alpha)>>__builtin_ctz(alpha) : 255,1);
        }
        return 0;
    }
    if (name=="SDL_PollEvent" || name=="SDL_WaitEvent") {
        if (!g.s.eventCount) return 0;
        if (!a[0]) return 1;
        // armel SDL 1.2 has a 20-byte union. The extra queue padding
        // overlaps the caller's saved frame pointer on real phone games.
        if (!g.valid(a[0],20)) return 0;
        std::memcpy(g.at(a[0]),g.s.events[0].bytes,20);
        std::memmove(g.s.events,g.s.events+1,--g.s.eventCount*sizeof(Event));
        return 1;
    }
    if (name=="SDL_EventState") {
        U bit=a[0]<32 ? 1u<<a[0] : ~0u;
        bool active=!(g.s.buttons&bit);
        if (a[1]==0) g.s.buttons|=bit;
        if (a[1]==1) g.s.buttons&=~bit;
        return active;
    }
    if (name=="SDL_SetEventFilter") {
        g.write(Input+600,a[0]);
        return 0;
    }
    if (name=="SDL_GetKeyName") {
        static const char *arrows[]={"up","down","right","left"};
        std::string label=a[0]>=273 && a[0]<=276 ? arrows[a[0]-273] :
            a[0]==32 ? "space" : a[0]==13 ? "return" : a[0]==271 ? "[enter]" :
            a[0]==27 ? "escape" : a[0]>32 && a[0]<127 ? std::string(1,char(a[0])) : "unknown";
        g.copyString(Input+704,label,32);
        return Input+704;
    }
    if (name=="SDL_EnableKeyRepeat" || name=="SDL_EnableUNICODE" ||
        name=="SDL_QuitSubSystem" || name=="SDL_NumJoysticks" ||
        name=="SDL_WM_ToggleFullScreen") return 0;
    if (name=="SDL_GetModState") return modifiers();
    if (name=="IMG_LoadPNG_RW") {
        U args[]={a[0],0};
        return g.video("IMG_Load_RW",args);
    }
    if (starts(name,"Mix_")) return mixer(name,a);
    return g.library(name,a);
}
}

using namespace nokia;
void nokia_key(unsigned sym,bool down) {
    if (!nokia_done() && !phone.paused) key(sym,down);
}
void nokia_touch(int x,int y,bool down) {
    if (nokia_done() || phone.paused) return;
    Viewport v{};
    if (!v.set(guest->s.screen)) return;
    auto map=[](int n,U start,U length,U size) {
        if (n<=int(start)) return 0u;
        return std::min(U(n)-start,length-1)*size/length;
    };
    U last=guest->s.mouse;
    if (!down && (x<0 || y<0)) pointer(last&65535,(last>>16)&32767,false);
    else pointer(map(x,v.x,v.w,v.width),map(y,v.y,v.h,v.height),down);
}
