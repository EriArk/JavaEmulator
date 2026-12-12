// SPDX-License-Identifier: MIT
// Run with node test.cjs. Rendering is checked separately on the KaiOS host.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const game = fs.readFileSync(__dirname + '/game.js', 'utf8');
const storage = new Map();
const localStorage = {getItem: k => storage.get(k), setItem: (k,v) => storage.set(k,v)};

function session(store) {
    const events = {};
    const listen = (event, handler) => { events[event] = handler; };
    const canvas = {
        addEventListener: listen,
        getBoundingClientRect: () => ({top: 0, left: 0, width: 240, height: 320}),
        getContext: () => ({scale() {}, fillRect() {}, fillText() {}})
    };
    const context = vm.createContext({
        localStorage: store,
        document: {getElementById: () => canvas, addEventListener: listen},
        requestAnimationFrame: callback => { events.frame = callback; }
    });
    vm.runInContext(game, context);
    let now = 0;
    return {
        read: key => vm.runInContext(key, context),
        key: (key, repeat=false) => events.keydown({key, repeat, preventDefault() {}}),
        tap: (x,y) => events.click({clientX: x, clientY: y}),
        hide() { context.document.hidden = true; events.visibilitychange(); },
        run(ms) {
            for (let i = 0; i < ms; i += 50) events.frame(now += 50);
        }
    };
}

const race = session(localStorage);
race.key('5');
race.key('4');
race.key('6', true);
race.run(2300);
assert.equal(race.read('score'), 1);
race.key('Enter');
race.run(5000);
assert.equal(race.read('mode'), 'pause');
race.key('Enter');
race.run(2300);
assert.equal(race.read('mode'), 'end');
race.key('5');
assert.equal(race.read('score'), 0);
assert.equal(session(localStorage).read('best'), 1);

const touch = session(undefined);
touch.tap(120,170);
touch.tap(50,200);
touch.run(2300);
assert.equal(touch.read('score'), 1);
touch.hide();
assert.equal(touch.read('mode'), 'pause');
touch.tap(120,170);
touch.run(2300);
assert.equal(touch.read('mode'), 'end');
assert.equal(touch.read('best'), 1);
