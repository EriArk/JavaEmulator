// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
namespace gph {
// Interpret the original board's display registers in guest memory. The
// physical offsets have no relationship to the Android address space.
namespace {
U translate(uint64_t physical, U bytes) {
    if (physical<VideoBase || physical+bytes>VideoBase+RamEnd-Vram) return 0;
    return Vram+U(physical)-VideoBase;
}
}

U Guest::mapDevice(U fd,U offset,U length) {
    if (!length) return U(-22);
    if (fd==DeviceFd && length<=0x20000 && offset==0xc0000000) return Io;
    if (fd==DeviceFd && length<=0x1000 && offset==0xe0020000) return Blitter;
    if (model!=F100) return U(-22);
    if (fd!=DeviceFd && fd!=FrameFd) return U(-9);
    U p=translate(offset+(fd==FrameFd ? uint64_t(FrameBase) : 0),length);
    if (!p) return U(-22);
    s.scanout=1;
    return p;
}

U Guest::deviceCommand(U fd,U command,U data) {
    if (model!=F100) return U(-25);
    if (fd==MixerFd && ((command>>8)&255)=='M') {
        if (!valid(data,4)) return U(-14);
        if (!(command&0x40000000)) write(data,0x6464);
        return 0;
    }
    if (fd==SoundFd && ((command>>8)&255)=='P') {
        U op=command&255;
        if (!op) { s.queued=s.dspPhase=0; return 0; }
        if (op==1 || op==8 || op==14) return 0;
        if (!valid(data,4)) return U(-14);
        U n=read(data);
        switch (op) {
        case 2: s.dspRate=std::clamp(n,4000u,96000u); n=s.dspRate; break;
        case 3: s.dspChannels=n ? 2 : 1; break;
        case 4: n=s.fragment; break;
        case 5: if (n==8 || n==16) s.dspFormat=n;
                n=s.dspFormat; break;
        case 6: s.dspChannels=n==1 ? 1 : 2; n=s.dspChannels; break;
        case 10: s.fragment=1u<<std::clamp(n&65535,6u,15u); break;
        case 11: n=8|16; break;
        case 12:
            if (!valid(data,16)) return U(-14);
            n=(AudioCapacity-s.queued)/s.fragment;
            write(data+4,AudioCapacity/s.fragment);
            write(data+8,s.fragment);
            write(data+12,AudioCapacity-s.queued);
            break;
        case 15: n=0; break;
        case 23: n=s.queued; break;
        default: return U(-25);
        }
        write(data,n);
        return 0;
    }
    if (fd!=FrameFd) return U(-25);
    if (command==0x4602) { // FBIOGET_FSCREENINFO
        if (!valid(data,68)) return U(-14);
        std::memset(at(data),0,68);
        copyString(data,"MMSP2",16);
        write(data+16,FrameBase);
        write(data+20,4u<<20);
        write(data+32,2);
        write(data+38,1,2);
        write(data+44,Width*2);
        return 0;
    }
    if (command==0x4600) { // FBIOGET_VSCREENINFO
        if (!valid(data,160)) return U(-14);
        std::memset(at(data),0,160);
        U format[]={Width,Height,Width,Height*3,0,0,16,0,11,5,0,5,6,0,0,5,0};
        std::memcpy(at(data),format,sizeof(format));
        return 0;
    }
    if (command==0x4601 || command==0x4606) {
        if (!valid(data,160)) return U(-14);
        if (read(data)!=Width || read(data+4)!=Height || read(data+24)!=16 ||
            read(data+16) || read(data+20)>Height*2) return U(-22);
        U page=FrameBase+read(data+20)*Width*2;
        write(Io+0x2912,page);
        write(Io+0x290c,Width*2,2);
        return 0;
    }
    if (command==0x4611) return 0; // FBIOBLANK
    return U(-25);
}

void Guest::blitter() {
    auto reg=[this](U n) {return read(Blitter+n*4);};
    U size=reg(11), w=size&2047, h=(size>>16)&2047;
    U bpp=reg(0)&32 ? 2 : 1, bytes=w*bpp;
    U control=reg(12), fill=reg(10), srcStride=reg(5), dstStride=reg(2);
    bool copy=reg(3)&128;
    U dest=(reg(1)&~3u)+((reg(0)>>3)&3);
    U source=(reg(4)&~3u)+((reg(3)>>3)&3);
    for (U y=0; y<h && bytes; ++y) {
        U dst=translate(dest+uint64_t(y)*dstStride,bytes);
        U src=copy ? translate(source+uint64_t(y)*srcStride,bytes) : 0;
        if (!dst || (copy && !src)) break;
        if (copy && !(control&0x800)) std::memmove(at(dst),at(src),bytes);
        else for (U i=0; i<bytes; i+=bpp) {
            U pixel=copy ? little(at(src+i),bpp) : fill;
            if (!copy || pixel!=(control>>16)) std::memcpy(at(dst+i),&pixel,bpp);
        }
    }
    write(Blitter+52,0);
}

void Guest::hardwareFrame() {
    U stride=read(Io+0x290c,2), page=read(Io+0x2912);
    if (!page) page=FrameBase;
    if (!stride) stride=Width*2;
    U address=translate(page,(Height-1)*stride+Width*2);
    if (stride<Width*2 || !address) return;
    bool fresh=false;
    for (U y=0; y<Height; ++y) for (U x=0; x<Width; ++x) {
        U pixel=little(at(address+y*stride+2*x),2);
        U color=0xff000000|((pixel>>11)*255/31<<16)|(((pixel>>5)&63)*255/63<<8)|(pixel&31)*255/31;
        U dest=Screen+4*(y*Width+x);
        if (color!=little(at(dest))) {
            std::memcpy(at(dest),&color,4);
            fresh=true;
        }
    }
    if (fresh) ++s.flips;
}
}
