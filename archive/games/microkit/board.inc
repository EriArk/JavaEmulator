// SPDX-License-Identifier: MIT
static final int night=0xff0d152a, tile=0xff253953, mint=0xff4fe2c2, gold=0xffffc356,
    rose=0xffff527b, blue=0xff6194ff, white=0xfff3fafb;
int left,top,unit,score;
String result;
Board(){reset();}
void input(int dx,int dy){
    if(result==null)play(dx,dy);
    else if(dx==0&&dy==0){result=null;score=0;reset();}
    repaint();
}
int wrap(int i,int n){return (i+n)%n;}
void box(Graphics g,int x,int y,int w,int h,int color){
    g.setColor(color);
    g.fillRect(left+x*unit/100,top+y*unit/100,(w*unit+99)/100,(h*unit+99)/100);
}
public void paint(Graphics g){
    int w=getWidth(),h=getHeight();
    unit=Math.min(w-6,h-48);
    left=(w-unit)/2;top=(h-unit)/2;
    g.setColor(night);g.fillRect(0,0,w,h);
    g.setColor(white);label(g,"@TITLE@",left,top-6);
    g.setColor(gold);label(g,Integer.toString(score),left+unit-26,top-6);
    draw(g);
    g.setColor(result==null?mint:gold);
    label(g,result==null?help:result,left,top+unit+19);
}
