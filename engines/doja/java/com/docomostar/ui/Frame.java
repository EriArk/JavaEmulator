// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

public abstract class Frame {
    abstract com.nttdocomo.ui.Frame host();
    public int getWidth() { return host().getWidth(); }
    public int getHeight() { return host().getHeight(); }
    public void setSoftLabel(int key, String label) { host().setSoftLabel(key, label); }
}
