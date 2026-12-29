// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"

namespace gph {
// The phone frontend serializes individual transitions against execution.
// This preserves a press followed by release between successive ARM slices.
void Guest::events() {
    U pending=std::min(s.eventCount,read(Pending));
    write(Pending,0);
    U filter=read(EventFilter);
    if (!filter || !pending) return;
    if (!valid(filter&~1u,4)) { fail("Invalid ARM event filter"); return; }
    constexpr U Callback=Gate+MaxSymbols*8;
    // Filter each new event once on the interpreter thread. The guest owns
    // the callback, including its return value and any side effects in RAM.
    for (U i=s.eventCount-pending; i<s.eventCount && !stopped;) {
        ArmState saved;
        arm_save(&saved);
        std::memcpy(at(EventData),s.events[i].bytes,sizeof(Event));
        write(Callback,0xef000000|(Service+MaxSymbols));
        U *r=arm_registers();
        r[0]=EventData;
        r[13]=0x03f00000;
        r[14]=Callback;
        inCallback=true;
        arm_jump(filter);
        arm_step(8192,false);
        bool finished=!inCallback, accept=r[0]!=0;
        inCallback=false;
        if (!arm_restore(&saved) || !finished) { fail("ARM event filter did not return"); return; }
        if (accept) ++i;
        else std::memmove(s.events+i,s.events+i+1,(--s.eventCount-i)*sizeof(Event));
    }
}

static Event &push(Guest &g, uint8_t type) {
    auto &s=g.s;
    if (s.eventCount==64) {
        std::memmove(s.events,s.events+1,63*sizeof(Event));
        --s.eventCount;
    }
    Event &event=s.events[s.eventCount++];
    g.write(Pending,std::min(g.read(Pending),s.eventCount-1)+1);
    event={{type}};
    return event;
}

static void key(Guest &g, int sym, bool down) {
    if (sym<=0 || sym>=323 || bool(g.read(Keys+sym,1))==down) return;
    g.write(Keys+sym,down,1);
    // SDL 1.2 key symbols and KMOD bits for left and right Shift, Ctrl and Alt.
    U mods=0;
    constexpr int codes[]={304,303,306,305,308,307};
    constexpr U bits[]={1,2,64,128,256,512};
    for (unsigned i=0;i<6;++i) if (g.read(Keys+codes[i],1)) mods|=bits[i];
    g.write(Modifiers,mods);
    auto &event=push(g,down ? 2 : 3);
    event.bytes[2]=down;
    std::memcpy(event.bytes+8,&sym,4);
    std::memcpy(event.bytes+12,&mods,4);
    if (down && sym<128 && g.read(Unicode)) event.bytes[16]=uint8_t(sym);
}

static void pen(Guest &g,int x,int y) {
    if (g.model!=Ezx || !g.valid(g.s.screen,16)) return;
    int w=int(g.read(g.s.screen+8)), h=int(g.read(g.s.screen+12));
    if (w<1 || w>2048 || h<1 || h>2048) return;
    Viewport v(g.model,w,h);
    U old=g.s.mouse;
    bool pressed=old>>31, down=x>=0 && y>=0;
    int px=old&65535, py=(old>>16)&32767;
    if (down) {
        if (!pressed && (x<v.x || x>=v.x+v.w || y<v.y || y>=v.y+v.h)) return;
        px=(std::clamp(x,v.x,v.x+v.w-1)-v.x)*w/v.w;
        py=(std::clamp(y,v.y,v.y+v.h-1)-v.y)*h/v.h;
    }
    U xy=U(px)|(U(py)<<16);
    if (down && xy!=(old&0x7fffffff)) {
        auto &motion=push(g,4);
        motion.bytes[2]=pressed;
        std::memcpy(motion.bytes+4,&xy,4);
        int16_t delta[]={int16_t(px-int(old&65535)),int16_t(py-int((old>>16)&32767))};
        std::memcpy(motion.bytes+8,delta,4);
    }
    if (pressed!=down) {
        auto &button=push(g,down ? 5 : 6);
        button.bytes[2]=1;
        button.bytes[3]=down;
        std::memcpy(button.bytes+4,&xy,4);
    }
    g.s.mouse=(U(down)<<31)|xy;
}
}
using namespace gph;
void moto_key(int symbol, bool down) {
    if (guest && !guest->stopped) key(*guest,symbol,down);
}
void moto_touch(int x,int y) {
    if (guest && !guest->stopped) pen(*guest,x,y);
}
void moto_cancel() {
    if (!guest || guest->stopped) return;
    guest->s.eventCount=0;
    guest->write(Pending,0);
    for (int i=1; i<323; ++i) key(*guest,i,false);
    pen(*guest,-1,-1);
}
extern "C" unsigned moto_width(void) {
    return guest && guest->model==Ezx ? 240 : 320;
}
