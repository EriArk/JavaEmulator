/* SPDX-License-Identifier: GPL-3.0-only */
package com.jblend.graphics.sprite;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/** J-PHONE's virtual drawing surface and independently composited sprite frame. */
public abstract class SpriteCanvas extends Canvas {
    private final int[] palette;
    private final byte[][] patterns;
    private final int[] tile = new int[64];
    private Image virtual, frame;
    private Graphics output;
    private boolean presented;

    public SpriteCanvas(int numPalettes, int numPatterns) {
        palette = new int[numPalettes];
        patterns = new byte[numPatterns][64];
    }

    public void createFrameBuffer(int width, int height) { frame = Image.createImage(width, height, 0); }
    public void disposeFrameBuffer() { frame = null; }

    private Image virtualSurface() {
        if (virtual == null || virtual.getWidth() != getWidth() || virtual.getHeight() != getHeight())
            virtual = Image.createImage(getWidth(), getHeight());
        return virtual;
    }

    @Override protected final void paintGuestFrame(Graphics target) {
        Image surface = virtualSurface();
        output = target;
        presented = false;
        try {
            paint(surface.getGraphics());
            if (!presented) target.drawImage(surface, 0, 0, Graphics.TOP | Graphics.LEFT);
        } finally {
            output = null;
        }
    }

    public void copyArea(int sx, int sy, int width, int height, int tx, int ty) {
        if (frame != null) frame.getSingleGraphics().drawRegion(virtualSurface(), sx, sy, width, height,
                0, tx, ty, Graphics.TOP | Graphics.LEFT);
    }

    public void drawFrameBuffer(int x, int y) {
        if (frame == null) return;
        if (output == null) flushBuffer(frame, x, y);
        else {
            output.drawImage(frame, x, y, Graphics.TOP | Graphics.LEFT);
            presented = true;
        }
        frame.getBitmap().eraseColor(0);
    }

    public void setPalette(int index, int color) { palette[index] = color | 0xff000000; }
    public void setPattern(int index, byte[] pattern) { System.arraycopy(pattern, 0, patterns[index], 0, 64); }

    public static short createCharacterCommand(int bank, boolean transparent, int rotation,
            boolean flipY, boolean flipX, int pattern) {
        return (short) ((bank & 7) << 13 | (transparent ? 0x1000 : 0) | (rotation & 3) << 10
                | (flipY ? 0x200 : 0) | (flipX ? 0x100 : 0) | (pattern & 255));
    }

    public void drawSpriteChar(short command, short x, short y) {
        if (frame != null) drawTile(frame, command, x, y, (command & 0x1000) != 0);
    }

    public void drawBackground(short command, short column, short row) {
        drawTile(virtualSurface(), command, column * 8, row * 8, false);
    }

    private void drawTile(Image target, short command, int x, int y, boolean transparent) {
        byte[] pattern = patterns[command & 255];
        int bank = (command & 0xe000) >>> 8;
        int rotation = (command >>> 10) & 3;
        for (int i = 0; i < 64; i++) {
            int px = i % 8, py = i / 8;
            int dx, dy;
            switch (rotation) {
                case 1: dx = 7 - py; dy = px; break;
                case 2: dx = 7 - px; dy = 7 - py; break;
                case 3: dx = py; dy = 7 - px; break;
                default: dx = px; dy = py;
            }
            if ((command & 0x100) != 0) dx = 7 - dx;
            if ((command & 0x200) != 0) dy = 7 - dy;
            int color = pattern[i] & 255;
            tile[dy * 8 + dx] = transparent && color == 0 ? 0 : palette[(bank + color) & 255];
        }
        target.getSingleGraphics().drawRGB(tile, 0, 8, x, y, 8, 8, true);
    }
}
