// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
#define STBI_ONLY_PNG
#define STBI_ONLY_BMP
#define STBI_NO_STDIO
#define STBI_NO_HDR
#define STBI_NO_LINEAR
#include "stb_image.h"

namespace gph {
namespace {
// In the 32-bit SDL 1.2 ABI the largest union member is the keyboard
// event (4 bytes plus a 16-byte keysym). The 24-byte queue slot belongs
// to the checkpoint format. Its padding never belongs to the caller.
constexpr U SdlEventBytes = 20;
static_assert(SdlEventBytes <= sizeof(Event));
constexpr U Key = 0x1000, Alpha = 0x10000;
struct Rect { int x, y, w, h; };
Rect rectangle(Guest &g, U p, int w, int h) {
    if (!p) return {0,0,w,h};
    if (!g.valid(p,8)) return {};
    return {int16_t(g.read(p,2)),int16_t(g.read(p+2,2)),int(g.read(p+4,2)),int(g.read(p+6,2))};
}
struct PixelFormat {
    U bytes = 0, masks[4]{}, shifts[4]{}, tops[4]{};
    bool inspect(Guest &g, U format) {
        if (!g.valid(format,40)) return false;
        bytes = g.read(format+5,1);
        if (bytes < 2 || bytes > 4) return false;
        for (U i=0; i<4; ++i) {
            U mask = masks[i] = g.read(format+16+4*i);
            if (!mask) continue;
            shifts[i] = __builtin_ctz(mask);
            tops[i] = mask >> shifts[i];
            if (tops[i] > 255) return false;
        }
        return true;
    }
    U rgb(U color) const {
        U out = 0;
        for (U i=0; i<4; ++i) {
            U c = (color >> ((i == 3 ? 3 : 2-i)*8)) & 255;
            out |= ((c*tops[i]+127)/255) << shifts[i];
        }
        return out;
    }
    U unpack(U pixel) const {
        U out = tops[3] ? 0 : 0xff000000;
        for (U i=0; i<4; ++i) {
            if (tops[i]) out |= (((pixel & masks[i]) >> shifts[i]) * 255 / tops[i]) << ((i == 3 ? 3 : 2-i)*8);
        }
        return out;
    }
};
struct Surface {
    PixelFormat fmt;
    int w = 0, h = 0;
    U pitch = 0, flags = 0, key = 0, opacity = 255;
    uint8_t *data = nullptr;
    bool inspect(Guest &g, U surface) {
        if (!g.valid(surface,60)) return false;
        U format = g.read(surface+4);
        if (!fmt.inspect(g, format)) return false;
        flags = g.read(surface);
        key = g.read(format+32);
        opacity = g.read(format+36,1);
        w = int(g.read(surface+8));
        h = int(g.read(surface+12));
        pitch = g.read(surface+16,2);
        U pixels = g.read(surface+20);
        if (w <= 0 || w > 2048 || h <= 0 || h > 2048 || pitch < w*fmt.bytes ||
                !g.valid(pixels,pitch*h)) return false;
        data = g.at(pixels);
        return true;
    }
    uint8_t *ptr(int x,int y) const { return data + y*pitch + x*fmt.bytes; }
    U pixel(int x,int y) const { return little(ptr(x,y),fmt.bytes); }
    void put(int x,int y,U pixel) { std::memcpy(ptr(x,y),&pixel,fmt.bytes); }
};

U blend(U src, U dst, U alpha) {
    U out = 0xff000000;
    for (int shift=0;shift<24;shift+=8) {
        U s = (src >> shift)&255, d = (dst >> shift)&255;
        out |= ((s*alpha + d*(255-alpha)+127)/255) << shift;
    }
    return out;
}

U blit(Guest &g, U source, U region, U target, U to, bool convert = false) {
    Surface src,dst;
    if (!src.inspect(g,source) || !dst.inspect(g,target)) return ~0u;
    Rect clip = rectangle(g,region,src.w,src.h), dest = rectangle(g,to,dst.w,dst.h);
    int left = std::max({0,-clip.x,-dest.x}), top = std::max({0,-clip.y,-dest.y});
    int right = std::min({clip.w,src.w-clip.x,dst.w-dest.x});
    int bottom = std::min({clip.h,src.h-clip.y,dst.h-dest.y});
    U rgbMask = src.fmt.masks[0]|src.fmt.masks[1]|src.fmt.masks[2];
    for (int y=top; y<bottom; ++y) for (int x=left; x<right; ++x) {
        U input = src.pixel(clip.x+x,clip.y+y);
        if (!convert && (src.flags & Key) && !((input ^ src.key) & rgbMask)) continue;
        U color = src.fmt.unpack(input);
        if (!convert && (src.flags & Alpha)) {
            U a = src.fmt.masks[3] ? color>>24 : src.opacity;
            if (!a) continue;
            if (a != 255) color = blend(color,dst.fmt.unpack(dst.pixel(dest.x+x,dest.y+y)),a);
        }
        dst.put(dest.x+x,dest.y+y,dst.fmt.rgb(color));
    }
    if (to && g.valid(to,8)) {
        g.write(to,dest.x+left,2); g.write(to+2,dest.y+top,2);
        g.write(to+4,std::max(0,right-left),2); g.write(to+6,std::max(0,bottom-top),2);
    }
    if (convert) {
        U fmt = g.read(target+4);
        g.write(target,src.flags&(Key|Alpha));
        g.write(fmt+32,dst.fmt.rgb(src.fmt.unpack(src.key)));
        g.write(fmt+36,src.opacity,1);
    }
    return 0;
}
U loadImage(Guest &g, U index) {
    auto file = g.resource(index);
    if (file.empty()) return 0;
    int w,h,n;
    std::unique_ptr<stbi_uc,void(*)(void*)> ptr(stbi_load_from_memory(file.data(),file.size(),&w,&h,&n,4),stbi_image_free);
    if (!ptr) return 0;
    U surf = g.surface(w,h,32);
    if (!surf) return 0;
    const uint8_t *rgb = ptr.get();
    U dest = g.read(surf+20);
    for (int i=0; i<w*h; ++i,rgb+=4)
        g.write(dest+4*i,((n==4 || n==2 ? U(rgb[3]) : 0u)<<24) | (rgb[0]<<16) | (rgb[1]<<8) | rgb[2]);
    if (n==4 || n==2) {
        g.write(surf,Alpha);
        g.write(g.read(surf+4)+28,0xff000000);
    }
    return surf;
}
}

U Guest::surface(U w, U h, U bpp, U source, U pixels) {
    if (!w || !h || w > 2048 || h > 2048) return 0;
    if (source && !valid(source,40)) return 0;
    if (source) bpp = read(source+4,1);
    if (!bpp) bpp = 16;
    if (bpp != 16 && bpp != 24 && bpp != 32) return 0;
    U pitch = (w*(bpp/8)+3)&~3u;
    U address = alloc(104 + (pixels ? 0 : pitch*h));
    if (!address) return 0;
    U format = address + 64;
    write(address+4,format);
    write(address+8,w); write(address+12,h);
    write(address+16,pitch); write(address+20,pixels ? pixels : address+104);
    write(address+36,w,2); write(address+38,h,2);
    write(address+56,1);
    if (source) std::memmove(at(format),at(source),40);
    else {
        write(format+4,bpp,1); write(format+5,bpp/8,1);
        write(format+6,bpp == 16 ? 0x08030203 : 0x08000000);
        write(format+10,bpp == 16 ? 0x050b : 0x0810);
        write(format+16,bpp == 16 ? 0xf800 : 0xff0000);
        write(format+20,bpp == 16 ? 0x7e0 : 0xff00);
        write(format+24,bpp == 16 ? 0x1f : 0xff);
        write(format+36,255,1);
    }
    return address;
}
void Guest::display(U surface) {
    Surface pic;
    if (!pic.inspect(*this,surface)) { fail("Invalid SDL display surface"); return; }
    for (U y=0; y<Height; ++y) for (U x=0; x<Width; ++x) {
        U v = pic.fmt.unpack(pic.pixel(x*pic.w/Width,y*pic.h/Height));
        write(Screen+(y*Width+x)*4,v | 0xff000000);
    }
    ++s.flips;
    yield();
}

U Guest::video(Name name, const U *a) {
    // A touch screen has no hardware cursor. Keep SDL's opaque cursor
    // selection in guest RAM for ports that save and restore it.
    constexpr U cursor=Input+4096;
    if (name=="SDL_CreateCursor") {
        U w=a[2], h=a[3];
        if (!w || w>256 || w%8 || !h || h>256 || a[4]>=w || a[5]>=h) return 0;
        U bytes=w*h/8;
        if (!valid(a[0],bytes) || !valid(a[1],bytes)) return 0;
        U id=alloc(8+2*bytes);
        if (!id) return 0;
        write(id,w|(h<<16));
        write(id+4,a[4]|(a[5]<<16));
        std::memcpy(at(id+8),at(a[0]),bytes);
        std::memcpy(at(id+8+bytes),at(a[1]),bytes);
        return id;
    }
    if (name=="SDL_GetCursor") return read(cursor) ? read(cursor) : cursor+4;
    if (name=="SDL_SetCursor") {
        if (a[0]) write(cursor,a[0]);
        return 0;
    }
    if (name=="SDL_FreeCursor") {
        if (a[0]==read(cursor)) write(cursor,0);
        release(a[0]);
        return 0;
    }
    if (name=="SDL_GetAppState") return 7;
    if (name=="SDL_WM_GrabInput") {
        // Only the guest window is visible to SDL. Never grab Android input.
        if (a[0]<=1) write(cursor+8,a[0]);
        return read(cursor+8)&1;
    }
    if (name=="SDL_WarpMouse") {
        s.mouse=(s.mouse&0x80000000u) | std::min(a[0],Width-1) | (std::min(a[1],Height-1)<<16);
        return 0;
    }
    if (name=="SDL_Init" || name=="SDL_InitSubSystem" || name=="SDL_Quit" || name=="SDL_WM_SetCaption" ||
            name=="SDL_ShowCursor" || name=="SDL_LockSurface" || name=="SDL_UnlockSurface" ||
            name=="SDL_JoystickClose" || name=="SDL_JoystickUpdate" ||
            name=="SDL_PumpEvents") return 0;
    if (name=="SDL_GetKeyState") {
        if (a[0]) write(a[0],323);
        return Input+256;
    }
    if (name=="SDL_GetError" || name=="SDL_GetKeyName") return Input+64;
    if (name=="SDL_WM_SetIcon") return 0;
    if (name=="SDL_FreeRW" || name=="SDL_FreeSurface") {
        if (a[0]!=s.screen) release(a[0]);
        return 0;
    }
    if (name=="SDL_SetVideoMode") return s.screen=surface(a[0],a[1],a[2]);
    if (name=="SDL_GetVideoSurface") return s.screen;
    if (name=="SDL_GetTicks") return s.ticks;
    if (name=="SDL_Delay") { sleepMicros(std::min(a[0],10000u)*1000); return 0; }
    if (name=="SDL_CreateRGBSurface") {
        U surf = surface(a[1],a[2],a[3]);
        if (surf && (a[4] || a[5] || a[6])) {
            U f = read(surf+4);
            for (U i=0;i<4;++i) {
                U mask = a[4+i];
                write(f+16+4*i,mask);
                write(f+6+i,8-std::min(8,__builtin_popcount(mask)),1);
                write(f+10+i,mask ? __builtin_ctz(mask) : 0,1);
            }
            if (a[7]) write(surf,Alpha);
        }
        return surf;
    }
    if (name=="SDL_RWFromMem" || name=="SDL_RWFromConstMem") {
        if (!valid(a[0],a[1]) || a[1] > (32u<<20)) return 0;
        U stream = alloc(8);
        if (stream) {
            write(stream,a[0]);
            write(stream+4,a[1]);
        }
        return stream;
    }
    if (name=="SDL_RWFromFile") return fileIndex(stringAt(a[0]));
    if (name=="SDL_LoadBMP_RW" || name=="IMG_Load_RW") {
        U picture=loadImage(*this,a[0]);
        if (a[1]) release(a[0]);
        return picture;
    }
    if (name=="IMG_Load") return loadImage(*this,fileIndex(stringAt(a[0])));
    if (name=="SDL_FillRect") {
        Surface dst;
        if (!dst.inspect(*this,a[0])) return ~0u;
        Rect r = rectangle(*this,a[1],dst.w,dst.h);
        for (int y=std::max(0,r.y);y<std::min(dst.h,r.y+r.h);++y)
            for (int x=std::max(0,r.x);x<std::min(dst.w,r.x+r.w);++x) dst.put(x,y,a[2]);
        return 0;
    }
    if (name=="SDL_UpperBlit" || name=="SDL_LowerBlit") return blit(*this,a[0],a[1],a[2],a[3]);
    if (name=="SDL_ConvertSurface" || name=="SDL_DisplayFormat" || name=="SDL_DisplayFormatAlpha") {
        Surface src;
        if (!src.inspect(*this,a[0])) return 0;
        U fmt = name=="SDL_ConvertSurface" ? a[1] : s.screen ? read(s.screen+4) : 0;
        if (name=="SDL_DisplayFormatAlpha") fmt = read(a[0]+4);
        U dst = surface(src.w,src.h,16,fmt);
        if (!dst || blit(*this,a[0],0,dst,0,true)) return 0;
        return dst;
    }
    if (name=="SDL_Flip" || name=="SDL_UpdateRect" || name=="SDL_UpdateRects") {
        display(a[0]);
        return 0;
    }
    if (name=="SDL_SetColorKey" || name=="SDL_SetAlpha") {
        if (!valid(a[0],60)) return ~0u;
        U format = read(a[0]+4);
        if (!valid(format,40)) return ~0u;
        U bit = name=="SDL_SetAlpha" ? Alpha : Key;
        write(a[0],(read(a[0])&~bit)|(a[1]&bit));
        if (bit==Key) write(format+32,a[2]); else write(format+36,a[2],1);
        return 0;
    }
    if (name=="SDL_MapRGB" || name=="SDL_MapRGBA") {
        PixelFormat fmt;
        if (!fmt.inspect(*this,a[0])) return 0;
        U alpha = name=="SDL_MapRGB" ? 255 : a[4];
        return fmt.rgb((alpha<<24)|((a[1]&255)<<16)|((a[2]&255)<<8)|(a[3]&255));
    }
    if (name=="SDL_NumJoysticks" || name=="SDL_JoystickEventState") return 1;
    if (name=="SDL_JoystickOpen") return a[0] ? 0 : Input;
    if (name=="SDL_JoystickNumAxes") return model==Caanoo ? 2 : 0;
    if (name=="SDL_JoystickNumButtons") return model==Caanoo ? 11 : 19;
    if (name=="SDL_JoystickGetButton") return a[1] < 19 ? (s.buttons>>a[1])&1 : 0;
    if (name=="SDL_JoystickGetAxis") return a[1]<2 ? U(int16_t(s.axes>>(16*a[1]))) : 0;
    if (name=="SDL_GetMouseState") {
        U position=s.mouse;
        if (a[0]) write(a[0],position&65535);
        if (a[1]) write(a[1],(position>>16)&32767);
        return position>>31;
    }
    if (name=="SDL_PushEvent") {
        if (!valid(a[0],SdlEventBytes) || s.eventCount>=64) return ~0u;
        auto &event = s.events[s.eventCount++];
        event = {};
        std::memcpy(event.bytes,at(a[0]),SdlEventBytes);
        return 0;
    }
    if (name=="SDL_PollEvent" || name=="SDL_WaitEvent") {
        if (!s.eventCount) {
            if (name=="SDL_PollEvent" || inCallback) return 0;
            suspend(1,true);
            return a[0];
        }
        if (valid(a[0],SdlEventBytes)) {
            std::memcpy(at(a[0]),s.events[0].bytes,SdlEventBytes);
            std::memmove(s.events,s.events+1,--s.eventCount*sizeof(Event));
        }
        return 1;
    }
    fail("Unsupported display call: "+std::string(name));
    return 0;
}
}
