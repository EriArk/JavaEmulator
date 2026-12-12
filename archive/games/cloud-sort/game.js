// SPDX-License-Identifier: MIT
let stacks,source;
function reset(){
  stacks=[[pink,gold,mint],[gold,mint,pink],[mint,pink,gold],[],[]];
  source=-1;score=0;cursor=10;hint='Pick a column, then a matching top';
}
function move(dx,dy,tile){
  const col=tile==null?(cursor%5+dx+5)%5:tile%5;
  cursor=10+col;
  if(tile==null)return;
  const pile=stacks[col];
  if(source<0){if(pile.length)source=col;return}
  const from=stacks[source];
  if(col!==source&&pile.length<3&&(!pile.length||pile[pile.length-1]===from[from.length-1])){
    pile.push(from.pop());score++;
  }
  source=-1;
  if(stacks.every(a=>!a.length||(a.length===3&&a.every(c=>c===a[0]))))end='Sorted! Tap to replay';
}
function draw(){
  stacks.forEach((a,i)=>{
    a.forEach((c,j)=>{let y=Y(i+20-j*5);dot(X(i),y,21,c);dot(X(i)-6,y-6,6,ice)});
    text(source===i?'▼':a.length,X(i),Y(5)+6,source===i?gold:ice);
    dot(X(i),Y(0),8,[pink,gold,mint,sky,ice][i]);
  });
}
