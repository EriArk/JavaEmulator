# SPDX-License-Identifier: GPL-3.0-only
"""Build a private Android system pack from a local websim checkout, SDK and JRE."""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED
from sdk_map import read_map
from stage_probe import replace_once

HERE = Path(__file__).resolve().parent


def bundle_worker(websim, directory, esbuild):
    src = directory / "src"
    shutil.copytree(websim / "src", src)
    for name in ("bundle.js", "worker_io.js", "sampled-sound.js", "wave.js"):
        shutil.copyfile(HERE / name, src / name)
    path = src / "jvm/jvm.js"
    vm = replace_once(path.read_text(), 'if (!bytes) return null;\n    const cf = parseClass(bytes);',
        'const guest = !bytes && globalThis.dangerGame?.classes.get(name);\n'
        '    if (!guest && !bytes) return null;\n    const cf = guest || parseClass(bytes);')
    vm = replace_once(vm, 'op = code[pc++];\n        switch (op)', '''op = code[pc++];
        if (f.m.cls.cf.vtable && ((op >= 0xcc && op <= 0xe8 && op !== 0xe1) || op === 0xaa || op === 0xab)) {
          pc = compact(this,t,f,op,pc,start);
          if (--budget <= 0) { f.pc=pc; return 0; }
          continue;
        }
        switch (op)''')
    vm = replace_once(vm, 'case 0xb6:\n', 'case 0xcb:\n          case 0xe1:\n          case 0xb6:\n')
    marker = '// invokevirtual special static interface\n            const ref = cp[((pc += 2), (code[pc - 2] << 8) | code[pc - 1])];'
    vm = replace_once(vm, marker, '''let ref;
            if (op === 0xcb || op === 0xe1) {
              if (!f.m.cls.cf.vtable) throw Error("Unexpected handset call");
              const slot = op === 0xcb ? code[pc++] : ((code[pc++] << 8) | code[pc++]);
              const recv = stack[stack.length - code[pc++]];
              if (!recv) this.npe(t,f,op,start);
              ref = globalThis.dangerGame.lookup(recv.cls,slot-12,false);
              op=0xb6;
            } else ref=cp[(code[pc++] << 8) | code[pc++]];''')
    vm = vm.replace('if (v === null) pc = start + i;', 'if (v === null || (v === 0 && f.m.cls.cf.vtable)) pc = start + i;').replace(
        'if (v !== null) pc = start + i;', 'if (v !== null && !(v === 0 && f.m.cls.cf.vtable)) pc = start + i;')
    path.write_text('import {compact} from "../bundle.js";\n' + vm)
    path = src / "jvm/natives.js"
    native = replace_once(path.read_text(), '() => BigInt(Date.now())', '() => BigInt(wallTime())')
    native = replace_once(native, 'BigInt(Math.floor(performance.now() * 1e6))', 'BigInt(Math.floor(clock() * 1e6))')
    path.write_text('import {clock,wallTime} from "../worker_io.js";\n' + native)
    path = src / "worker.js"
    worker = path.read_text()
    start = worker.index('    const xhr =')
    end = worker.index('    if (chunks.size', start)
    worker = worker[:start] + '    b = io.raw(size > CHUNK ? url+"."+i : url);\n' + worker[end:]
    start = worker.index('  const r = await fetch(url);')
    end = worker.index('\n}', start)
    worker = worker[:start] + '  return io.raw(url);' + worker[end:]
    worker = replace_once(worker, 'loadJar(V + "apps/classof09.jar")', 'io.loadGame()')
    worker = replace_once(worker, 'fetch(V + "card-manifest.json").then((r) => (r.ok ? r.json() : []))', '[]')
    worker = replace_once(worker, 'fetch(V + "rt.json").then((r) => r.json())',
                          'JSON.parse(new TextDecoder().decode(io.raw("rt.json")))')
    start = worker.index('  let db = null;')
    end = worker.index('  const t = bootVM', start)
    worker = worker[:start] + '''  for (const name of ["FLASH.Settings.out","DangerM2SimulatorProperties"])
    vfs.write("/state/"+name,io.raw("state/"+name));
  io.attachStorage(vfs);
''' + worker[end:]
    worker = replace_once(worker, '  self.onmessage = (e) => {', '''  installSampledSound(natives,host,m=>postMessage({type:"audio",...m}));
  self.onmessage = (e) => {
    io.control(e.data);''')
    worker = replace_once(worker, '  V = e.data.vendor;', '  io.init(e.data); self.onmessage=e=>io.control(e.data); V = "";')
    worker = replace_once(worker, '  const t = bootVM(vm);', '  vm.now=io.clock;\n  const t = bootVM(vm);')
    worker = replace_once(worker, 'const wait = vm.runSlice(25);',
                          'if (!io.active) { setTimeout(tick,40); return; }\n    const wait = vm.runSlice(25);')
    worker = replace_once(worker, 'Math.min(wait, 25)', 'Math.min(wait, 25)/io.speed')
    worker = replace_once(worker, 'log(String(err.stack || err));', 'postMessage({type:"error",text:String(err)});')
    path.write_text('import * as io from "./worker_io.js";\nimport {installSampledSound} from "./sampled-sound.js";\n' + worker)
    subprocess.run([esbuild, path, '--bundle', '--format=iife', '--minify', '--legal-comments=none',
                    '--outfile=' + str(directory / 'worker.js')], check=True)


def build(args):
    with tempfile.TemporaryDirectory(dir=args.output.parent) as tmp:
        work = Path(tmp).resolve()
        bundle_worker(args.websim, work, args.esbuild)
        with ZipFile(work / 'runtime.zip', 'w', ZIP_DEFLATED, compresslevel=3) as out:
            out.write(work/'worker.js','worker.js')
            names = ['websim.jar','library.jar','simulator.jar','rt.json','rt-pack.dat',
                     'state/FLASH.Settings.out','state/DangerM2SimulatorProperties',
                     'jre-lib/tzdb.dat','jre-lib/currency.data','jre-lib/calendars.properties']
            size = json.loads((args.vendor/'rt.json').read_text())['size']
            for off in range(0,size,1<<20):
                name = 'rt.jar' if size <= 1<<20 else 'rt.jar.'+str(off>>20)
                if (args.vendor/name).stat().st_size != min(size-off,1<<20):
                    raise ValueError('Incomplete Java runtime: '+name)
                names.append(name)
            for name in names:
                out.write(args.vendor/name,name)
            for path in args.maps:
                digest, abi = read_map(path.read_bytes())
                entry = 'maps/'+digest+'.json'
                if entry not in names:
                    out.writestr(entry,json.dumps(abi,separators=(',',':')))
                    names.append(entry)
            out.writestr('hiptop.json',json.dumps({'version':1,'files':names}))
        (work/'runtime.zip').replace(args.output)


if __name__ == '__main__':
    p=argparse.ArgumentParser(description=__doc__)
    for name in ('websim','vendor','output'):
        p.add_argument(name,type=Path)
    p.add_argument('maps',nargs='+',type=Path)
    p.add_argument('--esbuild',default='esbuild')
    build(p.parse_args())
