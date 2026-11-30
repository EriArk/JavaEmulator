// SPDX-License-Identifier: GPL-3.0-only
import assert from 'node:assert/strict';
import {deflateSync} from 'node:zlib';
import {readFile} from 'node:fs/promises';
// The upstream worker imports this file as ESM. Run independently of the host
// project's Node package type and without provisioning the proprietary runtime.
const source = await readFile(new URL('./bundle.js',import.meta.url),'utf8');
const {handset,compact,resources} = await import('data:text/javascript;base64,'+Buffer.from(source).toString('base64'));
function fixture() {
  const entries=Array(7).fill(0), payload=[];
  let pos=4*entries.length;
  const append=(id,tag,record)=>{entries[id]=(tag<<24)|pos;payload.push(record);pos+=record.length;};
  const cls=Buffer.alloc(28);
  cls.writeUInt16LE(3,8);cls.writeUInt16LE(2,10);cls.writeUInt16LE(33,12);
  cls.writeUInt16LE(1,14);cls.writeUInt16LE(6,26);
  append(1,1,cls); entries[2]=0x81000001;
  for(const [i,name] of ['demo/Game','answer','()I'].entries())
    append(3+i,4,Buffer.concat([Buffer.alloc(4),Buffer.from(name+'\0')]));
  const m=Buffer.alloc(26);
  m.writeUInt32LE(1);m.writeUInt16LE(4,6);m.writeUInt16LE(5,8);m.writeUInt16LE(1,12);
  m.writeUInt16LE(2,20);m.set([0x04,0xac],24);append(6,2,m);
  const table=Buffer.alloc(4*entries.length);
  entries.forEach((v,i)=>table.writeUInt32LE(v>>>0,4*i));
  const code=Buffer.concat([table,...payload]), blob=deflateSync(code), h=Buffer.alloc(256);
  h.write('BNDLV1.d');h.write('demo.Game',48);h.write('MAIN',176);h.write('ZLIB',184);
  h.write('RSRC',192);h.write('NONE',200);h.writeUInt16LE(entries.length,252);
  h.writeUInt32LE(256+blob.length,8);h.writeUInt32LE(blob.length,180);h.writeUInt32LE(code.length,188);
  const bytes=Buffer.concat([h,blob]);let a=1,b=0;
  for(const x of bytes.subarray(16)){a=(a+x)%65521;b=(a+b)%65521;}
  bytes.writeUInt32LE((b*65536+a)>>>0,12);return bytes;
}
const bytes=fixture(), game=await handset(bytes,{types:{1:'java/lang/Object'},layouts:{}});
const cls=game.classes.get('demo/Game'), method=cls.methods[0];
assert.deepEqual(Array.from(method.code.code),[4,172]);
assert.equal(game.lookup({name:cls.name},0,false).name,'answer');
assert.equal(game.get('application.dat').length,264);
assert.equal(Buffer.from(resources(game.get('application.dat'))).subarray(4,8).toString(),'V2.4');
const f={stack:[],locals:[0,0,0,0,42],code:Uint8Array.of(0xd0,0xd9)};
assert.equal(compact(null,null,f,0xd0,1,0),1);
compact(null,null,f,0xd9,2,1);
assert.equal(f.locals[5],42);
bytes[bytes.length-1]^=1;
await assert.rejects(()=>handset(bytes,{}),/Damaged Danger package/);
console.log('Handset class, dispatch, compact locals, resource rewrite and corruption checks passed.');
