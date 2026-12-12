// SPDX-License-Identifier: MIT
#include "../microkit/display.h"
static void flip(uint16_t *mask,int i) {
    uint16_t b=1u<<i;
    *mask^=b^(b<<4)^(b>>4)^((b&0x7777)<<1)^((b&0xeeee)>>1);
}
int main(void) {
    init();
    int prev=0,x=1,y=1,level=1;
    uint16_t puzzle=0;
    flip(&puzzle,5);flip(&puzzle,15);
    uint16_t board=puzzle;
    uint8_t seed=38;
    for(;;) {
        int held=keys(),k=held&~prev;prev=held;
        if(board) {
            x=(x+!!(k&RIGHT)-!!(k&LEFT))&3;
            y=(y+!!(k&DOWN)-!!(k&UP))&3;
            if(k&A) flip(&board,y*4+x);
            if(k&B) board=puzzle;
        } else if(k&A) {
            level++;puzzle=0;
            for(int i=0;i<3+level%7;i++){seed=seed*29+17;flip(&puzzle,seed>>4);}
            if(!puzzle)flip(&puzzle,7);
            board=puzzle;
        }
        for(int i=0;i<16;i++) {
            int px=3+i%4*11,py=3+i/4*11;
            rim(px,py,8,8,1);
            if(board&(1u<<i)) box(px+2,py+2,4,4,1);
        }
        rim(2+x*11,2+y*11,10,10,1);
        label(50,4,"LAMPS",1);number(74,4,level);
        label(50,17,board?"ALL OFF":"CLEAR",1);
        label(50,29,board?"A FLIP":"A NEXT",1);label(50,39,"B RESET",1);
        present();
    }
}
