// SPDX-License-Identifier: GPL-3.0-only
// Offline print master. Run from the repository root with @napi-rs/canvas 1.2.1.
const {createCanvas,loadImage} = require('@napi-rs/canvas')
const fs = require('node:fs'), crypto = require('node:crypto'), assert = require('node:assert')
const read = path => fs.readFileSync(path), json = path => JSON.parse(read(path))
const digest = data => crypto.createHash('sha256').update(data).digest('hex')
const out = 'design-concepts/museum/generated-tour-covers-v2', runtime = 'app/src/main/res/drawable-nodpi'
const poses = json('design-concepts/museum/mascot-poses/manifest.json').poses
const stickers = 'design-concepts/platform-stickers', credits = read(stickers+'/README.md').toString().split('\n')
const {tours,groups} = json('archive/guided-tours/catalog.json')
const evidence = {}, entries = [], cache = new Map()
const ctx = createCanvas(960,640).getContext('2d')
let ink
function paint(opacity,color,stroke) {
  ctx.globalAlpha=opacity
  if (stroke) {ctx.lineWidth=stroke;ctx.strokeStyle=color||ink;ctx.stroke()}
  else {ctx.fillStyle=color||ink;ctx.fill()}
  ctx.globalAlpha=1
}
const repeat=(n,draw)=>{for(let i=0;i<n;i++)draw(i)}
function disc(x,y,r,a=1,c){ctx.beginPath();ctx.arc(x,y,r,0,2*Math.PI);paint(a,c)}
function orbit(x,y,w,h,degrees,stroke=3,a=.84){
  ctx.beginPath();ctx.ellipse(x,y,w,h,degrees*Math.PI/180,0,2*Math.PI);paint(a,null,stroke)
}
function ring(x,y,r,stroke,a){orbit(x,y,r,r,0,stroke,a)}
function box(x,y,w,h,a=1,c){ctx.beginPath();ctx.rect(x,y,w,h);paint(a,c)}
function line(x,y,u,v,w=2,a=1){ctx.beginPath();ctx.moveTo(x,y);ctx.lineTo(u,v);paint(a,null,w)}
function path(p,a=1,c){ctx.beginPath();for(const [x,y] of p)ctx.lineTo(x,y);ctx.closePath();paint(a,c)}
function grid(x,y,n,m,step,r){repeat(n,i=>repeat(m,j=>disc(x+i*step,y+j*step,r,.66)))}
function wave(x,y,h,step,w){repeat(960/step,i=>{
  const s=h*(.17+.83*Math.abs(Math.sin(i*.19)*Math.sin(i*.073+1)))
  line(x+i*step,y-s,x+i*step,y+s,w,.83)
})}
function pixels(x,y,l,n,m){repeat(n,i=>repeat(m,j=>box(x+i*l,y+j*l,l-3,l-3,((i*17+j*3)%11+1)*.066)))}
const layouts=require('./layout.cjs')({disc,ring,box,line,path,grid,wave,repeat,orbit,pixels})
async function device(key) {
  if(!cache.has(key)) {
    const src=(key.startsWith('sticker_')?runtime:stickers)+'/'+key+'.webp'
    const row=credits.find(t=>t.includes('/'+key+'.webp)')||t.includes(']('+key+'.webp)'))
    assert(row && !/private|redistribution unconfirmed/i.test(row),key)
    evidence[key]={file:src,sha256:digest(read(src)),credit:row.split('|').slice(1,-1).map(s=>s.trim()).join(' · ')}
    cache.set(key,await loadImage(src))
  }
  return cache.get(key)
}
// Measure the sprite itself. Empty corners need not shrink the guide.
// Limit incidental edge overlap to less than 1% of each device silhouette.
async function guideWidth(pose,side,objects) {
  const sprite=await loadImage('design-concepts/museum/mascot-poses/museum_guide_'+pose+'.webp')
  const layer=createCanvas(960,640).getContext('2d')
  for(let size=360;size>=296;size-=8){
    layer.clearRect(0,0,960,640)
    layer.drawImage(sprite,side==='L'?0:960-size,640-size,size,size)
    const pixels=layer.getImageData(0,0,960,640).data
    if(objects.every(indices=>{
      let overlap=0
      for(const i of indices) if(pixels[i]>80) overlap++
      return overlap < indices.length*.009
    })) return size
  }
  throw Error('Reposition the devices to make room for '+pose)
}
async function print() {
  const paper=await loadImage(out+'/paper.png')
  assert.equal(layouts.length,36);assert.equal(tours.length,36)
  const sheet=createCanvas(1920,6*262), c=sheet.getContext('2d')
  c.fillStyle='#20212a'; c.fillRect(0,0,sheet.width,sheet.height)
  for (const [i,tour] of tours.entries()) {
    const id=tour.id,file='museum_'+id.replace('-','_')+'.webp'
    assert.equal(id,'tour-'+String(i+1).padStart(2,'0'))
    assert.equal(groups[Math.floor(i/6)].id,tour.group)
    const [hex,placement,objects,draw]=layouts[i]
    const [side,pose]=placement.split(' ')
    assert(poses.find(p=>p.id===pose))
    ink='#'+hex
    box(0,0,960,640,1,'#fffaf0');box(0,0,960,640,.054)
    draw()
    ctx.globalCompositeOperation='multiply';ctx.globalAlpha=.56
    ctx.drawImage(paper,0,0,960,640)
    ctx.globalCompositeOperation='source-over';ctx.globalAlpha=1
    const art=createCanvas(960,640), a=art.getContext('2d')
    const silhouettes=[]
    for(const [key,x,y,length,angle] of objects){
      a.clearRect(0,0,960,640)
      const img=await device(key), scale=length/Math.max(img.width,img.height)
      const w=img.width*scale,h=img.height*scale
      for(const surface of [ctx,a]){
        surface.save();surface.translate(x,y);surface.rotate(angle*Math.PI/180)
        if(surface===ctx){
          surface.shadowColor='#2419085e';surface.shadowBlur=17;surface.shadowOffsetX=3;surface.shadowOffsetY=14
        }
        surface.drawImage(img,-w/2,-h/2,w,h);surface.restore()
      }
      const mask=a.getImageData(0,0,960,640).data, indices=[]
      for(let p=3;p<mask.length;p+=4) if(mask[p]>80) indices.push(p)
      assert(indices.length,key)
      silhouettes.push(indices)
    }
    const size=await guideWidth(pose,side,silhouettes)
    const overlay={edge:side==='L'?'left':'right',pose,width:size}
    const data=ctx.canvas.toBuffer('image/webp',90)
    fs.writeFileSync(out+'/'+file,data)
    entries.push({id,file,group:tour.group,sha256:digest(data),accent:ink,objects,overlay})
    const x=i%6*320,y=Math.floor(i/6)*262
    if(i%6===0){
      c.fillStyle='#eeeeea';c.font='bold 17px sans-serif'
      c.fillText(groups[i/6].title.en,10,y+22)
    }
    c.drawImage(ctx.canvas,x+6,y+32,308,205.33)
    c.fillStyle='#ddd9d4';c.font='13px sans-serif';c.fillText(id.slice(-2)+'   '+tour.title.en,x+6,y+254,307)
  }
  assert.equal(new Set(entries.map(e=>e.sha256)).size,36)
  const write=(file,obj)=>fs.writeFileSync(out+'/'+file,JSON.stringify(obj,null,2)+'\n')
  write('manifest.json',{size:[960,640],method:'Editorial layout.cjs on ImageGen paper, with credited device artwork scaled uniformly and rotated. No guide in the print.',sources:evidence,covers:entries})
  fs.writeFileSync(out+'/contact-sheet.webp',sheet.toBuffer('image/webp',91))
}
print().catch(error=>{console.error(error);process.exitCode=1})
