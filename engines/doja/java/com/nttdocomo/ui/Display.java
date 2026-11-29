// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

public final class Display {
    private static Frame current;
    private Display() {}
    public static void setCurrent(Frame frame) {
        current = frame;
        javax.microedition.lcdui.Display.getDisplay(IApplication.getCurrentApp()).setCurrent(frame.surface);
    }
    public static Frame getCurrent() { return current; }
    public static int getWidth() { return current == null ? javax.microedition.lcdui.Displayable.getVirtualWidth() : current.getWidth(); }
    public static int getHeight() { return current == null ? javax.microedition.lcdui.Displayable.getVirtualHeight() : current.getHeight(); }
}
