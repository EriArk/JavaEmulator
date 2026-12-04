// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import javax.microedition.lcdui.Font;

public class Frame {
    private final String[] labels = {"", ""};
    int background = 0xffffffff;
    public void setBackground(int color) { background = color; }
    final Surface surface = new Surface();
    public final int getWidth() { return surface.getWidth(); }
    public final int getHeight() { return surface.getHeight(); }
    private int labelHeight() {
        return labels[0].isEmpty() && labels[1].isEmpty() ? 0 : Font.getFont(0, 0, Font.SIZE_SMALL).getHeight();
    }
    public void setSoftLabel(int key, String label) {
        labels[key] = label == null ? "" : label;
        surface.repaint();
    }
    final class Surface extends javax.microedition.lcdui.Canvas {
        Surface() { setFullScreenMode(true); }
        protected void paint(javax.microedition.lcdui.Graphics g) {
            int y = Math.max(1,getHeight()-labelHeight());
            if (Frame.this instanceof Canvas) ((Canvas) Frame.this).render(g,y);
            if (labelHeight() == 0) return;
            g.reset(0, 0, getWidth(), getHeight());
            g.setColor(0x202020);
            g.fillRect(0, y, getWidth(), labelHeight());
            g.setColor(0xffffff);
            g.setFont(Font.getFont(0, 0, Font.SIZE_SMALL));
            g.drawString(labels[0], 1, y, g.TOP | g.LEFT);
            g.drawString(labels[1], getWidth() - 1, y, g.TOP | g.RIGHT);
        }
        protected void keyPressed(int code) { input(true, code); }
        protected void keyReleased(int code) { input(false, code); }
        private void input(boolean pressed, int code) {
            if (!(Frame.this instanceof Canvas)) return;
            int key;
            if (code >= KEY_NUM0 && code <= KEY_NUM9) key = code - KEY_NUM0;
            else switch (code) {
                case KEY_STAR: key = 10; break;
                case KEY_POUND: key = 11; break;
                case KEY_SOFT_LEFT: key = 21; break;
                case KEY_SOFT_RIGHT: key = 22; break;
                default: switch (getGameAction(code)) {
                    case LEFT: key = 16; break;
                    case UP: key = 17; break;
                    case RIGHT: key = 18; break;
                    case DOWN: key = 19; break;
                    case FIRE: key = 20; break;
                    default: return;
                }
            }
            ((Canvas) Frame.this).input(pressed, key);
        }
    }
}
