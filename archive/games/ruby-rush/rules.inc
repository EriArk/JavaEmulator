// SPDX-License-Identifier: MIT
String help="Mine the rubies";
int pos,rock,turn;
int[] rubies;
void reset(){rubies=new int[]{4,20,24,12,2,15};pos=0;rock=19;turn=0;}
void play(int dx,int dy){
    int x=pos%5+dx,y=pos/5+dy;
    if(x>=0&&y>=0&&x<5&&y<5)pos=x+y*5;
    if(pos==rock){result="Caught. OK: retry";return;}
    if(pos==rubies[score]){
        if(++score==6){result="Rich! OK: retry";return;}
    }
    if(++turn%2!=0)return;
    int rx=rock%5,ry=rock/5;
    if(rx!=pos%5)rx+=rx<pos%5?1:-1;
    else ry+=ry<pos/5?1:-1;
    rock=ry*5+rx;
    if(rock==pos)result="Caught. OK: retry";
}
void draw(Graphics g){
    for(int i=0;i<25;i++){
        int x=i%5*20,y=i/5*20;
        box(g,x+1,y+1,18,18,tile);
        if(score<6&&i==rubies[score]){
            box(g,x+4,y+7,12,6,rose);box(g,x+7,y+4,6,12,rose);
        }
        if(i==rock){box(g,x+3,y+4,14,12,blue);box(g,x+6,y+8,8,3,night);}
        if(i==pos)box(g,x+5,y+5,10,10,gold);
    }
}
