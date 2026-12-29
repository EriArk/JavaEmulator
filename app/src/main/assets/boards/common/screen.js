// SPDX-License-Identifier: GPL-3.0-only
(async () => {
    const display = document.querySelector('canvas').getContext('2d');
    display.fillStyle = 'white';
    display.font = '10px sans-serif';
    display.textAlign = 'center';
    display.fillText('Starting board…', 64, 66);
    let audio, audioTime = 0;
    let worker, url, keys = 0, pending = 0, speed = 100;
    let enabled = true, active = !document.hidden, started = false, closing = false;
    function send() {
        if (!started || closing) return;
        worker.postMessage({keys, pending, active, speed});
        pending = 0;
    }
    window.boardKey = (mask, down) => {
        if (!active || closing) return;
        if (down) pending |= mask & ~keys;
        keys = down ? keys | mask : keys & ~mask;
        send();
    };
    function updateActive() {
        active = enabled && !document.hidden && !closing;
        if (active) audio?.resume();
        else { keys = pending = 0; audioTime = 0; audio?.suspend(); }
        send();
    }
    document.addEventListener('mojo-deactivate', () => { enabled = false; updateActive(); });
    document.addEventListener('mojo-activate', () => { enabled = true; updateActive(); });
    document.addEventListener('visibilitychange', updateActive);
    const setSpeed = window.abyssWebSpeed;
    window.abyssWebSpeed = percent => { setSpeed?.(percent); speed = percent; send(); };
    function dispose() {
        closing = true;
        worker?.terminate();
        audio?.close();
        if (url) URL.revokeObjectURL(url);
    }
    // Flush on visibility loss while the host can still service prompts.
    // For a live page, drain ordered sector messages before terminating.
    addEventListener('pagehide', event => {
        if (event.persisted || closing) return;
        closing = true;
        active = false;
        if (started) worker.postMessage({keys:0, active:false, speed, close:true});
        else dispose();
    });
    function fail(reason) {
        dispose();
        prompt('abyss-webos-error', String(reason));
    }
    async function asset(name, text) {
        const response = await fetch('/' + name);
        if (!response.ok) throw Error('Missing board asset: ' + name);
        return text ? response.text() : response.arrayBuffer();
    }
    try {
        const [core, runner, wasm, game, rom] = await Promise.all([
            asset('core.js', true), asset('worker.js', true), asset('core.wasm'),
            asset('game.bin'), asset('system.bin')
        ]);
        if (closing) return;
        const isEsp = rom.byteLength !== 0;
        url = URL.createObjectURL(new Blob([core, '\n', runner], {type:'application/javascript'}));
        worker = new Worker(url);
        worker.onerror = e => fail(e.message);
        let ready = false;
        worker.onmessage = ({data}) => {
            if (data.error) return fail(data.error);
            if (data.closed) return dispose();
            if (data.frame) {
                display.putImageData(new ImageData(new Uint8ClampedArray(data.frame), 128, 128), 0, 0);
                if (!ready) { ready = true; prompt(isEsp ? 'esp-frame' : 'color-frame', ''); }
            }
            if (data.pcm && active) {
                audio ??= new AudioContext();
                const buffer = audio.createBuffer(1, data.pcm.length, 16000);
                const samples = buffer.getChannelData(0);
                for (let i = 0; i < samples.length; ++i) samples[i] = data.pcm[i] / 255;
                const node = audio.createBufferSource();
                node.buffer = buffer;
                node.connect(audio.destination);
                if (audioTime < audio.currentTime || audioTime > audio.currentTime + .25)
                    audioTime = audio.currentTime + .01;
                node.start(audioTime);
                audioTime += buffer.duration;
            }
            if (data.changes) {
                for (const [sector, bytes] of data.changes) {
                    const text = bytes ? btoa(String.fromCharCode(...bytes)) : '';
                    if (prompt('board-sector', sector + ':' + text) !== 'ok') return fail('Cannot save board flash');
                }
            }
        };
        const saved = [];
        const indexes = JSON.parse(await asset('sectors.json', true));
        for (let i = 0; i < indexes.length; i += 16) {
            const batch = await Promise.all(indexes.slice(i, i + 16).map(async sector =>
                [sector, new Uint8Array(await asset('sector/' + sector))]));
            if (batch.some(([, bytes]) => bytes.length !== 4096)) throw Error('Incomplete board flash save');
            saved.push(...batch);
        }
        if (closing) return;
        // Migrate flash written by the initial local tester before removing its old copy.
        for (const key of Object.keys(localStorage)) {
            if (!/^sector\.\d+$/.test(key)) continue;
            const sector = Number(key.slice(7)), data = localStorage.getItem(key);
            if (!indexes.includes(sector)) {
                if (prompt('board-sector', sector + ':' + data) !== 'ok') throw Error('Cannot migrate board flash');
                saved.push([sector, Uint8Array.from(atob(data), c => c.charCodeAt(0))]);
            }
            localStorage.removeItem(key);
        }
        worker.postMessage({wasm, game, rom, saved, active, keys, pending, speed}, [wasm, game, rom]);
        pending = 0;
        started = true;
    } catch (e) { fail(e); }
})();
