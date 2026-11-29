// SPDX-License-Identifier: GPL-3.0-only
// Each cell on the real board is a round LED. Send the shared display a 128² RGB565 frame.
export function install(mp, keys) {
    let cells = '', level = 7;
    function draw() {
        if (cells.length !== 64) return;
        const lite = [[0,0,0],[0,230,18],[240,33,0],[255,199,0]];
        const red = [[0,0,0],[76,0,0],[158,0,0],[255,0,0]];
        const palette = (self.pewStandalone ? red : lite).map(rgb => {
            const [r,g,b] = rgb.map(v => Math.round(v*Math.sqrt((1+level)/16)));
            return (r>>3)<<11 | (g>>2)<<5 | b>>3;
        });
        const frame = new Uint16Array(128*128);
        for (let y=0; y<128; y++) for (let x=0; x<128; x++) {
            const dx = (x%16)-7.5, dy = (y%16)-7.5;
            if (dx*dx + dy*dy <= 54) {
                const color = cells.charCodeAt((y>>4)*8+(x>>4)) - 48;
                frame[y*128+x] = color ? palette[color] : 0x1082;
            }
        }
        self.postMessage({frame}, [frame.buffer]);
    }
    self.redrawPew = draw;
    mp.registerJsModule('pewboard', {
        keys,
        brightness(value) { level = value & 15; draw(); },
        show(value) { cells = value; draw(); }
    });
}
