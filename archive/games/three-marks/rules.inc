// SPDX-License-Identifier: MIT
String help="Make a line of 3";
int[] field;
int pos;
int[] lines={0,1,2,3,4,5,6,7,8,0,3,6,1,4,7,2,5,8,0,4,8,2,4,6};
void reset(){field=new int[9];pos=4;}
boolean wins(int v){
    for(int i=0;i<24;i+=3)if(field[lines[i]]==v&&field[lines[i+1]]==v&&field[lines[i+2]]==v)return true;
    return false;
}
void play(int dx,int dy){
    pos=wrap(pos%3+dx,3)+3*wrap(pos/3+dy,3);
    if(dx!=0||dy!=0||field[pos]!=0)return;
    field[pos]=1;score++;
    if(wins(1)){result="Win! OK: again";return;}
    int pick=-1;
    for(int check=0;check<=2;check++){
        for(int i=8;i>=0;i--)if(field[i]==0){
            field[i]=check;
            if(check==0||wins(check))pick=i;
            field[i]=0;
        }
    }
    if(pick<0)result="Draw. OK: again";
    else{field[pick]=2;if(wins(2))result="Lost. OK: retry";}
}
void draw(Graphics g){
    for(int i=0;i<9;i++){
        int x=i%3*33+1,y=i/3*33+1;
        box(g,x,y,31,31,i==pos?gold:tile);
        box(g,x+2,y+2,27,27,night);
        if(field[i]==1)for(int n=0;n<5;n++){
            box(g,x+6+4*n,y+6+4*n,4,4,mint);box(g,x+22-4*n,y+6+4*n,4,4,mint);
        }
        if(field[i]==2){box(g,x+6,y+6,20,20,rose);box(g,x+10,y+10,12,12,night);}
    }
}
