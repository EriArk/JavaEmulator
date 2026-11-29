/* SPDX-License-Identifier: GPL-3.0-only */
(async function () {
    const frame = document.createElement("iframe");
    const status = document.querySelector("#status");
    let code;
    const fail = message => {
        status.textContent = String(message);
        prompt("abyss-webos-error", String(message));
    };
    window.addEventListener("message", event => {
        if (event.source !== frame.contentWindow || event.origin !== location.origin) return;
        const m = event.data;
        if (m.type === "ready") {
            frame.contentWindow.postMessage({type:"run",id:"abyss",code,storedState:JSON.parse(localStorage.getItem("settings") || "{}")}, location.origin);
        } else if (m.type === "simulator" && m.command === "setstate") {
            const store = JSON.parse(localStorage.getItem("settings") || "{}");
            if (m.stateValue == null) delete store[m.stateKey]; else store[m.stateKey] = m.stateValue;
            localStorage.setItem("settings", JSON.stringify(store));
        } else if (m.type === "status" && m.state === "running") {
            status.hidden = true;
            prompt("arcade-running","");
        } else if (m.type === "simulator" && m.command === "restart") {
            frame.contentWindow.location.reload();
        } else if (m.type === "debugger" && m.exceptionMessage) fail(m.exceptionMessage);
    });
    let speed = 100;
    const hostSpeed = window.abyssWebSpeed;
    window.abyssWebSpeed = value => {
        speed = value;
        hostSpeed?.(value);
        frame.contentWindow?.arcadeSpeed?.(value);
    };
    frame.addEventListener("load", () => frame.contentWindow?.arcadeSpeed?.(speed));
    window.arcadeKey = (key, down) => {
        const board = frame.contentWindow?.pxsim?.runtime?.board;
        if (board) board.setButton(key, down);
    };
    try {
        // Each imported game has its own origin. The cache key also pins the compiler ABI.
        const cache = await window.caches?.open("arcade-4.1.32-pxt-13.1.29").catch(() => null);
        const cached = await cache?.match("compiled-game");
        if (cached) code = await cached.text();
        if (!code) {
            const files = await (await fetch("project.json")).json();
            const compiler = new Worker("compiler.js");
            code = await new Promise((resolve,reject) => {
                compiler.onerror = e => reject(Error(e.message));
                compiler.onmessage = ({data}) => data.error ? reject(Error(data.error)) : resolve(data.code);
                compiler.postMessage(files);
            }).finally(() => compiler.terminate());
            if (!code) throw Error("Compiler returned no Arcade program");
            if (cache) await cache.put("compiled-game",new Response(code)).catch(() => {});
        }
        frame.src = "sim.html";
        document.body.appendChild(frame);
    } catch (err) { fail(err.message || err); }
})();
