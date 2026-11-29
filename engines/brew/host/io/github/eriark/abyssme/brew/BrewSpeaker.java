// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

final class BrewSpeaker {
    private final Thread worker;
    private volatile boolean closed, paused = true;

    BrewSpeaker() {
        worker = new Thread(this::stream, "BREW audio");
        worker.start();
    }

    private void stream() {
        int mask = AudioFormat.CHANNEL_OUT_STEREO;
        int encoding = AudioFormat.ENCODING_PCM_FLOAT;
        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(48000).setChannelMask(mask).setEncoding(encoding).build())
                    .setBufferSizeInBytes(Math.max(7680, AudioTrack.getMinBufferSize(48000, mask, encoding))).build();
            float[] pcm = new float[960];
            while (!closed) {
                if (paused) {
                    if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) { track.pause(); track.flush(); }
                    Thread.sleep(8);
                    continue;
                }
                if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) track.play();
                int count = BrewCore.audio(pcm);
                if (count == 0) { Thread.sleep(5); continue; }
                for (int pos = 0; pos < count && !closed && !paused;) {
                    int n = track.write(pcm, pos, count - pos, AudioTrack.WRITE_NON_BLOCKING);
                    if (n < 0) return;
                    if (n == 0) Thread.sleep(3);
                    pos += n;
                }
            }
        } catch (InterruptedException done) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException error) {
            android.util.Log.w("AbyssBREW", "Audio output unavailable", error);
        } finally { if (track != null) track.release(); }
    }

    void pause(boolean value) { paused = value; }
    void close() {
        closed = true;
        worker.interrupt();
        boolean interrupted = false;
        while (worker.isAlive()) try { worker.join(); } catch (InterruptedException e) { interrupted = true; }
        if (interrupted) Thread.currentThread().interrupt();
    }
}
