// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "exports.h"
#include "runtime.h"
#ifdef __cplusplus
extern "C" {
#endif
__attribute__((visibility("default"))) void moto_key(int symbol, bool down);
__attribute__((visibility("default"))) void moto_cancel(void);
#ifdef __cplusplus
}
#include "guest.h"

namespace gph {
// Keep native aspect ratio. The Android screen buffers have the same
// area on the two phones, with a different row stride on the E6.
struct Viewport {
    int pitch, rows, x, y, w, h;
    Viewport(U model, int width, int height) {
        pitch = model == Ezx ? 240 : 320;
        rows = model == Ezx ? 320 : 240;
        w = pitch;
        h = std::max(1, w*height/width);
        if (h > rows) {
            h = rows;
            w = std::max(1, h*width/height);
        }
        x = (pitch-w)/2;
        y = (rows-h)/2;
    }
};

// Interpreter-owned memory above the service gates. Snapshots include
// this region. Never place a host pointer or native descriptor in it.
constexpr U Handset = Gate + 0x10000;
constexpr U Home = Handset, DataDir = Handset+2048, Cwd = Handset+4096;
constexpr U Errno = Handset+6144, Unicode = Errno+4, Modifiers = Errno+8;
constexpr U EventFilter = Errno+12, Pending = Errno+16, Token = Errno+20;
constexpr U EventData = Handset+6700, KeyText = Handset+6800, Pan = Handset+6900;
constexpr U TextBuffer = Handset+45056;
constexpr U Keys = Input+256;
bool directoryCall(Guest &g, Name name, const U *a, U &out);
bool streamCall(Guest &g, Name name, const U *a, U &out);
bool rwCall(Guest &g, Name name, const U *a, U &out);
bool pngCall(Guest &g, Name name, const U *a, U &out);
}
#endif
