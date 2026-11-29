// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

public final class Graphics extends com.nttdocomo.ui.graphics3d.PolygonRenderer {
    @Override
    protected android.graphics.Canvas renderTarget() { return g.getCanvas(); }

    private javax.microedition.lcdui.Graphics g;
    private final java.util.concurrent.locks.Lock drawing;
    private static final int[] TRANSFORMS = {0,2,1,3,6,5,4,7};
    private int flip;
    private final Runnable present;
    private int locks;
    Graphics(javax.microedition.lcdui.Graphics target,Runnable present,java.util.concurrent.locks.Lock drawing) {
        g = target; this.present = present; this.drawing = drawing;
    }
    void setTarget(javax.microedition.lcdui.Graphics target) { g = target; }
    void reset(int w,int h) { g.reset(0,0,w,h); flip = 0; }
    public void setFlipMode(int mode) { flip = TRANSFORMS[mode]; }
    public void lock() { if (drawing != null) drawing.lock(); locks++; }
    public void unlock(boolean flush) {
        if (locks == 0) return;
        locks--;
        if (drawing != null) drawing.unlock();
        if (flush && locks == 0 && present != null) present.run();
    }
    public void setColor(int color) { g.setColorAlpha(color); }
    public static int getColorOfRGB(int r, int g, int b) { return 0xff000000 | (r & 255) << 16 | (g & 255) << 8 | b & 255; }
    public static int getColorOfRGB(int r, int g, int b, int alpha) {
        return (alpha << 24) | (getColorOfRGB(r, g, b) & 0xffffff);
    }
    public void drawArc(int x, int y, int w, int h, int start, int sweep) {
        g.drawArc(x, y, w, h, start, sweep);
    }
    public void fillArc(int x, int y, int w, int h, int start, int sweep) {
        g.fillArc(x, y, w, h, start, sweep);
    }
    public void fillPolygon(int[] xs, int[] ys, int count) {
        if (count >= 3) g.fillPolygon(xs, 0, ys, 0, count);
    }
    public void drawPolyline(int[] xs, int[] ys, int count) {
        for (int i = 1; i < count; i++) g.drawLine(xs[i-1], ys[i-1], xs[i], ys[i]);
    }
    public static int getColorOfName(int i) {
        int[] colors = {0,255,65280,65535,0xff0000,0xff00ff,0xffff00,0xffffff,0x808080,128,
                0x008000,0x008080,0x800000,0x800080,0x808000,0xc0c0c0};
        return 0xff000000 | colors[i];
    }
    public void fillRect(int x,int y,int w,int h) { g.fillRect(x,y,w,h); }
    public void drawRect(int x,int y,int w,int h) { g.drawRect(x,y,w,h); }
    public void drawLine(int x,int y,int x2,int y2) { g.drawLine(x,y,x2,y2); }
    public void drawString(String text,int x,int y) { g.drawString(text,x,y,g.BASELINE | g.LEFT); }
    public void drawImage(Image image,int x,int y) { drawImage(image,x,y,0,0,image.getWidth(),image.getHeight()); }
    public void drawImage(Image image,int x,int y,int sx,int sy,int w,int h) {
        if (image.getAlpha() == 255) {
            g.drawRegion(image.base, sx, sy, w, h, flip, x, y, g.TOP | g.LEFT);
            return;
        }
        drawScaledImage(image, x, y, flip >= 4 ? h : w, flip >= 4 ? w : h, sx, sy, w, h);
    }
    public void drawScaledImage(Image image, int x, int y, int w, int h, int sx, int sy, int sw, int sh) {
        if (w <= 0 || h <= 0 || sw <= 0 || sh <= 0 || image.getAlpha() == 0) return;
        android.graphics.Canvas target = g.getCanvas();
        int saved = target.save();
        try {
            target.translate(x, y);
            target.scale(w / (float)(flip >= 4 ? sh : sw), h / (float)(flip >= 4 ? sw : sh));
            if (image.getAlpha() < 255)
                target.saveLayerAlpha(0, 0, flip >= 4 ? sh : sw, flip >= 4 ? sw : sh, image.getAlpha());
            g.drawRegion(image.base, sx, sy, sw, sh, flip, 0, 0, g.TOP | g.LEFT);
        } finally {
            target.restoreToCount(saved);
        }
    }
    public void setFont(Font font) { g.setFont(font.base); }
    public void setOrigin(int x,int y) { g.translate(x-g.getTranslateX(),y-g.getTranslateY()); }
    public void setClip(int x,int y,int w,int h) { g.setClip(x,y,w,h); }
}
