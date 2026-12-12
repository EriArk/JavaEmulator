// SPDX-License-Identifier: MIT
String help="Catch the pink one";
int target,pos,tries;
void reset(){target=5;pos=4;tries=0;}
void play(int x,int y){
    if(x!=0||y!=0)pos=wrap(pos%3+x,3)+3*wrap(pos/3+y,3);
    else{
        if(pos==target)score++;
        target=(target*4+1)%9;
        if(++tries==12)result="Done! OK: retry";
    }
}
void draw(Graphics g){
    for(int i=0;i<9;i++){
        int x=i%3*33,y=i/3*33;
        box(g,x,y,31,31,i==pos?gold:tile);
        box(g,x+3,y+3,25,25,night);
        int c=i==target?rose:blue;
        box(g,x+6,y+10,19,15,c);
        box(g,x+9,y+7,13,5,c);
        box(g,x+9,y+13,3,4,night);
        box(g,x+19,y+13,3,4,night);
        box(g,x+13,y+18,5,3,white);
    }
}
