"""Stage pinned Reunion runtime files. Firmware and games are imported on device."""
import hashlib
import json
import os
import subprocess
from pathlib import Path
import urllib.request
from concurrent.futures import ThreadPoolExecutor

revision = 'fa0e366ddbd57c60e2875f4967e7195febabffcd'
root = Path(__file__).resolve().parents[2] / 'build/gnex/assets/gnex'
raw = 'https://raw.githubusercontent.com/ALEXGREENCH/KPEX100-Reunion/' + revision + '/'
engine_files = '''gnex.js legacy.js sgs.js cpu.js vfs.js rgb565.js rom-accelerators.js
block-monitor.js block-monitor.wasm legacy-opcode-monitor.js legacy-opcode-monitor.wasm
instruction-monitor.js instruction-monitor.wasm timers.js buzzer.js ma1.js ma1-render.js smaf.js swerve.js m3g-native.js m3g-api.js
vendor/unicorn_arm_legacy.js vendor/unicorn_arm.wasm vendor/LICENSE vendor/unicorn-provenance.json
vendor/smaf.mjs vendor/smaf.wasm vendor/smaf-LICENSE.txt'''.split()
paths = {f'web/engine/{name}': f'engine/{name}' for name in engine_files}
for name in ('worker.js', 'local-assets.js', 'vendor/fflate.js', 'vendor/fflate-LICENSE.txt',
             'engine/firmware-clock.js', 'engine/firmware.js', 'engine/disk.js',
             'engine/cartridge-disk.js', 'engine/ads.js', 'engine/ads-audio.js'):
    paths['web/' + name] = name
paths.update({'LICENSE': 'licenses/Reunion.txt', 'THIRD_PARTY.md': 'licenses/Reunion-third-party.md',
              'web/data/catalog.json': 'profiles.json'})
manifest = Path(__file__).with_name('reunion-files.sha1')
tree = {path: digest for digest, path in
        (line.split(maxsplit=1) for line in manifest.read_text().splitlines())}

def stage(item):
    source, dest = item
    with urllib.request.urlopen(raw + source, timeout=45) as response:
        data = response.read()
    if hashlib.sha1(b'blob %d\0' % len(data) + data).hexdigest() != tree[source]:
        raise ValueError('Unexpected blob for ' + source)
    if dest == 'profiles.json':
        games = json.loads(data)['games']
        data = json.dumps({g['sha256']: g['runtime'] for g in games if g.get('runtime') and g.get('sha256')}).encode()
    output = root / dest
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(data)

with ThreadPoolExecutor(6) as pool:
    list(pool.map(stage, paths.items()))

# Keep the worker and presentation modules separate. Older Android WebViews
# implement module workers but cannot parse all of Reunion's ES2021 syntax.
esbuild = os.environ.get('ESBUILD', 'esbuild')
if subprocess.check_output([esbuild, '--version'], text=True).strip() != '0.25.12':
    raise RuntimeError('Prepare the browser modules with esbuild 0.25.12')

def adapt(file, old, new):
    source = file.read_text()
    if source.count(old) != 1:
        raise ValueError('Unexpected upstream expression in ' + str(file))
    file.write_text(source.replace(old, new))

worker = root / 'worker.js'
adapt(worker, "machine.profile === 'phone' ? phoneKeys : keys",
      "machine.profile === 'phone' ? phoneKeys : {...phoneKeys, ...keys, f1: keys.menu, f2: keys.b, send: keys.start}")
for name in ('cpu', 'firmware'):
    file = root / 'engine' / (name + '.js')
    adapt(file, 'Object.hasOwn(', 'Object.prototype.hasOwnProperty.call(')
for name in ('vfs', 'm3g-native'):
    file = root / 'engine' / (name + '.js')
    adapt(file, r"replaceAll('\\', '/')", r"split('\\').join('/')")
adapt(root / 'engine/vfs.js', 'a.at(-1)', 'a[a.length - 1]')
adapt(root / 'engine/firmware.js', 'this._held_keys.at(-1)', 'this._held_keys[this._held_keys.length - 1]')
for file in [worker, *sorted((root / 'engine').glob('*.js'))]:
    compiled = subprocess.check_output([esbuild, '--target=chrome80', '--format=esm',
                                        '--legal-comments=inline', str(file)])
    file.write_bytes(compiled)
# The generated Unicorn bridge is a classic global script loaded as a module.
# Preserve its export and upstream layout when lowering its one newer operator.
adapt(root / 'engine/vendor/unicorn_arm_legacy.js', 'wasmBinaryFile??=findWasmBinary()',
      'if(wasmBinaryFile==null)wasmBinaryFile=findWasmBinary()')
