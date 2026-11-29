package com.jblend.media;

import java.util.concurrent.CopyOnWriteArrayList;

public abstract class MediaPlayer {
    public static final int NO_DATA = 0, READY = 1, PLAYING = 2, PAUSED = 3, ERROR = 65536;
    private final CopyOnWriteArrayList<MediaPlayerListener> listeners = new CopyOnWriteArrayList<>();
    protected volatile int state = NO_DATA;
    public int getState() { return state; }
    public void addMediaPlayerListener(MediaPlayerListener listener) { if (listener != null) listeners.addIfAbsent(listener); }
    public void removeMediaPlayerListener(MediaPlayerListener listener) { listeners.remove(listener); }
    protected void transition(int next) {
        if (state == next) return;
        state = next;
        for (MediaPlayerListener listener : listeners) listener.playerStateChanged(this);
    }
    protected void repeated() { for (MediaPlayerListener listener : listeners) listener.playerRepeated(this); }
    public void play() { play(1); }
    public void play(boolean loop) { play(loop ? -1 : 1); }
    public abstract void play(int count);
    public abstract void stop();
    public abstract void pause();
    public abstract void resume();
}
