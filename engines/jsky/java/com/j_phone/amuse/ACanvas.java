/* SPDX-License-Identifier: GPL-3.0-only */
package com.j_phone.amuse;

import com.jblend.graphics.sprite.SpriteCanvas;

/** The JOCL surface allocates its sprite framebuffer at construction. */
public abstract class ACanvas extends SpriteCanvas {
    protected ACanvas() {
        this(256, 256, 0, 0);
    }

    public ACanvas(int palettes, int patterns, int width, int height) {
        super(palettes, patterns);
        createFrameBuffer(width == 0 ? getWidth() : width, height == 0 ? getHeight() : height);
    }

    public void flush(int x, int y) {
        drawFrameBuffer(x, y);
    }
}
