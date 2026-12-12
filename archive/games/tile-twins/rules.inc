// SPDX-License-Identifier: MIT
String help="Find eight pairs";
int[] map,colors={rose,gold,mint,blue};
int first,second,pos,found;
void reset(){
    map=new int[]{1,3,5,6,4,7,3,8,6,2,8,1,5,4,2,7};
    pos=found=0;first=second=-1;
}
void play(int dx,int dy){
    if(second>=0)first=second=-1;
    pos=wrap(pos%4+dx,4)+4*wrap(pos/4+dy,4);
    if(dx!=0||dy!=0||map[pos]==0||pos==first)return;
    if(first<0)first=pos;
    else{
        score++;
        if(map[pos]==map[first]){
            map[pos]=map[first]=0;first=-1;
            if(++found==8)result="Clear! OK: retry";
        }else second=pos;
    }
}
void draw(Graphics g){
    for(int i=0;i<16;i++){
        int x=i%4*25,y=i/4*25;
        if(i==pos)box(g,x,y,24,24,gold);
        box(g,x+2,y+2,20,20,map[i]==0?night:tile);
        if(map[i]==0)continue;
        if(i==first||i==second){
            box(g,x+5,y+5,14,14,colors[(map[i]-1)%4]);
            if(map[i]>4)box(g,x+9,y+9,6,6,night);
        }else{
            box(g,x+6,y+10,12,4,blue);
            box(g,x+10,y+6,4,12,mint);
        }
    }
}
