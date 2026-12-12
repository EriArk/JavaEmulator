// SPDX-License-Identifier: MIT
static void box(int x,int y,int w,int h,int c) {
    for(int j=y;j<y+h;j++) if((unsigned)j<H)
        for(int i=x;i<x+w;i++) if((unsigned)i<W) put(i,j,c);
}
static void rim(int x,int y,int w,int h,int c) {
    box(x,y,w,1,c);box(x,y+h-1,w,1,c);box(x,y,1,h,c);box(x+w-1,y,1,h,c);
}
static void label(int x,int y,const char *text,int scale) {
    static const uint16_t letters[]={
        0x7b6f,0x2c97,0x73e7,0x73cf,0x5bc9,0x79cf,0x79ef,0x7249,0x7bef,0x7bcf,
        0x2bed,0x6bae,0x7927,0x6b6e,0x79e7,0x79e4,0x796f,0x5bed,0x7497,0x124e,
        0x5bad,0x4927,0x5fed,0x5ffd,0x7b6f,0x7be4,0x7b7b,0x6bad,0x79cf,0x7492,
        0x5b6f,0x5b6a,0x5bfd,0x5aad,0x5a92,0x72a7};
    while(*text) {
        int c=*text++;
        if(c!=' ') {
            unsigned glyph=letters[c>='A'?c-'A'+10:c-'0'];
            for(int row=0;row<5;row++) for(int col=0;col<3;col++,glyph<<=1) if(glyph&16384)
                box(x+col*scale,y+row*scale,scale,scale,255);
        }
        x+=4*scale;
    }
}
static void number(int x,int y,volatile int value) {
    unsigned tens=0;
    while(value>=100) value-=100;
    while(value>=10) { value-=10; tens++; }
    char buf[]={48+tens,48+value,0};
    label(x,y,buf,1);
}
