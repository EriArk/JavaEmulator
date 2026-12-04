// SPDX-License-Identifier: GPL-3.0-only
import assert from 'node:assert/strict';
import test from 'node:test';
import {blitter} from '../runner/blit.mjs';

function fixture(source, width, height) {
    const destSize = width * height;
    const words = new Uint32Array(destSize + source.length);
    words.set(source, destSize);
    const draw = blitter({HEAPU32: words});
    return {pixels: words.subarray(0, destSize), draw: (...params) => draw(0,width,height,destSize*4,...params)};
}
test('keeps the background behind transparent XNA texels and blends premultiplied edges', () => {
    const f = fixture([0,0x80000080], 2,1);
    f.pixels.fill(0xffff0000);
    f.draw(2,0,0,2,1,0,0,0,0,1,1,0,-1,0);
    assert.deepEqual([...f.pixels], [0xffff0000,0xff7f0080]);
});
test('rotates a full landscape game surface into the portrait scanout', () => {
    const colors = [0xff000010,0xff000020,0xff000030,0xff000040,0xff000050,0xff000060];
    const f = fixture(colors, 2,3);
    f.draw(3,0,0,3,2,1,1.5,1.5,1,1,1,Math.PI/2,-1,0);
    assert.deepEqual([...f.pixels], [colors[3],colors[0],colors[4],colors[1],colors[5],colors[2]]);
});
test('samples a flipped atlas rectangle clipped at the viewport edge', () => {
    const colors = [0xff000001,0xff000002,0xff000003,0xff000004];
    const f = fixture(colors, 2,1);
    f.draw(4,1,0,3,1,-1,0,0,0,1,1,0,-1,1);
    assert.deepEqual([...f.pixels], [colors[2],colors[1]]);
});
