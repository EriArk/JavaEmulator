// SPDX-License-Identifier: MIT
#include "../microkit/display.h"
int main(void) {
    init();
    int x=2,w=42,speed=2,left[8]={43},width[8]={42},n=1,score=0,last=0;
    for(;;) {
        int k=keys();
        if(k&A && !last) {
            if(!w) { n=1;left[0]=43;width[0]=w=42;x=2;score=0; }
            else {
                int a=x>left[n-1]?x:left[n-1],b=x+w;
                if(b>left[n-1]+width[n-1]) b=left[n-1]+width[n-1];
                if(b<=a) w=0;
                else {
                    if(n==8) {for(int i=1;i<8;i++){left[i-1]=left[i];width[i-1]=width[i];} n--;}
                    left[n]=a;width[n++]=w=b-a;score++;speed=2+score/8;if(speed>6)speed=6;x=1;
                }
            }
        }
        last=k&A;
        label(3,2,"STEP TOWER",1);number(115,2,score);
        for(int i=0;i<n;i++) {
            int y=59-i*6;
            box(left[i],y,width[i],5,1);
            for(int j=2;j<width[i]-1;j+=5) box(left[i]+j,y+1,2,2,0);
        }
        if(w) {
            rim(x,59-n*6,w,5,1);
            x+=speed;
            if(x<0 || x+w>W) {speed=-speed;x+=speed;}
            if(!score) label(35,25,"A DROP ON BASE",1);
        } else label(43,10,"A RETRY",1);
        present();
    }
}
