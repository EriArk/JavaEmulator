import { GnexRuntime } from './engine/gnex.js';
import { LegacyRuntime } from './engine/legacy.js';
import { detectVersion } from './engine/sgs.js';
import { TimerScheduler } from './engine/timers.js';
import { renderBuzzer } from './engine/buzzer.js';
import { renderMa1 } from './engine/ma1-render.js';
import { renderSmaf } from './engine/smaf.js';

const canvas = document.querySelector('canvas');
const graphics = canvas.getContext('2d', {alpha: false});
const timers = new TimerScheduler();
const channels = new Map(), volumes = new Map();
let master = 1, paused = false, pausedAt = 0, game, displayed, tickId;
const audio = {
    async play(bytes, mime, loop, channel = 0) {
        this.stop(channel);
        const item = {player: new Audio(), url: null, paused: false};
        channels.set(channel, item);
        const render = {'audio/x-gvm-buzzer': renderBuzzer, 'audio/x-gvm-ma1': renderMa1,
                        'audio/x-smaf': renderSmaf}[mime];
        if (render) {
            const result = await render(bytes, {cancelled: () => channels.get(channel) !== item});
            if (channels.get(channel) !== item) return;
            bytes = result.wave;
            mime = 'audio/wav';
        }
        item.url = URL.createObjectURL(new Blob([bytes], {type: mime}));
        item.player.src = item.url;
        item.player.loop = !!loop;
        item.player.volume = master * (volumes.get(channel) ?? 1);
        if (!paused && !item.paused) await item.player.play();
    },
    stop(channel) {
        for (const [key, item] of channels) if (channel == null || channel === key) {
            item.player.pause();
            if (item.url) URL.revokeObjectURL(item.url);
            channels.delete(key);
        }
    },
    pause(channel) {
        for (const [key, item] of channels) if (channel == null || channel === key) {
            item.paused = true; item.player.pause();
        }
    },
    resume(channel) {
        for (const [key, item] of channels) if (channel == null || channel === key) {
            item.paused = false;
            if (!paused && item.url) item.player.play().catch(console.error);
        }
    },
    setVolume(value, channel) {
        if (channel == null) master = value; else volumes.set(channel,value);
        for (const [key, item] of channels) item.player.volume = master * (volumes.get(key) ?? 1);
    }
};
function present() {
    if (game.status === 'error') throw Error(game.diagnostics.error || 'SGS execution failed');
    if (game.status === 'exited') { prompt('gnex-exit',''); return; }
    const frame = game.framebuffer;
    if (frame && frame !== displayed) {
        graphics.putImageData(new ImageData(frame.data,frame.width,frame.height),0,0);
        displayed = frame;
    }
}
function fail(error) {
    clearTimeout(tickId); audio.stop();
    prompt('gnex-error',String(error.message || error));
}
function schedule() {
    clearTimeout(tickId);
    const next = timers.next();
    if (!paused && next && game.status === 'idle') {
        tickId = setTimeout(() => {
            try {
                const time = performance.now();
                game.event('TIMEOUT',next.channel);
                timers.sync(game.timerStates,time,next.channel);
                present(); schedule();
            } catch (error) { fail(error); }
        },Math.max(0,next.at-performance.now()));
    }
}
const phone = {up:18, down:19, left:16, right:17, a:20, f1:21, f2:22, clear:13,
              send:14, end:15, star:11, hash:12, digit0:10};
for (let n=1;n<=9;n++) phone['digit'+n]=n;
window.button = (action,down) => {
    if (!game || (paused && down)) return;
    const code = game.profile === 'kpex' ? ({f1:13,f2:10,send:21}[action] ?? phone[action]) : phone[action];
    try { game.setKey(code,down); timers.sync(game.timerStates,performance.now()); present(); schedule(); }
    catch (error) { fail(error); }
};
window.running = active => {
    if (paused === !active) return;
    paused = !active;
    if (paused) {
        pausedAt = performance.now(); clearTimeout(tickId);
        for (const {player} of channels.values()) player.pause();
    } else {
        timers.shift(performance.now()-pausedAt);
        for (const item of channels.values()) if (!item.paused && item.url) item.player.play().catch(console.error);
        if (game) schedule();
    }
};
async function boot() {
    const get = async url => {
        const response = await fetch(url);
        if (!response.ok) throw Error('Unable to load '+url);
        return response;
    };
    const [rom,script,session] = await Promise.all([
        get('/firmware').then(r=>r.arrayBuffer()),get('/game.sgs').then(r=>r.arrayBuffer()),get('/session.json').then(r=>r.json())
    ]);
    const Runtime = detectVersion(script)<4 ? LegacyRuntime : GnexRuntime;
    game = await Runtime.create(rom,script,{...session.options,audio,
        saveData: session.saves ? JSON.stringify(session.saves) : null,
        onSave: data=>prompt('gnex-save',data)});
    canvas.width=game.width; canvas.height=game.height;
    game.event('START');
    document.getElementById('loading').remove();
    timers.sync(game.timerStates,performance.now());
    present(); schedule(); prompt('gnex-ready','');
}
boot().catch(fail);
