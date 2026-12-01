import { renderBuzzer } from './engine/buzzer.js';
import { renderMa1 } from './engine/ma1-render.js';
import { renderSmaf } from './engine/smaf.js';

const canvas = document.querySelector('canvas');
const graphics = canvas.getContext('2d', {alpha: false});

const channels = new Map(), volumes = new Map();
let master = 1, paused = false, loaded = false;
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

// Reunion runs its own scheduler, CPU and filesystem inside the stock emulator worker.
// The display receives complete pixel buffers, and the player decodes media files here.
const worker = new Worker('/worker.js', {type: 'module'});
const send = message => worker.postMessage({...message, sessionId: 1});
function fail(reason) {
    worker.terminate();
    audio.stop();
    const message = String(reason);
    prompt('gnex-error', message.includes('wasm function signature contains illegal type')
        ? 'Update Android System WebView to run the GVM / GNEX interpreter on this device.'
        : message);
}
worker.onerror = event => fail(event.message || 'Unable to start the Reunion emulator');
worker.onmessage = async ({data}) => {
    try {
        switch (data.type) {
        case 'ready': {
            const response = await fetch('/session.json');
            if (!response.ok) throw Error('Cannot open the game session');
            const session = await response.json();
            send({type: 'loadGame', romUrl: '/firmware', gameUrl: '/game.sgs',
                  runtime: session.options, saveData: session.saves ? JSON.stringify(session.saves) : null});
            break;
        }
        case 'frame':
            if (canvas.width !== data.width || canvas.height !== data.height) {
                canvas.width = data.width;
                canvas.height = data.height;
            }
            graphics.putImageData(new ImageData(data.pixels, data.width, data.height), 0, 0);
            break;
        case 'status':
            if (['blocked', 'stopped', 'error'].includes(data.status)) {
                fail(data.error || data.diagnostics?.error || 'SGS execution stopped');
            } else if (['exited', 'closed', 'off'].includes(data.status)) {
                worker.terminate();
                audio.stop();
                prompt('gnex-exit', '');
            } else if (!loaded && data.running) {
                loaded = true;
                document.getElementById('loading').remove();
                if (paused) send({type: 'pause'});
                prompt('gnex-ready', '');
            }
            break;
        case 'save':
            prompt('gnex-save', data.data);
            break;
        case 'audio':
            if (data.action === 'play')
                audio.play(data.bytes, data.mime, data.loop, data.channel).catch(console.error);
            else if (data.action === 'volume') audio.setVolume(data.value, data.channel);
            else if (['stop', 'pause', 'resume'].includes(data.action)) audio[data.action](data.channel);
            break;
        }
    } catch (error) { fail(error.message || error); }
};
window.button = (key, pressed) => {
    if (loaded && (!paused || !pressed))
        send({type: 'key', key, pressed});
};
window.running = active => {
    if (paused === !active) return;
    paused = !active;
    if (loaded) send({type: active ? 'resume' : 'pause'});
};
