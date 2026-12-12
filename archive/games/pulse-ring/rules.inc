// SPDX-License-Identifier: MIT
final com.nttdocomo.util.Timer clock=new com.nttdocomo.util.Timer();
{
    clock.setTime(52);clock.setRepeat(true);
    clock.setListener(new com.nttdocomo.util.TimerListener(){
        public void timerExpired(com.nttdocomo.util.Timer timer){if(result==null)repaint();}
    });
}
String help="Stop on green";
int[] xs={45,65,80,87,80,65,45,25,10,3,10,25},ys={3,10,25,45,65,80,87,80,65,45,25,10};
int target,lives,position;
long start;
void reset(){target=4;lives=3;start=System.currentTimeMillis();}
int marker(){return (int)((System.currentTimeMillis()-start)/Math.max(105,280-score*15)%12);}
void play(int dx,int dy){
    if(marker()==target){
        target=(target+5+score%4)%12;score++;start=System.currentTimeMillis();
        if(score==10)result="Perfect! OK: retry";
    }else if(--lives==0)result="Out. OK: retry";
}
void draw(Graphics g){
    if(result==null)position=marker();
    for(int i=0;i<12;i++)box(g,xs[i],ys[i],10,10,i==target?mint:tile);
    box(g,xs[position]+2,ys[position]+2,6,6,gold);
    for(int i=0;i<3;i++)box(g,33+i*12,46,9,8,i<lives?rose:tile);
}
