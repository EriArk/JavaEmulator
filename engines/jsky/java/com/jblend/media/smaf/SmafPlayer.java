package com.jblend.media.smaf;

import android.util.Log;
import com.jblend.media.MediaPlayer;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.CopyOnWriteArrayList;

public class SmafPlayer extends MediaPlayer {
    private final CopyOnWriteArrayList<SmafPlayerListener> listeners = new CopyOnWriteArrayList<>();
    private SmafData data;
    private android.media.MediaPlayer audio;
    private int remaining, transpose, volume = 127;
    public SmafPlayer() {}
    public SmafPlayer(SmafData data) { setData(data); }
    public synchronized void setData(SmafData next) {
        release(); data = next; transition(next == null ? NO_DATA : READY);
    }
    public synchronized void play(int count) {
        if (data == null || count == 0) return;
        release();
        try {
            File wav = data.decode();
            try (FileInputStream stream = new FileInputStream(wav)) {
                audio = new android.media.MediaPlayer();
                audio.setDataSource(stream.getFD());
                audio.prepare();
            } finally { wav.delete(); }
            remaining = count;
            audio.setOnCompletionListener(this::completed);
            audio.setOnErrorListener((player, what, extra) -> { failed(player); return true; });
            applyVolume();
            audio.start();
            applyPitch();
            transition(PLAYING);
        } catch (IOException | RuntimeException error) {
            release(); transition(ERROR); Log.w("J-SKY", "SMAF playback failed", error);
        }
    }
    private synchronized void completed(android.media.MediaPlayer player) {
        if (player != audio) return;
        if (remaining < 0 || --remaining > 0) { audio.start(); repeated(); }
        else { release(); transition(READY); }
    }
    private synchronized void failed(android.media.MediaPlayer player) {
        if (player == audio) { release(); transition(ERROR); }
    }
    private void release() { if (audio != null) { audio.release(); audio = null; } }
    public synchronized void stop() { release(); transition(data == null ? NO_DATA : READY); }
    public synchronized void pause() { if (state == PLAYING) { audio.pause(); transition(PAUSED); } }
    public synchronized void resume() { if (state == PAUSED) { audio.start(); applyPitch(); transition(PLAYING); } }
    public int getCurrent() { return audio == null ? 0 : audio.getCurrentPosition(); }
    public int getVolume() { return volume; }
    public synchronized void setVolume(int value) { volume = Math.max(0, Math.min(127, value)); applyVolume(); }
    private void applyVolume() { if (audio != null) audio.setVolume(volume / 127f, volume / 127f); }
    public synchronized void setTranspose(int shift) { transpose = Math.max(-12, Math.min(12, shift)); if (state == PLAYING) applyPitch(); }
    public int getTranspose() { return transpose; }
    private void applyPitch() { audio.setPlaybackParams(audio.getPlaybackParams().setPitch((float)Math.pow(2, transpose / 12.0))); }
    // Audio-only scores have no visual bounds.
    public void setBounds(int x, int y, int w, int h) {}
    public void addSmafPlayerListener(SmafPlayerListener listener) { if (listener != null) listeners.addIfAbsent(listener); }
    public void removeSmafPlayerListener(SmafPlayerListener listener) { listeners.remove(listener); }
}
