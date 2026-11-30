// SPDX-License-Identifier: GPL-3.0-only
// Install in the standalone websim worker, next to src/jvm/.
import { playableWave } from "./wave.js";
import { JObject } from "./jvm/jvm.js";

export function installSampledSound(natives, host, send) {
  // Stream IDs in the original player are positive. Each sample playback
  // gets its own ID so a late completion cannot stop a replay of the same clip.
  let nextId = -1;
  const active = new Map();
  const clips = new WeakMap();
  const elapsed = (s) => s.offset + (s.started == null ? 0 : performance.now() - s.started);
  function finish(s) {
    if (s.id != null) {
      active.delete(s.id);
      send({ op: "free", id: s.id });
    }
    s.id = null;
    s.started = null;
  }
  function play(s, ms) {
    if (!s.data) return 0;
    finish(s);
    s.id = nextId--;
    s.offset = Math.max(0, ms);
    s.started = performance.now();
    s.paused = false;
    s.done = false;
    active.set(s.id, s);
    send({ op: "load", id: s.id, data: s.wave });
    send({ op: "volume", id: s.id, volume: s.volume });
    send({ op: "play", id: s.id, offsetMs: s.offset, loop: s.loop });
    return 1;
  }
  const streamEvent = host.audioEvent.bind(host);
  host.audioEvent = (event) => {
    if (event.id >= 0) return streamEvent(event);
    const s = active.get(event.id);
    if (!s) return;
    if (event.event === "playing") {
      s.length = event.lenMs;
      s.offset = event.offsetMs;
      s.started = performance.now();
    } else if (event.event === "ended" || event.event === "error") {
      s.offset = event.event === "ended" ? s.length : 0;
      s.done = true;
      finish(s);
    }
  };

  natives["danger/audio/SimAudioManagerImpl.createSound(ZI)Ldanger/audio/Sound;"] =
    (t, manager, managed, ref) => {
      const cls = t.jvm.loadClass("danger/audio/SimSound");
      t.jvm.ensureInitSync(t, cls);
      const sound = new JObject(cls);
      t.jvm.invokeSync(t, cls.methods.get("<init>(ZILdanger/audio/SimAudioManagerImpl;)V"),
        [sound, managed, ref, manager]);
      clips.set(sound, { data: null, id: null, volume: 100, rate: 0, loop: false,
        started: null, offset: 0, length: 0, done: true, paused: false });
      return sound;
    };
  function method(name, fn) {
    natives["danger/audio/SimSound." + name] = (t, self, ...args) => fn(clips.get(self), ...args);
  }
  method("loadFromFile([B)Z", (s, data) => {
    const wave = data && playableWave(data.a);
    if (!wave) return 0;
    finish(s);
    Object.assign(s, { data, wave: wave.bytes, rate: wave.rate, offset: 0, length: 0, done: true, paused: false });
    return 1;
  });
  method("getData()[B", s => s.data);
  method("isLoaded()Z", s => +!!s.data);
  method("start(I)Z", (s, frame) => play(s, s.rate ? frame * 1000 / s.rate : 0));
  method("stop()V", s => { finish(s); s.offset = 0; s.paused = false; s.done = true; });
  method("pause()V", s => {
    if (s.started == null) return;
    s.offset = elapsed(s); finish(s); s.paused = true;
  });
  method("resume()V", s => { if (s.paused) play(s, s.offset); });
  method("destroy()V", s => { finish(s); s.data = null; s.wave = null; s.done = true; s.paused = false; });
  method("isDone()Z", s => +s.done);
  method("isPaused()Z", s => +s.paused);
  method("getRate()I", s => s.rate);
  method("getMillisecondPosition()I", s => Math.floor(elapsed(s)));
  method("getPlaybackPosition()I", s => Math.floor(elapsed(s) * s.rate / 1000));
  method("getPlaybackLength()I", s => Math.round(s.length * s.rate / 1000));
  method("setVolume(I)V", (s, v) => {
    s.volume = Math.max(0, Math.min(100, v));
    if (s.id != null) send({ op: "volume", id: s.id, volume: s.volume });
  });
  method("getVolume()I", s => s.volume);
  method("setLoopingEnabled(Z)V", (s, v) => { s.loop = !!v; });
  method("isLoopingEnabled()Z", s => +s.loop);
}
