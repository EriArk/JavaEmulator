// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

public abstract class Canvas extends Frame {
    private final com.nttdocomo.ui.Canvas surface = new com.nttdocomo.ui.Canvas() {
        public void paint(com.nttdocomo.ui.Graphics target) { Canvas.this.paint(new Graphics(target)); }
        public void processEvent(int type, int key) { Canvas.this.processEvent(type, key); }
    };
    com.nttdocomo.ui.Frame host() { return surface; }
    public Graphics getGraphics() { return new Graphics(surface.getGraphics()); }
    public int getKeypadState() { return surface.getKeypadState(); }
    public void repaint() { surface.repaint(); }
    public void processEvent(int type, int key) {}
    public abstract void paint(Graphics g);
}
