// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

public final class Display {
    private Display() {}
    public static void setCurrent(Frame frame) { com.nttdocomo.ui.Display.setCurrent(frame.host()); }
}
