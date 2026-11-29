package com.jblend.media.png;

import com.jblend.media.MediaPlayer;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Displayable;
import javax.microedition.util.ContextHolder;

public class PngPlayer extends MediaPlayer {
    private PngData data;
    private int x, y, width, height;
    public PngPlayer() {}
    public PngPlayer(PngData data) { setData(data); }
    public void setData(PngData next) {
        data = next;
        if (next != null) { width = next.getWidth(); height = next.getHeight(); }
        transition(next == null ? NO_DATA : READY);
    }
    public void setBounds(int x, int y, int width, int height) {
        this.x = x; this.y = y; this.width = width; this.height = height;
    }
    public void play(int count) {
        if (data == null || width <= 0 || height <= 0) return;
        Displayable current = ContextHolder.getActivity().getCurrent();
        if (current instanceof Canvas) {
            ((Canvas) current).drawGuestMediaImage(data.image, x, y, width, height);
            transition(PLAYING); transition(READY);
        }
    }
    public void stop() { if (data != null) transition(READY); }
    public void pause() { stop(); }
    public void resume() { play(); }
}
