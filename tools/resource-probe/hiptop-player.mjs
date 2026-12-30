// SPDX-License-Identifier: GPL-3.0-only
// Exercise the real boot path up to the first worker message, without a WebView or SDK.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';

const player = readFileSync(new URL(
  '../../engines/hiptop/bridge/src/main/assets/hiptop/player.js', import.meta.url), 'utf8');
const map = 'maps/00112233445566778899aabbccddeeff.json';
const other = 'maps/00112233445566778899aabbccddeefe.json';

async function boot(handset, listed, stored) {
  const game = new Uint8Array(48);
  game[0] = handset ? 0x42 : 0x50;
  for (let i = 0; i < 16; i++) game[32 + i] = i * 17;
  const events = [];
  runInNewContext(player, {
    window: {}, localStorage: {}, location: {search: ''}, URLSearchParams, Blob,
    document: {querySelector: () => ({getContext() {}})}, setInterval() {},
    URL: {createObjectURL() {}, revokeObjectURL() {}},
    prompt(name, message) { events.push([name, message]); },
    Worker: class {
      postMessage(m) { if (m.type === 'init') events.push(Object.keys(m.files)); }
    },
    async fetch(path) {
      if (path === '/system/hiptop.json')
        return {ok: true, json: () => ({version: 1, files: listed ? [other, map] : [other]})};
      if (path === '/system/worker.js') return {ok: true, blob() {}};
      if (path === '/game') return {ok: true, arrayBuffer: () => game.buffer};
      return {ok: stored && path === '/system/' + map, arrayBuffer: () => new ArrayBuffer(1)};
    }
  });
  await new Promise(resolve => setImmediate(resolve));
  return events;
}

const missing = [['abyss-webos-error', 'Error: Install the link map matching this handset game']];
assert.deepEqual(await boot(true, false, false), missing);
assert.deepEqual(await boot(true, false, true), missing);
assert.deepEqual(await boot(true, true, false), [['abyss-webos-error', 'Error: Missing /system/' + map]]);
assert.deepEqual(await boot(true, true, true), [['game', map]]);
assert.deepEqual(await boot(false, false, false), [['game']]);
console.log('Hiptop player passed: 3 errors before worker init, 2 init messages');
