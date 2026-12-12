// SPDX-License-Identifier: MIT
let water;
function reset(){
  cursor=22;score=0;theme=sky;water=[1,3,0];hint='Reach the light \u2022 tap here to wait';
}
function move(dx,dy,tile){
  if(tile!=null)[dx,dy]=aim(tile);
  cursor=step(cursor,dx,dy);score++;
  water=water.map((n,i)=>(n+(i===1?4:1))%5);
  const y=Math.floor(cursor/5);
  if(y>0&&y<4&&(cursor%5-water[y-1]+5)%5<2)end='Overboard! Tap to retry';
  if(cursor===2)end='Docked! Tap to sail again';
}
function draw(){
  each((i,x,y)=>{
    const row=Math.floor(i/5);
    if(row===0||row===4)rect(x-22,y-5,44,10,mint);
    else if((i%5-water[row-1]+5)%5<2)rect(x-20,y-11,40,22,pink);
    else text('~',x,y+7,sky,25);
  });
  dot(X(2),Y(2),15,gold);text('\u25b2',X(cursor),Y(cursor)+8,ice,25);
}
