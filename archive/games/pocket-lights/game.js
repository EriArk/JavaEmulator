// SPDX-License-Identifier: MIT
'use strict';
const board = document.getElementById('board');
const next = document.getElementById('advance');
const cells = [];
const storageKey = 'pocket-lights.v1';

function flip(mask, i) {
    mask ^= 1 << i;
    if (i % 4 !== 0) mask ^= 1 << (i - 1);
    if (i % 4 !== 3) mask ^= 1 << (i + 1);
    if (i >= 4) mask ^= 1 << (i - 4);
    if (i < 12) mask ^= 1 << (i + 4);
    return mask;
}

function puzzle(level) {
    // Every layout is reached by legal moves from the solved board.
    let seed = level, mask = 0;
    for (let i = 0; i < 3 + Math.min(level, 10); i++) {
        seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0;
        mask = flip(mask, seed >>> 28);
    }
    return {level, mask: mask || flip(0, 5), moves: 0, cursor: 0};
}

function restore() {
    try {
        const s = JSON.parse(localStorage.getItem(storageKey));
        if (s && Number.isSafeInteger(s.level) && s.level > 0 &&
            Number.isSafeInteger(s.moves) && s.moves >= 0 &&
            Number.isInteger(s.cursor) && s.cursor >= 0 && s.cursor < 16 &&
            Number.isInteger(s.mask) && s.mask >= 0 && s.mask < 65536) return s;
    } catch (ignored) {}
    return puzzle(1);
}
let state = restore();

function render() {
    cells.forEach((button, i) => {
        const lit = Boolean(state.mask & (1 << i));
        button.setAttribute('aria-pressed', String(lit));
        button.className = i === state.cursor ? 'current' : '';
        button.textContent = lit ? '●' : '·';
    });
    document.getElementById('score').textContent = 'Puzzle ' + state.level + ' · Moves ' + state.moves;
    document.getElementById('help').hidden = state.mask === 0;
    next.hidden = state.mask !== 0;
}
function move(i) {
    if (!state.mask) return;
    state.cursor = i;
    state.mask = flip(state.mask, i);
    state.moves++;
    persist();
}
function persist() {
    localStorage.setItem(storageKey, JSON.stringify(state));
    render();
}
for (let i = 0; i < 16; i++) {
    const button = document.createElement('button');
    button.setAttribute('aria-label', 'Switch ' + (i + 1));
    button.addEventListener('click', () => move(i));
    board.appendChild(button);
    cells.push(button);
}
next.onclick = () => { state = puzzle(state.level + 1); persist(); };
document.addEventListener('keydown', e => {
    const i = state.cursor;
    switch (e.key) {
    case 'ArrowLeft': state.cursor = (i & 12) + ((i + 3) % 4); break;
    case 'ArrowRight': state.cursor = (i & 12) + ((i + 1) % 4); break;
    case 'ArrowUp': state.cursor = (i + 12) % 16; break;
    case 'ArrowDown': state.cursor = (i + 4) % 16; break;
    case 'Enter':
    case '5':
        e.preventDefault();
        if (!e.repeat) { if (state.mask) move(i); else next.click(); }
        return;
    default: return;
    }
    e.preventDefault();
    persist();
});
render();
