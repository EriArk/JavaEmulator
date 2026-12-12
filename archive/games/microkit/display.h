// SPDX-License-Identifier: MIT
// Tiny Arcade: draw at the guest's pixel resolution, with no external assets.
#include <stdint.h>
enum { LEFT=1, RIGHT=2, UP=4, DOWN=8, A=16, B=32 };
#ifdef __AVR__
#include <avr/io.h>
#include <avr/pgmspace.h>
#include <util/delay.h>
#ifdef __AVR_ATmega32U4__
#define W 128
#define H 64
#define DC PORTD
#define DB 4
static uint8_t keys(void) {
    uint8_t f=~PINF;
    return ((f>>5)&1) | ((f>>5)&2) | ((f>>5)&4) | ((f>>1)&8)
        | ((~PINE>>2)&16) | (((uint8_t)~PINB<<1)&32);
}
#else
#define W 84
#define H 48
#define DC PORTC
#define DB 2
static uint8_t keys(void) {
    uint8_t b=~PINB,d=~PIND;
    return (b&1) | ((d>>6)&2) | ((b<<1)&4) | ((d>>3)&8) | (d&16) | ((d<<3)&32);
}
#endif
static uint8_t pixels[W*H/8];
static void put(int x,int y,int color) {
    uint8_t *p=pixels+(y>>3)*W+x;
    if(color) *p|=1<<(y&7); else *p&=~(1<<(y&7));
}
static void send(uint8_t value) {
    SPDR=value;
    while(!(SPSR & (1<<SPIF))) {}
}
static void init(void) {
#ifdef __AVR_ATmega32U4__
    DDRB=7; PORTB=16; DDRD=0xd0; PORTD=0;
    PORTF=0xf0; PORTE=64;
    _delay_ms(5); PORTD=128;
    const uint8_t setup[]={0xae,0xd5,0x80,0xa8,63,0xd3,0,0x40,0x8d,0x14,0x20,0,
        0xa1,0xc8,0xda,0x12,0x81,0xb0,0xd9,0xf1,0xdb,0x40,0xa4,0xa6,0xaf};
#else
    DDRB=0x2c; PORTB=7; DDRD=0x20; PORTD=0xd4;
    DDRC=7; PORTC=8; _delay_ms(5); PORTC=9;
    const uint8_t setup[]={0x21,0xbb,4,0x14,0x20,0x0c};
#endif
    SPCR=(1<<SPE)|(1<<MSTR);
    SPSR=1;
    for(unsigned i=0;i<sizeof(setup);i++) send(setup[i]);
}
static void present(void) {
    DC&=~(1<<DB);
#ifdef __AVR_ATmega32U4__
    send(0x21);send(0);send(W-1);send(0x22);send(0);send(7);
#else
    send(0x80);send(0x40);
#endif
    DC|=1<<DB;
    for(unsigned i=0;i<sizeof(pixels);i++) {send(pixels[i]); pixels[i]=0;}
    _delay_ms(38);
}
#else
// Pokitto LPC11U68. A half-size RGB332 buffer fits in main SRAM.
#define W 110
#define H 88
#define IO(n) (*(volatile uint32_t *)(0xa0000000u+(n)))
#define PORT(n) IO(0x2100+4*(n))
static uint8_t pixels[W*H];
static void put(int x,int y,int color) { pixels[y*W+x]=color; }
static uint8_t keys(void) {
    unsigned p=PORT(1);
    return ((p>>25)&1)|((p>>6)&2)|((p>>11)&4)|(p&8)|((p>>5)&16)|((p<<1)&32);
}
static void writeBus(unsigned value) {
    PORT(2)=value<<3; IO(0x2284)=4096; IO(0x2204)=4096;
}
static void reg(unsigned command,unsigned data) {
    PORT(0)=128;writeBus(command);PORT(0)=132;writeBus(data);
}
static void init(void) {
    IO(0x2000)=132;IO(0x2004)=4097;IO(0x2008)=0x7fff8;
    PORT(1)=1;
    reg(3,0x1038);reg(0x37,0);reg(0x36,175);reg(0x39,0);reg(0x38,219);
    reg(7,0x1017);
}
static void present(void) {
    reg(0x20,0);reg(0x21,0);PORT(0)=128;writeBus(0x22);PORT(0)=132;
    for(int y=0;y<176;y++) for(int x=0;x<W;x++) {
        unsigned c=pixels[(y>>1)*W+x];
        unsigned rgb=((c&224)<<8)|((c&28)<<6)|((c&3)<<3);
        writeBus(rgb);writeBus(rgb);
        if(y&1) pixels[(y>>1)*W+x]=0;
    }
}
void start(void);
__attribute__((section(".vectors"),used))
const uintptr_t vectors[16]={0x10008000,(uintptr_t)start};
#endif
static void box(int x,int y,int w,int h,int c) {
    for(int j=y;j<y+h;j++) if((unsigned)j<H)
        for(int i=x;i<x+w;i++) if((unsigned)i<W) put(i,j,c);
}
static void rim(int x,int y,int w,int h,int c) {
    box(x,y,w,1,c);box(x,y+h-1,w,1,c);box(x,y,1,h,c);box(x+w-1,y,1,h,c);
}
static void label(int x,int y,const char *text,int scale) {
    static const uint16_t letters[]={
        0x7b6f,0x2c97,0x73e7,0x73cf,0x5bc9,0x79cf,0x79ef,0x7249,0x7bef,0x7bcf,
        0x2bed,0x6bae,0x7927,0x6b6e,0x79e7,0x79e4,0x796f,0x5bed,0x7497,0x124e,
        0x5bad,0x4927,0x5fed,0x5ffd,0x7b6f,0x7be4,0x7b7b,0x6bad,0x79cf,0x7492,
        0x5b6f,0x5b6a,0x5bfd,0x5aad,0x5a92,0x72a7};
    while(*text) {
        int c=*text++;
        if(c!=' ') {
            unsigned glyph=letters[c>='A'?c-'A'+10:c-'0'];
            for(int row=0;row<5;row++) for(int col=0;col<3;col++,glyph<<=1) if(glyph&16384)
                box(x+col*scale,y+row*scale,scale,scale,255);
        }
        x+=4*scale;
    }
}
static void number(int x,int y,volatile int value) {
    unsigned tens=0;
    while(value>=100) value-=100;
    while(value>=10) { value-=10; tens++; }
    char buf[]={48+tens,48+value,0};
    label(x,y,buf,1);
}
