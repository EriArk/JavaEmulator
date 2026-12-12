// SPDX-License-Identifier: MIT
// A three-channel night race for the KaiOS keypad. All artwork is drawn here.
'use strict';
const sea = document.getElementById('sea'), c = sea.getContext('2d');
c.scale(2,2);
let mode = 'title', best = 0, score, lane, gap, distance, last = 0, wave = 0;
try { best = Math.max(0, parseInt(localStorage.getItem('beacon.best'),10) || 0); } catch (_) {}
function reset() {
    score = distance = 0;
    lane = 1;
    gap = 0;
}
function step(dt) {
    if (mode !== 'run') return;
    distance += dt * (100 + Math.min(155,score * 7));
    wave += dt * 36;
    if (distance < 225) return;
    if (gap !== lane) {
        mode = 'end';
        best = Math.max(best,score);
        try { localStorage.setItem('beacon.best',String(best)); } catch (_) {}
    } else {
        score++;
        distance -= 225;
        gap = (gap + 1 + Math.floor(Math.random()*2)) % 3;
    }
}
function rect(x,y,w,h,col) {
    c.fillStyle = col;
    c.fillRect(x,y,w,h);
}
function text(s,x,y,size,col) {
    c.fillStyle = col;
    c.font = 'bold ' + size + 'px sans-serif';
    c.textAlign = 'center';
    c.fillText(s,x,y);
}
function paint() {
    const mint = '#6afcda', gold = '#ffbd65';
    rect(0,0,240,320,'#081a30');
    for (let i = 0; i < 80; i++)
        rect(i*127%238,(i*71+wave)%320,2+i%6,1,'#15445b');
    for (let i = 0; i < 3; i++) {
        let x = 46 + 74*i;
        rect(x-36,0,1,320,'#23546c');
        if (i !== gap) {
            const y = 45 + distance;
            rect(x-33,y-8,66,16,'#ad3948');
            for (let n = -30; n < 32; n += 12) {
                rect(x+n,y-6,5,12,'#ff995d');
                rect(x+n,y+12,4,3,'#85445a');
            }
        } else {
            for (const d of [-28,28]) {
                rect(x+d-5,36+distance,10,18,'#199ca0');
                rect(x+d-3,40+distance,6,7,mint);
            }
        }
    }
    const x = 46 + lane*74;
    for (let i=0;i<7;i++) {
        const y = 287+(wave+i*5)%34;
        rect(x-8-(y-287)*.35,y,5,2,'#8cdaef');
        rect(x+3+(y-287)*.35,y,5,2,'#8cdaef');
    }
    for (let i=0;i<15;i++) {
        const w = Math.min(i+1,10);
        rect(x-w,254+i*2,w*2,2,i<4 ? gold : '#ecfeff');
    }
    rect(x-6,267,12,9,'#196591');
    rect(x-4,278,8,5,gold);
    rect(0,0,240,28,'#071322');
    text('GATES  '+score,54,19,13,mint);
    text('BEST  '+best,186,19,13,gold);
    if (mode === 'run') return;
    rect(8,93,224,128,'#061322');
    rect(8,93,224,2,mint);
    text(mode === 'end' ? 'MISSED GATE' : mode === 'pause' ? 'PAUSED' : 'BEACON RUN',120,129,23,'white');
    text('Pass between green lights',120,155,14,mint);
    text('4   LEFT       RIGHT   6',120,177,13,'#bed9f5');
    text('OK   '+(mode === 'pause' ? 'RESUME' : mode === 'end' ? 'RETRY' : 'START'),120,204,16,gold);
}
function control(key) {
    if (key === 'Enter' || key === '5') {
        if (mode === 'end') reset();
        mode = mode === 'run' ? 'pause' : 'run';
    } else if (mode === 'run') {
        if (key === 'ArrowLeft' || key === '4') lane = Math.max(0,lane-1);
        if (key === 'ArrowRight' || key === '6') lane = Math.min(2,lane+1);
    }
    paint();
}
document.addEventListener('keydown', e => {
    if (['ArrowLeft','ArrowRight','4','5','6','Enter'].indexOf(e.key) < 0) return;
    e.preventDefault();
    if (!e.repeat) control(e.key);
});
sea.addEventListener('click', e => {
    const box = sea.getBoundingClientRect();
    if (mode !== 'run' || e.clientY - box.top < box.height * .1) control('Enter');
    else lane = Math.max(0,Math.min(2,Math.floor(3*(e.clientX-box.left)/box.width)));
});
document.addEventListener('visibilitychange', () => {
    if (document.hidden && mode === 'run') control('Enter');
});
function frame(now) {
    if (mode === 'run') {
        step(Math.min(.06,(now-last)/1000));
        paint();
    }
    last = now;
    requestAnimationFrame(frame);
}
reset();
paint();
requestAnimationFrame(frame);
