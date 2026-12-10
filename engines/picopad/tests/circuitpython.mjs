// SPDX-License-Identifier: GPL-3.0-only
// Run after prepare.py: node engines/picopad/tests/circuitpython.mjs
import assert from 'node:assert/strict';
import fs from 'node:fs';
import {fileURLToPath} from 'node:url';
import {loadMicroPython} from '../assets/picopad/pico-vm.js';

const assets = new URL('../assets/picopad/', import.meta.url);
const vm = await loadMicroPython({url:fileURLToPath(new URL('pico-vm.wasm', assets))});
vm.FS.mkdirTree('/boardlib');
for (const name of JSON.parse(fs.readFileSync(new URL('support.json', assets)))) {
    vm.FS.writeFile('/boardlib/'+name, fs.readFileSync(new URL('support/'+name, assets)));
}
let clock = 0, frames = 0;
vm.registerJsModule('bridge', {
    millis: () => clock, clock: () => clock, poll: () => { clock += 4; },
    present: () => { frames++; }, speed: () => 1, down: bit => bit === 0,
});
vm.runPython('import sys\nsys.path.append("/boardlib")');
vm.runPython(fs.readFileSync(new URL('board.py', assets), 'utf8'));
vm.runPython(`
import board, displayio, pico_async, digitalio, stage, terminalio
from pico_label import Label
pin = digitalio.DigitalInOut(board.SW_UP)
pin.pull = digitalio.Pull.UP
assert not pin.value
display = board.DISPLAY
display.auto_refresh = False
bitmap = displayio.Bitmap(2, 2, 3)
colors = displayio.Palette(3)
colors[1], colors[2] = 0xff0000, 0x00ff00
bitmap.fill(1)
bitmap[1, 0] = 2
group = displayio.Group(scale=2)
group.append(displayio.TileGrid(bitmap, pixel_shader=colors))
display.root_group = group
display.refresh()
assert display._fb.pixel(0, 1) == 0xf800 and display._fb.pixel(3, 0) == 0x07e0
top = displayio.Group(x=-1, scale=2)
top.append(displayio.TileGrid(bitmap, pixel_shader=colors))
group.append(top)
colors.make_transparent(1)
display.refresh()
assert display._fb.pixel(0, 0) == 0 and display._fb.pixel(3, 1) == 0x07e0
group.remove(top)
label = Label(terminalio.FONT, text="A\\nB", color=0xffffff)
group.append(label)
display.auto_refresh = True
seen = []
async def later():
    await pico_async.sleep(0.03)
    seen.append("end")
async def buttons():
    for _ in range(2):
        await pico_async.sleep(0)
        seen.append("key")
pico_async.get_event_loop().run_until_complete(pico_async.gather(later(), buttons()))
assert seen == ["key", "key", "end"]
assert stage.collide(1, 1, 4, 5, 4, 3, 4, 8)
assert not stage.collide(1, 1, 4, 5, 5, 3, 5, 8)
`);
assert.equal(frames,3);
console.log('PicoPad VM display, palette, clipping, input, scheduling and collision checks passed.');
