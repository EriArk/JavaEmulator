// SPDX-License-Identifier: MIT
let keys,walls,turn;
function reset(){
  cursor=20;keys=[0,14,22];walls=[2,6,8,16,18];turn=0;score=0;theme=gold;
  hint='Collect 3 keys \u2022 avoid the red guard';
}
function move(dx,dy,tile){
  if(tile!=null)[dx,dy]=aim(tile);
  let next=step(cursor,dx,dy);
  if(walls.includes(next))return;
  const seen=next===10+turn;
  cursor=next;turn=(turn+1)%5;
  keys=keys.filter(i=>i!==cursor);score=3-keys.length;
  if(seen||cursor===10+turn)end='Spotted! Tap to retry';
  else if(!keys.length&&cursor===4)end='Vault open! Tap to replay';
}
function draw(){
  walls.forEach(i=>rect(X(i)-22,Y(i)-22,44,44,'#3e5271'));
  keys.forEach(i=>{dot(X(i)-7,Y(i),9,gold);rect(X(i),Y(i)-3,19,6,gold)});
  text('OUT',X(4),Y(4)+4,keys.length?sky:mint,14);
  dot(X(10+turn),Y(10),16,pink);dot(X(cursor),Y(cursor),12,ice);
}
