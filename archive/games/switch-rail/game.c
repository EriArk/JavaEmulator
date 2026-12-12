// SPDX-License-Identifier: MIT
#include "../microkit/colour.h"
void start(void) {
    init();
    int lane=1,wall=65,gap=1,score=0,live=0;
    unsigned seed=3;
    for(;;){
        int k=edge();
        if(!live&&(k&A)){live=1;lane=gap=1;score=0;wall=70;}
        if(live){
            if((k&UP)&&lane) lane--;
            if((k&DOWN)&&lane<2) lane++;
            wall-=score>=8?3:2;
            if(wall<17&&wall>7&&gap!=lane)live=0;
            if(wall<=0){wall=75;score++;seed=seed*1664525+1013904223;gap=seed>>31?1:((seed>>29)&2);}
        }
        box(0,0,W,H,5);label(3,2,"SWITCH RAIL",1);number(66,2,score);
        for(int n=0;n<3;n++){
            int y=15+n*17;
            for(int i=0;i<80;i+=6)box(i,y-1,2,8,37);
            box(0,y,W,1,78);box(0,y+5,W,1,78);
            if(gap!=n){box(wall,y-3,5,12,225);box(wall+1,y,3,2,252);}
        }
        box(7,14+lane*17,10,8,31);box(12,15+lane*17,4,3,255);
        if(!live){box(20,26,40,13,65);label(26,30,"A START",1);}
        present();
    }
}
