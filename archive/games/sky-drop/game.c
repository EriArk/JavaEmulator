// SPDX-License-Identifier: MIT
#include "../microkit/display.h"
int main(void) {
    init();
    int basket=58,x=59,y=10,score=0,lives=3,bad=0,wait=1,last=0;
    uint8_t rng=13;
    for(;;) {
        int k=keys();
        if(k&A && !(last&A) && wait) {
            score=0;lives=3;wait=bad=0;basket=58;x=59;y=10;
        }
        last=k;
        for(int i=1;i<17;i++) put(i*7,(i*i%37)+11,1);
        if(wait) {
            label(33,16,"SKY DROP",2);label(49,36,"A START",1);
            if(!lives) { label(44,47,"SCORE",1);number(70,47,score); }
        } else {
            if((k&LEFT)&&basket>3) basket-=3;
            if((k&RIGHT)&&basket<W-22) basket+=3;
            y+=1+(score>=6)+(score>=15);
            if(y>=52) {
                int caught=x>=basket-3 && x<=basket+19;
                if(caught!=bad) score++; else if(!--lives) wait=1;
                rng=rng*73+41;x=6+rng%114;y=10;bad=(rng&3)==0;
            }
            label(3,1,"CATCH",1);number(28,1,score);
            for(int i=0;i<lives;i++) rim(119-i*8,1,6,5,1);
        }
        if(bad) {box(x-3,y-3,7,7,1);box(x-1,y-1,3,3,0);}
        else {box(x-4,y,9,1,1);box(x,y-4,1,9,1);box(x-1,y-1,3,3,1);}
        box(basket,57,17,2,1);box(basket+2,59,13,4,1);
        for(int i=3;i<15;i+=3) box(basket+i,59,1,3,0);
        present();
    }
}
