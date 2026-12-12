// SPDX-License-Identifier: MIT
let trail;
function reset(){
  theme=mint;score=1;cursor=0;trail=[0];hint='Visit all 25 \u2022 tap player to undo';
}
function move(dx,dy,tile){
  if(tile===cursor){
    if(trail.length>1)trail.pop();
  }else{
    if(tile!=null)[dx,dy]=aim(tile);
    const next=step(cursor,dx,dy);
    if(!trail.includes(next))trail.push(next);
  }
  cursor=trail[trail.length-1];score=trail.length;
  if(score===25)end='Woven! Tap to replay';
}
function draw(){
  each((i,x,y)=>dot(x,y,4,sky));
  trail.forEach((i,n)=>{
    if(n){
      const j=trail[n-1];
      rect(Math.min(X(i),X(j))-5,Math.min(Y(i),Y(j))-5,10+Math.abs(X(i)-X(j)),10+Math.abs(Y(i)-Y(j)),mint);
    }
    dot(X(i),Y(i),12,mint);
  });
  dot(X(cursor),Y(cursor),16,gold);
}
