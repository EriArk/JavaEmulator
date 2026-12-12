// SPDX-License-Identifier: MIT
#include "../microkit/colour.h"
static int distance(int i) {return i<0?-i:i;}
void start(void){
    init();
    const int px[]={60,76,90,99,102,99,90,76,60,44,30,21,18,21,30,44};
    const int py[]={20,23,32,46,62,78,92,101,104,101,92,78,62,46,32,23};
    int current=0,target=4,hits=0,lives=3,tick=0,dir=1;
    for(;;){
        int k=edge();
        if(!lives){
            if(k&A){lives=3;hits=current=tick=0;target=4;}
        }else{
            if(k&A){
                int diff=distance(current-target);
                if(diff<2||diff==15){target=(target+5+(hits&3))&15;hits++;dir=-dir;}
                else lives--;
            }
            if(++tick>=(hits<5?4:2)){tick=0;current=(current+dir)&15;}
        }
        box(0,0,W,H,5);label(3,3,"ORBIT STOP",1);number(101,3,hits);
        for(int n=0;n<16;n++){
            int diff=distance(n-target);
            box(px[n]-4,py[n]-4,9,9,(diff<2||diff==15)?28:42);
        }
        rim(px[current]-6,py[current]-6,13,13,255);
        for(int i=0;i<lives;i++)box(45+i*11,48,7,7,227);
        label(36,62,lives?"A ON GREEN":"A TO RETRY",1);
        label(39,76,"SCORE",1);number(70,76,hits);
        present();
    }
}
