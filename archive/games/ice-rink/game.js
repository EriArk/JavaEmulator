// SPDX-License-Identifier: MIT
let blocks,flags;
function reset(){
  theme=sky;cursor=20;score=0;blocks=[1,8,12,16,23];flags=[0,4,24];hint='Slide to each flag \u2022 tap player to reset';
}
function move(dx,dy,tile){
  if(tile===cursor){reset();return}
  if(tile!=null)[dx,dy]=aim(tile);
  let start=cursor;
  for(;;){
    const next=step(cursor,dx,dy);
    if(next===cursor||blocks.includes(next))break;
    cursor=next;flags=flags.filter(i=>i!==next);
  }
  if(start!==cursor)score++;
  if(!flags.length)end='All flags! Tap to replay';
}
function draw(){
  blocks.forEach(i=>rect(X(i)-20,Y(i)-20,40,40,sky,9));
  flags.forEach(i=>{rect(X(i)-7,Y(i)-13,3,26,ice);rect(X(i)-5,Y(i)-13,17,12,pink)});
  dot(X(cursor),Y(cursor),16,gold);dot(X(cursor),Y(cursor),9,ice);
}
