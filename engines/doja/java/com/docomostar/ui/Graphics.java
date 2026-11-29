// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

public final class Graphics {
    private final com.nttdocomo.ui.Graphics target;
    Graphics(com.nttdocomo.ui.Graphics target) { this.target = target; }
    public void lock() { target.lock(); }
    public void unlock(boolean present) { target.unlock(present); }
    public static int getColorOfRGB(int r, int g, int b) { return com.nttdocomo.ui.Graphics.getColorOfRGB(r,g,b); }
    public void setColor(int color) { target.setColor(color); }
    public void setFont(Font font) { target.setFont(font.font); }
    public void setFlipMode(int flip) { target.setFlipMode(flip); }
    public void drawString(String text, int x, int y) { target.drawString(text,x,y); }
    public void drawImage(Image image, int x, int y) { target.drawImage(image.image,x,y); }
}
