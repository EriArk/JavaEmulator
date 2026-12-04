// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import com.mascotcapsule.micro3d.v3.Effect3D;
import com.mascotcapsule.micro3d.v3.FigureLayout;
import com.nttdocomo.opt.ui.j3d.PrimitiveArray;
import com.nttdocomo.opt.ui.j3d.Texture;

public final class Graphics extends com.nttdocomo.ui.graphics3d.PolygonRenderer implements com.nttdocomo.opt.ui.j3d.Graphics3D {
    private final FigureLayout layout = new FigureLayout();
    private final Effect3D effect = new Effect3D();
    private final com.mascotcapsule.micro3d.v3.Graphics3D renderer = new com.mascotcapsule.micro3d.v3.Graphics3D();
    private android.graphics.Rect clip3D;
    private Texture texture;
    public void setClipRect3D(int x, int y, int w, int h) { clip3D = new android.graphics.Rect(x,y,x+w,y+h); }
    public void setScreenCenter(int x, int y) { layout.setCenter(x, y); }
    public void setScreenView(int w, int h) { layout.setParallelSize(w, h); }
    public void enableSemiTransparent(boolean enable) { effect.setSemiTransparentEnabled(enable); }
    public void setPrimitiveTextureArray(Texture value) { texture = value; }
    public void setPrimitiveTexture(int index) {
        if (index != 0) throw new IndexOutOfBoundsException("No texture at " + index);
    }
    public void renderPrimitives(PrimitiveArray primitives, int attributes) {
        int x = g.getClipX(), y = g.getClipY(), w = g.getClipWidth(), h = g.getClipHeight();
        try {
            if (clip3D != null) g.clipRect(clip3D.left, clip3D.top, clip3D.width(), clip3D.height());
            renderer.bind(g);
            try {
                primitives.render(renderer, texture, layout, effect, attributes);
                renderer.flush();
            } finally { renderer.release(g); }
        } finally { g.setClip(x,y,w,h); }
    }
    public void flush() { /* Each primitive batch is presented before returning to 2D drawing. */ }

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
    Frame owner;
    public void clearRect(int x, int y, int width, int height) {
        int color = g.getColor();
        g.setColorAlpha(owner == null ? 0xffffffff : owner.background);
        g.fillRect(x, y, width, height);
        g.setColorAlpha(color);
    }
    private boolean colorPictographs;
    public void setPictoColorEnabled(boolean enabled) { colorPictographs = enabled; }
    public void drawImage(Image image, int[] affine) {
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        matrix.setValues(new float[]{affine[0]/4096f, affine[1]/4096f, affine[2]/4096f,
                affine[3]/4096f, affine[4]/4096f, affine[5]/4096f, 0, 0, 1});
        android.graphics.Canvas canvas = g.getCanvas();
        int save = canvas.save();
        try { canvas.concat(matrix); drawImage(image, 0, 0); }
        finally { canvas.restoreToCount(save); }
    }
    public void fillRect(int x,int y,int w,int h) { g.fillRect(x,y,w,h); }
    public void drawRect(int x,int y,int w,int h) { g.drawRect(x,y,w,h); }
    public void drawLine(int x,int y,int x2,int y2) { g.drawLine(x,y,x2,y2); }
    public void drawString(String text,int x,int y) {
        if (colorPictographs || !containsPictograph(text)) {
            g.drawString(text,x,y,g.BASELINE | g.LEFT);
            return;
        }
        // Tint the glyph mask in monochrome mode, including Android colour-font glyphs.
        android.graphics.Paint ink = new android.graphics.Paint();
        ink.setColorFilter(new android.graphics.PorterDuffColorFilter(g.getColor(),
                android.graphics.PorterDuff.Mode.SRC_IN));
        android.graphics.Canvas canvas = g.getCanvas();
        int layer = canvas.saveLayer(null, ink);
        try { g.drawString(text,x,y,g.BASELINE | g.LEFT); }
        finally { canvas.restoreToCount(layer); }
    }
    private static boolean containsPictograph(String text) {
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if (Character.getType(cp) == Character.PRIVATE_USE || (cp >= 0x1f000 && cp <= 0x1faff))
                return true;
            i += Character.charCount(cp);
        }
        return false;
    }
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
