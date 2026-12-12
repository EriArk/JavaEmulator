// SPDX-License-Identifier: MIT
#include "../microkit/display.h"
static void card(int x,int y,int kind) {
    const unsigned char colors[]={228,31,254,143,56,241};
    box(x,y,22,22,colors[kind]);rim(x,y,22,22,255);
    for(int i=0;i<=kind;i++)
        box(x+4+(i&1)*8,y+4+(i>>1)*6,5,3,0);
}
void start(void) {
    init();
    for(int i=0;i<W*H;i++)pixels[i]=0;
    uint8_t deck[12];
    unsigned rng=74;
    int prev=0;
    for(;;) {
        for(int i=0;i<12;i++)deck[i]=i/2;
        for(int i=0;i<12;i++) {
            rng=rng*1664525+1013904223;
            int j=((rng>>16)*12)>>16;
            uint8_t temp=deck[i];deck[i]=deck[j];deck[j]=temp;
        }
        int sel=0,first=-1,second=-1,found=0,tries=0;
        for(;;) {
            int held=keys(),k=held&~prev;prev=held;
            if(found==4095 && (k&A))break;
            if(k&LEFT)sel=(sel+11);
            if(k&RIGHT)sel++;
            if(k&UP)sel+=8;
            if(k&DOWN)sel+=4;
            if(sel>=12)sel-=12; if(sel>=12)sel-=12;
            if(second>=0 && k)first=second=-1;
            if((k&A)&&!(found&(1<<sel))&&sel!=first) {
                if(first<0)first=sel;
                else {
                    tries++;
                    if(deck[first]==deck[sel]) {
                        found|=(1<<sel)|(1<<first);first=-1;
                    } else second=sel;
                }
            }
            label(4,1,found==4095?"SOLVED   A NEXT":"PETAL PAIRS",1);number(80,1,tries);
            for(int i=0;i<12;i++) {
                int x=4+27*(i&3),y=10+26*(i>>2);
                if((found&(1<<i)) || first==i || second==i)card(x,y,deck[i]);
                else {
                    box(x,y,22,22,39);rim(x+2,y+2,18,18,79);
                    box(x+9,y+6,4,10,147);box(x+6,y+9,10,4,147);
                }
                if(i==sel){rim(x-2,y-2,26,26,252);rim(x-1,y-1,24,24,252);}
            }
            present();
        }
    }
}
