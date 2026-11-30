// SPDX-License-Identifier: GPL-3.0-only
// Decode linked handset methods in their original address space. Branches and
// exception handlers therefore keep the same addresses as the phone package.
const utf = new TextDecoder();
const view = bytes => new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
const str = (bytes, start, end) => utf.decode(bytes.subarray(start, end));
function adler(bytes) {
  let a = 1, b = 0;
  for (const x of bytes) { a = (a + x) % 65521; b = (b + a) % 65521; }
  return (b << 16 | a) >>> 0;
}
export function resources(bytes) {
  const v = view(bytes), version = str(bytes, 4, 8);
  if (str(bytes, 0, 4) !== 'BNDL' || v.getUint32(8,true) !== bytes.length ||
      adler(bytes.subarray(16)) !== v.getUint32(12,true)) throw Error('Damaged Danger package');
  if (version === 'V2.4') return bytes;
  if (!version.startsWith('V1.')) throw Error('Unsupported Danger resource version ' + version);
  const start = 256 + v.getUint32(180,true);
  if (start + v.getUint32(196,true) !== bytes.length || str(bytes,200,204) !== 'NONE')
    throw Error('Invalid resource section');
  const out = new Uint8Array(264 + bytes.length - start), h = view(out);
  out.set(bytes.subarray(0, 256)); out.set([86,50,46,52],4);
  out.fill(0,32,48); out.fill(0,160,172); out.fill(0,208,264);
  h.setUint32(8,out.length,true); h.setUint32(180,0,true); h.setUint32(188,4,true);
  h.setUint32(252,1,true); h.setUint32(260,1,true); out.set(bytes.subarray(start),264);
  h.setUint32(12,adler(out.subarray(16)),true);
  return out;
}
export async function handset(bytes, abi) {
  const dat = resources(bytes), header = view(bytes);
  if (str(bytes,4,8) !== 'V1.d' || str(bytes,184,188) !== 'ZLIB') throw Error('Unsupported handset code format');
  const codeSize = header.getUint32(188,true);
  if (codeSize > 64*1024*1024) throw Error('Invalid handset code size');
  const decompressor = new Blob([bytes.subarray(256,256+header.getUint32(180,true))]).stream()
      .pipeThrough(new DecompressionStream('deflate')).getReader();
  const data = new Uint8Array(codeSize);
  let used = 0;
  for (;;) {
    const {value,done} = await decompressor.read();
    if (done) break;
    data.set(value,used); used += value.length;
  }
  if (used !== codeSize) throw Error('Incomplete handset code');
  const v = view(data), short = pos => v.getUint16(pos,true), word = pos => v.getUint32(pos,true);
  const count = header.getUint16(252,true), cp = Array(count), classes = new Map();
  const tag = i => word(i*4) >>> 24, off = i => word(i*4) & 0xffffff;
  function text(i) {
    if (tag(i) === 0x84 && typeof abi.text[off(i)] === 'string') return abi.text[off(i)];
    if (tag(i) !== 4) throw Error('Unknown handset string ' + i);
    const start = off(i)+4, end = data.indexOf(0,start);
    if (end < start) throw Error('Unterminated handset string');
    return str(data,start,end);
  }
  function type(i) {
    if (tag(i) === 1) return text(short(off(i)+8));
    if (tag(i) === 0x81 && abi.types[off(i)]) return abi.types[off(i)];
    throw Error('Unknown handset class ' + i);
  }
  const member = ([className,name,desc]) => ({className,name,desc});
  for (let i=1; i<count; i++) {
    const o = off(i);
    if (tag(i) === 1) {
      const name = type(i), slots = short(o+14);
      classes.set(name,{name, superName:type(short(o+10)), access:short(o+12), cp,
        methods:[], fields:[], interfaces:[], vtable:Array.from({length:slots},(_,j)=>short(o+26+2*j))});
    }
    if (tag(i) === 1 || tag(i) === 0x81) cp[i] = {tag:7,name:type(i)};
    if (tag(i) === 4 || tag(i) === 0x84) cp[i] = {tag:8,string:text(i)};
    if (tag(i) === 0x82) cp[i] = member(abi.methods[o]);
    if (tag(i) === 0x83) cp[i] = member(abi.statics[o]);
  }
  for (let i=1; i<count; i++) {
    const o = off(i);
    if (tag(i) !== 2 && tag(i) !== 3) continue;
    const cls = classes.get(type(word(o)));
    if (tag(i) === 3) {
      const name = '$static' + i, desc = 'I';
      cp[i] = member([cls.name,name,desc]); cls.fields.push({name,desc,access:8}); continue;
    }
    const name=text(short(o+6)), desc=text(short(o+8)), size=short(o+20), start=o+24;
    const handlers=[], table=(start+size+1)&~1;
    for (let j=0; j<short(o+22); j++) {
      const p=table+j*8;
      handlers.push({start:short(p),end:short(p+2),handler:short(p+4),type:short(p+6)});
    }
    cp[i]=member([cls.name,name,desc]);
    cls.methods.push({name,desc,access:short(o+4),code:{maxStack:short(o+12),maxLocals:short(o+14),
      code:data.subarray(start,start+size),handlers,lines:[]}});
  }
  function lookup(cls, slot, field) {
    for (;cls;cls=cls.superClass) {
      const own = classes.get(cls.name);
      if (own && !field && own.vtable[slot]) return cp[own.vtable[slot]];
      const found = abi.layouts[cls.name]?.[field ? 2 : 1]?.[slot];
      if (found) return member(found);
    }
    if (field) return {name:'$field'+slot, desc:'I'};
    throw Error('Unknown handset virtual slot ' + slot);
  }
  return {classes, lookup, get:name=>name==='application.dat' ? dat : null};
}
export function compact(vm,t,f,op,pc,start) {
  const {code,stack,locals,cp} = f, v=view(code);
  if (op>=0xd0 && op<=0xdf) {
    const i=4+(op&7);
    if(op<0xd8) stack.push(locals[i]); else locals[i]=stack.pop();
  } else if (op===0xe5) { stack.push(v.getInt32(pc)); pc+=4; }
  else if (op===0xe6) { stack.push(vm.str(cp[v.getUint16(pc)].string)); pc+=2; }
  else if (op===0xcc || op===0xcd || op===0xe8) {
    const slot=code[pc++], value=op===0xcd ? stack.pop() : null;
    const object=op===0xe8 ? locals[0] : stack.pop();
    if (!object) vm.npe(t,f,op,start);
    const ref=globalThis.dangerGame.lookup(object.cls,slot,true);
    const key=ref.className ? vm.fieldKey(t,ref) : ref.name;
    if (op===0xcd) object[key]=value; else stack.push(key in object ? object[key] : 0);
  } else if(op===0xaa || op===0xab) {
    pc=(start+4)&~3;
    let offset=v.getInt32(pc,true), a=v.getInt32(pc+4,true);
    const k=stack.pop();
    if (op===0xaa) {
      if(k>=a && k<=v.getInt32(pc+8,true)) offset=v.getInt32(pc+12+4*(k-a),true);
    } else for(let j=0;j<a;j++) {
      if(v.getInt32(pc+8+j*8,true)===k){offset=v.getInt32(pc+12+j*8,true);break;}
    }
    pc=start+offset;
  } else throw Error('Unsupported handset opcode 0x'+op.toString(16));
  return pc;
}
