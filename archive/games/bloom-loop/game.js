// SPDX-License-Identifier: MIT
let field;
function flip(i){
  const row=Math.floor(i/5),col=i%5;
  for(let j=0;j<25;j++)if(j%5===col||Math.floor(j/5)===row)field[j]^=1;
}
function reset(){
  theme=pink;score=0;cursor=12;field=Array(25).fill(1);
  [1,13,20].forEach(flip);hint='Bloom all \u2022 tap to flip row + column';
}
function move(dx,dy,tile){
  if(tile==null){cursor=step(cursor,dx,dy);return}
  cursor=tile;flip(tile);score++;
  if(field.every(Boolean))end='In bloom! Tap to replay';
}
function draw(){
  each((i,x,y)=>{
    if(field[i])for(let k=0;k<6;k++)dot(x+13*Math.sin(k*1.047),y+13*Math.cos(k*1.047),7,pink);
    dot(x,y,field[i]?9:5,field[i]?gold:mint);
  });
}
