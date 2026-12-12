// SPDX-License-Identifier: MIT
let rocks,timer;
function reset(){
  theme=gold;cursor=22;score=0;rocks=[1,7,13];hint='Fire up a column \u2022 stop 25 comets';
  clearInterval(timer);timer=setInterval(()=>{
    rocks=rocks.map(i=>i+5);rocks.push(Math.floor(Math.random()*5));
    if(rocks.some(i=>i>=20)){end='Impact! Tap to retry';clearInterval(timer)}
    render();
  },1250);
}
function move(dx,dy,tile){
  cursor=20+(tile==null?(cursor%5+dx+5)%5:tile%5);
  if(tile==null&&!dy)return;
  const target=rocks.find(i=>i%5===cursor%5);
  if(target!=null){rocks.splice(rocks.indexOf(target),1);score++}
  if(score===25){end='Safe skies! Tap to replay';clearInterval(timer)}
}
function draw(){
  rocks.forEach(i=>{rect(X(i)-6,Y(i)-23,12,23,gold);dot(X(i),Y(i),15,pink)});
  text('\u25b2',X(cursor),Y(cursor)+10,mint,32);
}
