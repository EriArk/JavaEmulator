// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

public final class Font {
    final com.nttdocomo.ui.Font font;
    private Font(int type, int height) { font = com.nttdocomo.ui.Font.getFont(type, height); }
    public static Font getFont(int type, int height) { return new Font(type, height); }
}
