// SPDX-License-Identifier: GPL-3.0-only
// Replace Android prompt and sector storage only. Use the real page, Worker, Wasm and Canvas.
(() => {
    const color = document.currentScript.dataset.board === 'pico';
    const display = document.currentScript.dataset.board === 'esp-display';
    const second = color && location.search === '?reopen';
    const title = color ? 'Thumby Color' : 'ESPboy';
    const timeout = window.setTimeout.bind(window);
    const interval = window.setInterval.bind(window);
    const name = 'sector.' + (color ? 4095 : 7);
    const data = new Uint8Array(4096);
    data.set([0x12, 0x34]);
    const saved = btoa(String.fromCharCode(...data));
    let frame = false, stopped = false, complete = false, writes = 0, closing = false;
    let down = false, up = false, read = false, timer;
    function status(message) {
        document.title = title + ' • ' + message;
        if (!document.body) return;
        let log = document.querySelector('output');
        if (!log) {
            log = document.createElement('output');
            log.style.cssText = 'position:fixed;inset:30px auto auto 30px;max-width:80%;color:white;background:#182e39;' +
                'padding:16px;font:18px/1.6 monospace;white-space:pre-wrap';
            document.body.append(log);
        }
        log.textContent = title + '\n' + message;
    }
    function close() {
        if (closing) return;
        closing = true;
        window.abyssWebActive?.(false);
        dispatchEvent(new Event('pagehide'));
    }
    function end(success, message) {
        if (complete) return;
        complete = true;
        clearInterval(timer);
        close();
        if (localStorage.getItem(name) === saved) localStorage.removeItem(name);
        sessionStorage.removeItem('probe.flash');
        status((success ? 'PASS' : 'FAIL') + '\n' + message);
    }
    const revoke = URL.revokeObjectURL.bind(URL);
    URL.revokeObjectURL = url => { revoke(url); stopped = true; };
    const initial = JSON.stringify({[name]: saved});
    window.prompt = (event, value) => {
        if (event === 'abyss-webos-restore') return second || display ? '{}' : initial;
        if (event === 'abyss-webos-save') return 'ok';
        if (event === 'board-sector') {
            if (!color || second || value !== '4095:' + saved || ++writes !== 1) return 'error';
            sessionStorage.setItem('probe.flash', value.slice(5));
            return 'ok';
        }
        if ((color && event === 'color-frame') || (display && event === 'esp-frame')) {
            frame = true;
            return 'ok';
        }
        if (event === 'abyss-webos-error') {
            if (!color && !display && /Unsupported board image/.test(value) && stopped && !writes
                    && localStorage.getItem(name) === saved) {
                end(true, 'Invalid test image rejected\nWorker disposed • old sector retained\nNo boot or game tested');
            } else end(false, String(value));
            return 'ok';
        }
        end(false, 'Unexpected host message ' + event);
        return 'error';
    };
    if (localStorage.length || (second && sessionStorage.getItem('probe.flash') !== saved)) {
        window.prompt = () => '';
        window.stop();
        status('Select a fresh test origin');
        return;
    }
    if (second) {
        const request = window.fetch.bind(window);
        window.fetch = async (url, init) => {
            if (url === '/sectors.json') return new Response('[4095]');
            if (url === '/sector/4095') {
                read = true;
                return new Response(Uint8Array.from(atob(sessionStorage.getItem('probe.flash')), c => c.charCodeAt(0)));
            }
            return request(url, init);
        };
    }
    function bandsMatch(canvas) {
        const pixels = canvas.getImageData(0, 0, 128, 128).data;
        for (let i = 0; i < pixels.length; ++i) {
            const row = Math.floor(i / (128 * 32 * 4));
            const channel = i % 4;
            if (pixels[i] !== (row === 3 || channel === 3 || row === channel ? 255 : 0)) return false;
        }
        return true;
    }
    addEventListener('error', e => end(false, e.message));
    addEventListener('unhandledrejection', e => end(false, String(e.reason)));
    addEventListener('DOMContentLoaded', () => {
        if (complete) return;
        status(second ? 'Opening the saved sector' : 'Starting the worker');
        window.abyssWebSpeed(25);
        const canvas = document.querySelector('canvas').getContext('2d');
        const pixel = (x, value) => canvas.getImageData(x, 0, 1, 1).data.join(',') === value;
        timer = interval(() => {
            if (!frame) return;
            if (display) {
                // The guest can emit several partial frames while writing the panel.
                if (!bandsMatch(canvas)) return;
                close();
                if (stopped) end(true, '16,384 matching pixels\nGenerated display program • worker disposed');
                return;
            }
            if (!pixel(0, '16,69,165,255') || localStorage.getItem(name) !== null ||
                    (second ? !read || writes : writes !== 1)) {
                end(false, 'Flash transfer or first pixel mismatch');
                return;
            }
            if (!down) {
                down = true;
                window.boardKey(16, true);
            } else if (!up && pixel(1, '0,255,0,255')) {
                up = true;
                window.boardKey(16, false);
            } else if (up && pixel(2, '255,0,0,255')) {
                close();
                if (!stopped) return;
                if (!second) {
                    clearInterval(timer);
                    location.replace('/board.html?reopen');
                } else end(true, 'Two workers • one migrated sector • restored on reopen\nFlash 0x1234 • A down 0x07E0 • A up 0xF800\nBoth workers disposed');
            }
        }, 20);
        timeout(() => end(false, 'Timeout ' + JSON.stringify({frame, down, up, writes, stopped})), 4500);
    });
})();
