// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

public final class Font {
    final javax.microedition.lcdui.Font base;
    private Font(javax.microedition.lcdui.Font font) { base = font; }
    public static Font getFont(int spec) {
        int size = (spec >>> 8) & 15;
        return new Font(javax.microedition.lcdui.Font.getFont(0, (spec >>> 16) & 3,
                size == 3 ? javax.microedition.lcdui.Font.SIZE_LARGE : size == 2 ? 0 : javax.microedition.lcdui.Font.SIZE_SMALL));
    }
    public static Font getFont(int type, int height) {
        if (height <= 0) throw new IllegalArgumentException("Invalid font height");
        return new Font(new javax.microedition.lcdui.Font(0, (type >>> 16) & 3, -1, height));
    }
    public static Font getDefaultFont() { return new Font(javax.microedition.lcdui.Font.getDefaultFont()); }
    public int getHeight() { return base.getHeight(); }
    public int getAscent() { return base.getBaselinePosition(); }
    public int stringWidth(String text) { return base.stringWidth(text); }
    public int getWidth(String s) { return base.stringWidth(s); }
}
