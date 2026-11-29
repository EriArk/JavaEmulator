/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.picopad;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.media.*;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.*;

final class PicoSpeaker {
    private static final int RATE = 22050;
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private final SoundPool pool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attributes).build();
    private final Map<String,Integer> sounds = new HashMap<>();
    private final Set<Integer> ready = new HashSet<>(), waiting = new HashSet<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioTrack oscillator;
    private int effectStream;
    private boolean paused, closed;
    PicoSpeaker(AssetManager assets) throws IOException {
        pool.setOnLoadCompleteListener((p, id, status) -> {
            if (closed || status != 0) return;
            ready.add(id);
            if (waiting.remove(id) && !paused) play(id);
        });
        try {
            for (String file : assets.list("picopad")) {
                if (!file.startsWith("sfx_") || !file.endsWith(".mp3")) continue;
                try (AssetFileDescriptor fd = assets.openFd("picopad/" + file)) {
                    sounds.put(file.substring(4, file.length()-4), pool.load(fd, 1));
                }
            }
        } catch (IOException e) { close(); throw e; }
    }
    private void play(int id) {
        if (effectStream != 0) pool.stop(effectStream);
        effectStream = pool.play(id, .9f, .9f, 1, 0, 1f);
    }
    void effect(String name) {
        Integer id = sounds.get(name);
        if (id == null || paused || closed) return;
        if (ready.contains(id)) play(id); else waiting.add(id);
    }
    void tone(double hz, double millis, double level) {
        if (paused || closed || !(hz > 0 && millis > 0 && level > 0)) return;
        stopTone();
        int samples = (int)Math.max(1, Math.min(10000, millis) * RATE / 1000);
        short[] pcm = new short[samples];
        double phase = 0, step = Math.min(RATE / 2.0, hz) / RATE;
        for (int i = 0; i < samples; i++) {
            double envelope = Math.min(1, Math.min(i + 1, samples - i) / 80.0);
            pcm[i] = (short)((phase < .5 ? 1 : -1) * Math.min(level, 1) * 16000 * envelope);
            phase += step;
            if (phase >= 1) phase -= 1;
        }
        oscillator = new AudioTrack.Builder().setAudioAttributes(attributes)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.length * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
        oscillator.write(pcm, 0, pcm.length);
        oscillator.play();
        handler.postDelayed(this::stopTone, 100 + samples * 1000L / RATE);
    }
    private void stopTone() {
        handler.removeCallbacksAndMessages(null);
        if (oscillator != null) { oscillator.release(); oscillator = null; }
    }
    void pause(boolean value) {
        paused = value;
        if (value) { waiting.clear(); pool.autoPause(); stopTone(); }
        else pool.autoResume();
    }
    void close() { closed = true; stopTone(); pool.release(); }
}
