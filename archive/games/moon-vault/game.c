// SPDX-License-Identifier: MIT
#include "../microkit/display.h"
int main(void) {
    init();
    int last=0,run=0,x=72,y=0,v=0,score=0;
    for(;;) {
        int k=keys();
        if((k&A)&&!last) {
            if(!run) {run=1;x=79;y=0;score=0;v=0;}
            else if(!y) v=6;
        }
        last=k&A;
        if(run) {
            y+=v;if(y>0) v--;else y=v=0;
            x-=2+(score>5);
            if(x<19 && x>6 && y<7) run=0;
            if(x< -6){score++;x=84+(score*29)%31;}
        }
        label(2,1,"MOON VAULT",1);number(74,1,score);
        for(int i=0;i<9;i++) put(5+i*9,10+(i*13)%16,1);
        box(63,10,9,9,1);box(61,9,8,7,0);
        box(0,41,84,2,1);
        for(int i=0;i<84;i+=7)box(i,45,4,1,1);
        rim(11,30-y,8,7,1);box(14,32-y,5,2,1);
        box(12,37-y,5,4,1);box(10,37-y,1,3,1);
        box(x,35,6,6,1);box(x+1,33,3,3,1);
        if(!run)label(22,28,"A START",1);
        present();
    }
}
