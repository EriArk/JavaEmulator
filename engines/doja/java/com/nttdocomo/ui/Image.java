// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

public final class Image {
    private int alpha = 255;
    javax.microedition.lcdui.Image base;
    Image(javax.microedition.lcdui.Image image) { base = image; }
    public static Image createImage(int width,int height) { return new Image(javax.microedition.lcdui.Image.createImage(width,height)); }
    public Graphics getGraphics() { return new Graphics(base.getGraphics(), null, null); }
    public void dispose() { base = null; }
    public int getAlpha() { return alpha; }
    public void setAlpha(int value) {
        if (value < 0 || value > 255) throw new IllegalArgumentException("Invalid alpha");
        alpha = value;
    }
    public int getWidth() { return base.getWidth(); }
    public int getHeight() { return base.getHeight(); }
}
