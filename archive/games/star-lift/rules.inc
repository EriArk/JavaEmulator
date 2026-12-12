// SPDX-License-Identifier: MIT
String help="Climb the gaps";
int lane,level;
int gap(int row){return (row*row+3*row+1)%7;}
void reset(){lane=3;level=0;}
void play(int dx,int dy){
    if(dx!=0)lane=wrap(lane+dx,7);
    else{
        int pass=gap(level+1);
        if(lane!=pass&&lane!=(pass+1)%7){result="Hit! OK: retry";return;}
        score=++level;
        if(level==20)result="Orbit! OK: retry";
    }
}
void draw(Graphics g){
    for(int i=0;i<38;i++)box(g,i*29%97,i*i*11%98,1,1,white);
    for(int row=1;row<=4;row++){
        int pass=gap(level+row);
        for(int j=0;j<7;j++)if(j!=pass&&j!=(pass+1)%7)
            box(g,j*14+2,91-row*21,12,6,row%2==0?blue:rose);
    }
    int x=lane*14+3;
    box(g,x,89,10,6,mint);box(g,x+3,83,4,10,white);box(g,x+3,95,4,4,gold);
}
