// Paste into the running Flash player page's DevTools console at normal speed.
// Counts browser callbacks and browser frames containing a WebGL clear.
// The denominator includes idle time at the start and end of the sample.
(async () => {
    if (!player?.ruffle().isPlaying || !active || speed !== 1)
        throw new Error("Start the movie at normal speed before sampling");
    const duration = 10000;
    const times = [], draws = [];
    const original = new Map();
    let lastFrame, start, end;
    try {
        for (const type of [window.WebGLRenderingContext, window.WebGL2RenderingContext]) {
            if (!type) continue;
            const proto = type.prototype;
            const clear = proto.clear;
            original.set(proto, clear);
            proto.clear = function (...args) {
                if (start !== undefined && previous !== lastFrame) {
                    lastFrame = previous; // Timestamp supplied to the player by its host.
                    draws.push(performance.now());
                }
                return clear.apply(this, args);
            };
        }
        start = performance.now();
        await new Promise(resolve => {
            setTimeout(resolve, duration);
            function tick() {
                if (end !== undefined) return;
                times.push(performance.now());
                requestFrame(tick);
            }
            requestFrame(tick);
        });
        end = performance.now();
    } finally {
        end ??= performance.now();
        for (const [proto, clear] of original) proto.clear = clear;
    }
    function stats(stamps) {
        const gaps = stamps.slice(1).map((t, i) => t - stamps[i]);
        gaps.sort((a, b) => a - b);
        return {
            count: stamps.length,
            perSecond: stamps.length * 1000 / (end - start),
            p95GapMs: gaps.length ? gaps[Math.ceil(gaps.length * .95) - 1] : null
        };
    }
    return {
        authoredFps: player.ruffle().metadata.frameRate, elapsedMs: end - start,
        host: stats(times), webgl: stats(draws)
    };
})()
