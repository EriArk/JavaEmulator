// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import android.graphics.Rect;
import java.util.concurrent.locks.ReentrantLock;

public abstract class Canvas extends Frame {
    private volatile int keys;
    private final ReentrantLock drawing = new ReentrantLock();
    private javax.microedition.lcdui.Image buffer;
    private Graphics direct;
    private Graphics callback;
    private final Rect destination = new Rect();

    public abstract void paint(Graphics g);
    public void processEvent(int type,int param) {}
    final void input(boolean pressed,int key) {
        int bit = 1 << key;
        keys = pressed ? keys | bit : keys & ~bit;
        processEvent(pressed ? 0 : 1,key);
    }
    public final int getKeypadState() { return keys; }
    public final void repaint() { surface.repaint(); }
    public final void repaint(int x,int y,int w,int h) { surface.repaint(); }
    private void ensureBuffer() {
        if (buffer != null && buffer.getWidth() == getWidth() && buffer.getHeight() == getHeight()) return;
        buffer = javax.microedition.lcdui.Image.createImage(getWidth(),getHeight());
        if (direct == null) direct = new Graphics(buffer.getGraphics(),this::repaint,drawing);
        else direct.setTarget(buffer.getGraphics());
        callback = new Graphics(buffer.getGraphics(),null,null);
        direct.owner = this;
        callback.owner = this;
    }
    public Graphics getGraphics() {
        drawing.lock();
        try { ensureBuffer(); return direct; }
        finally { drawing.unlock(); }
    }
    final void render(javax.microedition.lcdui.Graphics target,int height) {
        drawing.lock();
        try {
            ensureBuffer();
            callback.reset(getWidth(),getHeight());
            paint(callback);
            int w = Math.min(getWidth(),Math.round(height * (getWidth() / (float)getHeight())));
            int left = (getWidth()-w)/2;
            target.setColor(0);
            target.fillRect(0,0,getWidth(),height);
            destination.set(left,0,left+w,height);
            target.getCanvas().drawBitmap(buffer.getBitmap(),null,destination,null);
        } finally { drawing.unlock(); }
    }
}
