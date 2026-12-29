// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
namespace gph {
void Guest::events() {
    auto enqueue = [this](uint8_t type, uint8_t code, uint8_t state, U param) {
        if (s.eventCount == 64) {
            std::memmove(s.events,s.events+1,63*sizeof(Event));
            s.eventCount = 63;
        }
        auto &event = s.events[s.eventCount++];
        event = {{type, 0, code, state}};
        std::memcpy(event.bytes+4,&param,4);
    };
    // Android uses the GP2X GPIO bit order. Caanoo applications receive
    // the two joystick axes and eleven buttons in Linux joystick order.
    U next = held & 0x7ffff;
    if (model == Caanoo) {
        constexpr U bits[] = {12,14,13,15,10,11,16,17,8,9,18};
        next = 0;
        for (U i=0;i<11;++i) next |= ((held>>bits[i])&1)<<i;
        int x = int16_t(axis), y = int16_t(axis>>16);
        if (held & 68) x = (held&64 ? 32767 : 0)-(held&4 ? 32767 : 0);
        if (held & 17) y = (held&16 ? 32767 : 0)-(held&1 ? 32767 : 0);
        U axes = (U(x)&65535)|(U(y)<<16);
        for (U i=0; i<2; ++i) if (((s.axes^axes)>>(i*16))&65535)
            enqueue(7,i,0,(axes>>(i*16))&65535);
        s.axes = axes;
    }
    for (U i=0;i<19;++i) if ((next ^ s.buttons) & (1u<<i)) {
        bool down = next&(1u<<i);
        enqueue(down ? 10 : 11,i,down,0);
    }
    s.buttons = next;
    if (pointer != s.mouse) {
        U xy = (pointer ? pointer : s.mouse) & 0x7fffffff;
        enqueue(!pointer ? 6 : !s.mouse ? 5 : 4,1,pointer != 0,xy);
        s.mouse = pointer;
    }
}
}
