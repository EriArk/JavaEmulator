// SPDX-License-Identifier: MIT
#include "../microkit/colour.h"
// Collect gems without crossing your own trail.
void start(void) {
    init();
    unsigned trail[6],seed=41;
    int x=5,y=3,reset=1,count=0,over=0;
    const unsigned gems[]={0x402,0x90,0x204,0x801,0x108,0x440};
    for(;;){
        int k=edge();
        if(reset||(k&A)){
            for(int i=0;i<6;i++)trail[i]=0;
            seed=seed*1664525+1013904223;
            x=5;y=3;trail[y]=1u<<x;reset=over=count=0;
        }
        int nx=x+!!(k&RIGHT)-!!(k&LEFT),ny=y+!!(k&DOWN)-!!(k&UP);
        if(!over&&(x!=nx||y!=ny)&&(unsigned)nx<12&&(unsigned)ny<6){
            if(trail[ny]&(1u<<nx))over=1;
            else{
                x=nx;y=ny;trail[y]|=1u<<x;
                if(gems[y]&(1u<<(seed>>31?11-x:x)))count++;
                if(count==12)over=1;
            }
        }
        box(0,0,W,H,5);label(1,1,"GEM TRAIL",1);number(82,1,count);
        for(int j=0;j<6;j++)for(int i=0;i<12;i++){
            int l=i*8,t=8+j*8;
            box(l,t,7,7,trail[j]&(1u<<i)?97:42);
            if(!(trail[j]&(1u<<i))&&(gems[j]&(1u<<(seed>>31?11-i:i)))){
                box(l+1,t+2,5,3,252);box(l+2,t+1,3,5,252);
            }
        }
        rim(8*x,8+8*y,7,7,255);
        label(3,57,over?(count==12?"CLEAR  A NEW":"BLOCKED  A NEW"):"GET ALL 12  A RESET",1);
        present();
    }
}
