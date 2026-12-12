// SPDX-License-Identifier: MIT
#include "../microkit/display.h"
void start(void) {
    init();
    for(int i=0;i<W*H;i++) pixels[i]=0;
    unsigned seed=91;
    int y=35,gate=68,hole=20,score=0,wait=1,last=0;
    for(;;) {
        int k=keys();
        if((k&A)&&!last&&wait) { y=35;gate=103;hole=23;score=0;wait=0; }
        last=k&A;
        if(!wait) {
            if((k&UP)&&y>13)y-=2;
            if((k&DOWN)&&y<78)y+=2;
            gate-=1+(score>6);
            if(gate<26 && gate>9 && (y<hole || y+7>hole+29)) wait=1;
            if(gate< -8) {
                gate=109;score++;seed=seed*1664525+1013904223;
                hole=13+(seed>>27);
            }
        }
        for(int i=0;i<10;i++) box(0,8*i+11,W,1,5);
        for(int i=0;i<12;i++) box(i*10,11,1,H,5);
        label(3,2,"PRISM PASS",1);number(80,2,score);
        box(gate,11,8,hole-11,198);box(gate,hole+29,8,H,198);
        box(gate-1,hole-2,10,2,252);box(gate-1,hole+29,10,2,252);
        box(10,y+2,7,3,244);box(16,y,6,7,31);box(22,y+2,4,3,255);
        if(wait) {
            box(20,44,70,28,2);rim(20,44,70,28,30);
            label(28,49,"A START",2);label(30,63,"UP DOWN STEER",1);
        }
        present();
    }
}
