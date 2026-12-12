// SPDX-License-Identifier: GPL-3.0-only
// Validate the approved prints, then install the whole set in one pass.
const fs=require('node:fs'), assert=require('node:assert'), crypto=require('node:crypto')
const {loadImage}=require('@napi-rs/canvas')
const dir='design-concepts/museum', proofs=dir+'/generated-tour-covers-v2', poses=dir+'/mascot-poses'
const json=f=>JSON.parse(fs.readFileSync(f))
const target='app/src/main/res/drawable-nodpi', slots='app/src/main/assets/guided-tours/cover-layout.json'
const check=process.argv.includes('--check')
const assets=new Map()
async function verify(folder,item,w,h){
  const bytes=fs.readFileSync(folder+'/'+item.file)
  assert.equal(crypto.createHash('sha256').update(bytes).digest('hex'),item.sha256,item.file)
  const im=await loadImage(bytes)
  assert.deepEqual([im.width,im.height],[w,h])
  assets.set(target+'/'+item.file,bytes)
}
async function install(){
  const layout={}, {covers}=json(proofs+'/manifest.json'), {poses:sprites}=json(poses+'/manifest.json')
  assert.equal(covers.length,36)
  assert.equal(new Set(covers.map(i=>i.sha256)).size,36)
  const ids=json('archive/guided-tours/catalog.json').tours.map(t=>t.id)
  assert.deepEqual(covers.map(c=>c.id),ids)
  for(const {id,overlay,...item} of covers){
    assert.equal(item.file,'museum_'+id.replace('-','_')+'.webp')
    assert(sprites.some(s=>s.id===overlay.pose))
    assert(overlay.width>=200 && overlay.width<=278)
    assert(!overlay.pose.startsWith('point_') || overlay.pose!=='point_'+overlay.edge)
    await verify(proofs,item,960,640)
    layout[id]=overlay
  }
  for(const sprite of sprites) await verify(poses,sprite,512,512)
  assert.equal(assets.size,42)
  assets.set(slots,Buffer.from(JSON.stringify(layout,null,2)+'\n'))
  if(!check) fs.mkdirSync('app/src/main/assets/guided-tours',{recursive:true})
  for(const [name,data] of assets) {
    if(!check) fs.writeFileSync(name,data)
    assert(fs.readFileSync(name).equals(data),name)
  }
  console.log('36 covers, 6 poses and placement metadata verified')
}
install().catch(e=>{console.error(e);process.exitCode=1})
