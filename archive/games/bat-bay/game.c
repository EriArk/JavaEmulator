// SPDX-License-Identifier: MIT
#include "../microkit/colour.h"
void start(void) {
    init();
    int paddle=38,x=47,y=52,dx=1,dy=-1,hits=0,playing=0;
    for(;;) {
        int k=keys();
        if((k&LEFT)&&paddle>0)paddle-=2;
        if((k&RIGHT)&&paddle<76)paddle+=2;
        if(!playing) {
            x=paddle+9;y=53;
            if(k&A){playing=1;hits=0;dy=-1;}
        } else {
            x+=dx;y+=dy;
            if(x==0||x==93)dx=-dx;
            if(y==10)dy=1;
            if(y==54&&x>=paddle-2&&x<paddle+20) {
                dy=-1;hits++;dx=x<paddle+9?-1:1;
            }
            if(y>=62)playing=0;
        }
        box(0,0,W,H,5);label(3,2,"BAT BAY",1);number(81,2,hits);box(0,9,W,1,95);
        for(int i=0;i<8;i++)box(12*i,13,11,3,i&1?225:252);
        if(!playing)label(26,32,"A TO SERVE",1);
        box(paddle,57,20,3,91);box(x,y,3,3,252);present();
    }
}
