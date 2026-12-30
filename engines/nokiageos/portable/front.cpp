// SPDX-License-Identifier: GPL-3.0-only
// The child process renders and polls on one thread. The runner owns the Android controls.
#include "dosbox.h"
#include "libretro_dosbox.h"
#include "keyboard.h"
#include "mapper.h"
#include "mouse.h"
#include "video.h"
#include <algorithm>
#include <cstring>

Bitu RDOSGFXwidth{}, RDOSGFXheight{}, RDOSGFXpitch{};
unsigned RDOSGFXcolorMode = RETRO_PIXEL_FORMAT_XRGB8888;
float dosbox_aspect_ratio = 1.0f;
bool dosbox_frontbuffer_uploaded = true;

// Retain unchanged lines in a single XRGB surface between renderer updates.
static constexpr unsigned max_width = 1024, max_height = 768;
static Bit32u pixels[max_width * max_height];
Bit8u *dosbox_frontbuffer = reinterpret_cast<Bit8u *>(pixels);

Bitu GFX_GetBestMode(Bitu) { return GFX_CAN_32 | GFX_RGBONLY; }

Bitu GFX_GetRGB(Bit8u r, Bit8u g, Bit8u b) {
    return (Bitu(r) << 16) | (Bitu(g) << 8) | b;
}

Bitu GFX_SetSize(Bitu w, Bitu h, Bitu, double sx, double sy, GFX_CallBack_t) {
    if (!w || !h || w > max_width || h > max_height)
        E_Exit("Unsupported Communicator surface");
    RDOSGFXwidth = w;
    RDOSGFXheight = h;
    RDOSGFXpitch = w * sizeof(*pixels);
    dosbox_aspect_ratio = float((sx * w) / (sy * h));
    std::memset(pixels, 0, h * RDOSGFXpitch);
    dosbox_frontbuffer_uploaded = true;
    return GFX_GetBestMode(0);
}

bool GFX_StartUpdate(Bit8u *&out, Bitu &pitch) {
    if (!RDOSGFXpitch)
        return false;
    out = dosbox_frontbuffer;
    pitch = RDOSGFXpitch;
    return true;
}

void GeosPresent(const Bit8u *screen, bool updated, Bitu width, Bitu height, Bitu pitch) {
    if (video_cb && width && height)
        video_cb(updated ? screen : nullptr, unsigned(width), unsigned(height), pitch);
}

void GFX_EndUpdate(const Bit16u *changed) {
    if (core_timing == CORE_TIMING_SYNCED)
        GeosPresent(dosbox_frontbuffer, changed != nullptr, RDOSGFXwidth, RDOSGFXheight, RDOSGFXpitch);
    else if (changed)
        dosbox_frontbuffer_uploaded = false;
}

void GFX_ShowMsg(const char *, ...) {}
void GFX_SetTitle(Bit32s, int, bool) {}
void GFX_Events() {}
void GFX_SetPalette(Bitu, Bitu, GFX_PalEntry *) {}
void Mouse_AutoLock(bool) {}

static KBD_KEYS key_for(unsigned symbol) {
    if (symbol >= RETROK_F1 && symbol <= RETROK_F12)
        return KBD_KEYS(KBD_f1 + (symbol - RETROK_F1));
    if (symbol >= RETROK_KP1 && symbol <= RETROK_KP9)
        return KBD_KEYS(KBD_kp1 + (symbol - RETROK_KP1));
    if (symbol > 0 && symbol < 128) {
        constexpr char rows[] = "1234567890qwertyuiopasdfghjklzxcvbnm";
        static_assert(KBD_m - KBD_1 == sizeof(rows) - 2, "Check AT key ordering");
        if (auto pos = std::strchr(rows, int(symbol)))
            return KBD_KEYS(KBD_1 + (pos - rows));
        constexpr char punctuation[] = "`-=\\[];'.,/";
        static_assert(KBD_slash - KBD_grave == sizeof(punctuation) - 2, "Check punctuation");
        if (auto pos = std::strchr(punctuation, int(symbol)))
            return KBD_KEYS(KBD_grave + (pos - punctuation));
    }
    switch (symbol) {
    case RETROK_UP: return KBD_up;
    case RETROK_DOWN: return KBD_down;
    case RETROK_LEFT: return KBD_left;
    case RETROK_RIGHT: return KBD_right;
    case RETROK_RETURN: return KBD_enter;
    case RETROK_SPACE: return KBD_space;
    case RETROK_ESCAPE: return KBD_esc;
    case RETROK_BACKSPACE: return KBD_backspace;
    case RETROK_TAB: return KBD_tab;
    case RETROK_DELETE: return KBD_delete;
    case RETROK_INSERT: return KBD_insert;
    case RETROK_PAGEUP: return KBD_pageup;
    case RETROK_PAGEDOWN: return KBD_pagedown;
    case RETROK_HOME: return KBD_home;
    case RETROK_END: return KBD_end;
    case RETROK_LCTRL: return KBD_leftctrl;
    case RETROK_RCTRL: return KBD_rightctrl;
    case RETROK_LALT: return KBD_leftalt;
    case RETROK_RALT: return KBD_rightalt;
    case RETROK_LSHIFT: return KBD_leftshift;
    case RETROK_RSHIFT: return KBD_rightshift;
    case RETROK_CAPSLOCK: return KBD_capslock;
    case RETROK_NUMLOCK: return KBD_numlock;
    case RETROK_SCROLLOCK: return KBD_scrolllock;
    case RETROK_KP0: return KBD_kp0;
    case RETROK_KP_ENTER: return KBD_kpenter;
    case RETROK_KP_PLUS: return KBD_kpplus;
    case RETROK_KP_MINUS: return KBD_kpminus;
    case RETROK_KP_PERIOD: return KBD_kpperiod;
    case RETROK_KP_MULTIPLY: return KBD_kpmultiply;
    case RETROK_KP_DIVIDE: return KBD_kpdivide;
    default: return KBD_NONE;
    }
}

// The prepared AT keyboard can restart its delay without sending another make code.
void GeosResumeRepeat(KBD_KEYS key);

static void key_event(bool down, unsigned symbol, uint32_t, uint16_t) {
    static KBD_KEYS held[KBD_LAST];
    static unsigned count;
    KBD_KEYS key = key_for(symbol);
    if (key == KBD_NONE)
        return;
    auto end = held + count;
    auto pos = std::find(held, end, key);
    if (down == (pos != end))
        return;
    if (down)
        held[count++] = key;
    else {
        std::move(pos + 1, end, pos);
        --count;
    }
    KEYBOARD_AddKey(key, down);

    // A tap can interrupt a held direction. Never restart an action or typed key.
    if (!down && count) {
        KBD_KEYS last = held[count - 1];
        if (last == KBD_up || last == KBD_down || last == KBD_left || last == KBD_right)
            GeosResumeRepeat(last);
    }
}

void MAPPER_Init() {
    retro_keyboard_callback callback{key_event};
    environ_cb(RETRO_ENVIRONMENT_SET_KEYBOARD_CALLBACK, &callback);
}

void MAPPER_AddHandler(MAPPER_Handler *, MapKeys, Bitu, const char *, const char *) {}
void MAPPER_Run(bool) { if (poll_cb) poll_cb(); }
