// SPDX-License-Identifier: MIT
// Direct-boot cartridges for the emulated boards. No vendor SDK or firmware.
#include <stdint.h>
enum { DOWN=1, LEFT=2, RIGHT=4, UP=8, A=16, B=32 };
#define REG(x) (*(volatile uint32_t *)(x))
void start(void);
#ifdef PICO
#define W 120
#define H 120
// Boot2 runs from SRAM, then jumps to the linked Thumb entry in flash.
__asm__(".section .boot,\"ax\"\n.thumb\nldr r0,1f\nldr r1,[r0]\nmov sp,r1\nldr r1,[r0,#4]\nbx r1\n.align 2\n1: .word 0x10000100\n.space 240\n.text");
#define STACK 0x20040000
static unsigned pending;
static unsigned sample(void) {
    unsigned k=~REG(0xd0000004);
    return ((k>>20)&9)|((k>>21)&2)|((k>>19)&4)|((k>>14)&48);
}
static unsigned keys(void) {
    unsigned k=pending|sample();
    pending=0;
    return k;
}
static void init(void) {
    // Set the guest system clock to 96 MHz before streaming LCD frames.
    REG(0x40028000)=1; REG(0x40028008)=96;
    REG(0x4002800c)=(6<<16)|(2<<12); REG(0x40028004)=4;
    REG(0x4000803c)=1;
    REG(0x40008054)=(1<<11)|(3<<5); // Keep the USB peripheral clock ticking from XOSC.
    REG(0x4005802c)=0x20c; // enable watchdog timebase
    for (int n=16;n<24;n++) {
        REG(0x40014004+8*n)=5;
        REG(0x4001c004+4*n)=0x48;
    }
    // PIO0 SM0 drains paired pixels. The PicoSystem board samples OSR on pull.
    REG(0x50200048)=0x80a0;
    REG(0x502000cc)=14<<12;
    for (int n=1;n<15;n++) REG(0x50200048+4*n)=0xa042;
    REG(0x50200000)=1;
}
#else
#define STACK 0x20008000
#define PA(x) REG(0x41004400+(x))
#define PB(x) REG(0x41004480+(x))
#define SPI REG(0x42001828)
#ifdef TINY
#define W 96
#define H 64
static unsigned keys(void) {
    unsigned a=~PA(32),b=~PB(32);
    return ((b>>2)&3)|((b>>6)&4)|(a&8)|((a>>26)&48);
}
static void init(void) {
    PA(24)=1<<18;
    PA(20)=(1<<13)|(1<<12);
    SPI=0xa0;SPI=0;
    PA(24)=1<<12;
}
#else
#define W 80
#define H 64
static unsigned keys(void) {
    PB(24)=1<<22;PB(20)=8;
    (void)SPI;(void)SPI; // Discard the two pending display replies.
    SPI=0;
    while(!(REG(0x42001818)&4)) {}
    unsigned k=~SPI;
    PB(24)=8;PB(20)=1<<22;
    return k&63;
}
static void command(int cmd) { PB(20)=1<<23;SPI=cmd;PB(24)=1<<23; }
static void init(void) {
    REG(0x4200180c)=1;
    PA(24)=(1<<27)|(1<<25);PB(24)=8;
    command(0x36);SPI=0x68;
    command(0x3a);SPI=5;
    command(0x2a);SPI=0;SPI=0;SPI=0;SPI=159;
    command(0x2b);SPI=0;SPI=0;SPI=0;SPI=127;
}
#endif
#endif
__attribute__((section(".vectors"),used))
const uintptr_t vectors[16]={STACK,(uintptr_t)start};
static uint8_t pixels[H][W];
#define put(i,j,c) (pixels[j][i]=(c))
#include "draw.h"
static void present(void) {
#ifdef PICO
    for(int y=0;y<H*2;y++) for(int x=0;x<W;x+=2) {
        if(x==0)pending|=sample();
        unsigned c=0;
        for(int i=0;i<2;i++) {
            unsigned p=pixels[y>>1][x+i];
            c=c<<16|0xf000|((p&224)<<4)|((p&28)<<3)|((p&3)<<2);
        }
        while(REG(0x50200004)&0x10000) {}
        REG(0x50200010)=c;
    }
#elif defined(TINY)
    for(int y=0;y<H;y++) for(int x=0;x<W;x++) SPI=pixels[y][x];
    for(volatile int n=0;n<80000;n++) {}
#else
    command(0x2c);
    for(int y=0;y<H*2;y++) for(int x=0;x<W;x++) {
        unsigned c=pixels[y>>1][x];
        unsigned p=((c&224)<<8)|((c&28)<<6)|((c&3)<<3);
        SPI=p>>8;SPI=p;SPI=p>>8;SPI=p;
    }
#endif
}
static int edge(void) {
    static unsigned last;
    unsigned k=keys(),fresh=k&~last;
    last=k;
    return fresh;
}
