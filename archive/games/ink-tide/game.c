// SPDX-License-Identifier: MIT
#include "../microkit/colour.h"
void start(void) {
    init();
    const int ink[]={227,28,31,248,113};
    int cells[64],pick=1,turns=0,won=0,reset=1;
    unsigned seed=89;
    for(;;) {
        int k=edge();
        if(reset||(k&B)||(won&&(k&A))){
            for(int i=0;i<64;i++){seed=seed*1664525+1013904223;cells[i]=(seed>>29)>4?0:seed>>29;}
            reset=turns=won=0;
        } else if((k&A)&&pick!=cells[0]){
            int old=cells[0];cells[0]=-1;
            for(int pass=0;pass<64;pass++)for(int i=0;i<64;i++)if(cells[i]==old&&
                ((i>=8&&cells[i-8]<0)||(i<56&&cells[i+8]<0)||((i&7)&&cells[i-1]<0)||((i&7)!=7&&cells[i+1]<0)))cells[i]=-1;
            won=1;turns++;
            for(int i=0;i<64;i++){if(cells[i]<0)cells[i]=pick;if(cells[i]!=pick)won=0;}
        }
        if(k&LEFT)pick=pick?pick-1:4;
        if(k&RIGHT)pick=pick==4?0:pick+1;
        box(0,0,W,H,5);label(4,3,"INK TIDE",2);number(102,6,turns);
        for(int i=0;i<64;i++)box(20+10*(i&7),17+10*(i>>3),9,9,ink[cells[i]]);
        rim(19,16,11,11,255);
        for(int i=0;i<5;i++)box(17+i*18,101,14,9,ink[i]);
        rim(15+pick*18,99,18,13,255);label(25,114,won?"CLEAR  A NEXT":"A FLOOD  B NEW",1);present();
    }
}
