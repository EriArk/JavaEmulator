// SPDX-License-Identifier: MIT
#include "../microkit/colour.h"
// One crate, three docks. The player must walk around the crate to change axes.
void start(void) {
    init();
    const int startAt[]={22,12,31}, cargo[]={23,22,33}, dock[]={26,47,16};
    const int walls[]={34,24,35};
    int stage=0,reset=1,p=0,c=0,moves=0;
    for(;;) {
        int k=edge(),goal=dock[stage];
        if(c==goal&&(k&A)){stage=stage==2?0:stage+1;reset=1;goal=dock[stage];}
        if(reset||(k&B)){p=startAt[stage];c=cargo[stage];moves=reset=0;}
        int d=(k&RIGHT)?1:(k&LEFT)?-1:(k&DOWN)?10:(k&UP)?-10:0;
        int n=p+d,z=n==c?n+d:n;
        if(d&&c!=goal&&z>=11&&z<=48&&z!=19&&z!=20&&z!=29&&z!=30&&z!=39&&z!=40&&n!=walls[stage]&&z!=walls[stage]){
            if(n==c)c=z;
            p=n;moves++;
        }
        box(0,0,W,H,5);label(2,2,"DOCK PUSH",1);number(45,2,stage+1);number(68,2,moves);
        for(int y=1;y<=4;y++)for(int x=1;x<=8;x++){
            int i=y*10+x,l=x*9-5,t=y*9+3;
            box(l,t,8,8,i==walls[stage]?77:41);
            if(i==goal)rim(l,t,8,8,28);
            if(i==c){box(l+1,t+1,6,6,248);rim(l+2,t+2,4,4,161);}
            if(i==p){box(l+1,t+1,6,6,31);box(l+2,t+2,4,2,255);}
        }
        label(5,54,c==goal?"DOCKED  A NEXT":"PUSH TO GREEN  B",1);present();
    }
}
