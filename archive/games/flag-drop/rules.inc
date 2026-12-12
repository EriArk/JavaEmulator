// SPDX-License-Identifier: MIT
// Capture flags by dropping markers in alternating columns against the phone.
String help="Connect four";
int[] cells;
int col;
void reset(){col=3;cells=new int[42];}
int slot(int c){
    for(int i=c+35;i>=0;i-=7)if(cells[i]==0)return i;
    return -1;
}
boolean line(int p,int side){
    int[] dx={1,0,1,1},dy={0,1,1,-1};
    for(int k=0;k<4;k++){
        int count=1;
        for(int dir=-1;dir<=1;dir+=2){
            int x=p%7,y=p/7;
            for(;;){
                x+=dx[k]*dir;y+=dy[k]*dir;
                if(x<0||x>6||y<0||y>5||cells[x+y*7]!=side)break;
                count++;
            }
        }
        if(count>=4)return true;
    }
    return false;
}
void play(int dx,int dy){
    col=wrap(col+dx,7);
    int p=slot(col);
    if(dx!=0||dy<0||p<0)return;
    cells[p]=1;score++;
    if(line(p,1)){result="Win! OK: replay";return;}
    int best=-1,rank=-1;
    for(int i=0;i<7;i++){
        int q=slot(i);if(q<0)continue;
        int r=line(q,2)?100:line(q,1)?80:7-Math.abs(i-3);
        if(r>rank){best=q;rank=r;}
    }
    if(best<0){result="Draw. OK: replay";return;}
    cells[best]=2;
    if(line(best,2))result="Lost. OK: retry";
    else if(score==21)result="Draw. OK: replay";
}
void draw(Graphics g){
    box(g,4+col*14,1,8,7,gold);
    box(g,1,12,98,84,blue);
    for(int i=0;i<42;i++)box(g,3+i%7*14,14+i/7*14,10,10,cells[i]==1?gold:cells[i]==2?rose:night);
}
