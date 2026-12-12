// SPDX-License-Identifier: MIT
// Each shot ricochets along a diagonal until it returns to the launcher.
String help="Aim up and fire";
int[] bricks;
int col,dir;
void reset(){
    bricks=new int[35];col=3;dir=1;
    for(int i=0;i<35;i++)bricks[i]=i%3+1;
}
void play(int dx,int dy){
    if(dx!=0){col=wrap(col+dx,7);return;}
    if(dy!=0){dir=-dir;return;}
    int x=col,y=8,step=dir,vy=-1;
    for(int n=0;n<16;n++){
        if(x+step<0||x+step>6)step=-step;
        x+=step;y+=vy;
        int i=x+7*y;
        if(y<5&&bricks[i]!=0){
            bricks[i]=0;score++;
            if(score==35)result="Clear! OK: again";
            break;
        }
        if(y==0)vy=1;
    }
}
void draw(Graphics g){
    for(int i=0;i<35;i++){
        int c=bricks[i];
        if(c!=0)box(g,2+i%7*14,2+i/7*11,12,9,c==1?rose:c==2?blue:gold);
    }
    box(g,2+col*14,93,12,5,mint);
    int x=col,step=dir;
    for(int i=1;i<4;i++){
        if(x+step<0||x+step>6)step=-step;
        x+=step;box(g,6+x*14,91-i*11,4,4,white);
    }
}
