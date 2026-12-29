// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.util.Arrays;

/** Nearest-neighbour SpriteBatch drawing into an opaque ARGB back buffer. */
final class Screen {
    static final class Rect {
        final int x, y, width, height;
        Rect(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    int width = 800, height = 480;
    int[] pixels;
    private int budget;
    private boolean batch;

    void allocate() {
        require(width > 0 && height > 0 && width <= 1600 && height <= 1600 && width * height <= 1048576,
                "Unsupported XNA back buffer size");
        pixels = new int[width * height];
        Arrays.fill(pixels, 0xff000000);
    }

    /** The SurfaceView itself is fitted to the game, so touch zones and its snapshot agree. */
    static Rect fit(int viewWidth, int viewHeight, int width, int height) {
        int w = Math.min(viewWidth, Math.round((float) width * viewHeight / height));
        int h = Math.min(viewHeight, Math.round((float) height * viewWidth / width));
        return new Rect((viewWidth - w) / 2, (viewHeight - h) / 2, w, h);
    }

    static float coordinate(float point, int viewSize, int gameSize) {
        return Math.max(0, Math.min(gameSize - 1, point * gameSize / Math.max(1, viewSize)));
    }

    void start() { budget = 4 * 1024 * 1024; }
    void finish() { require(!batch, "Missing SpriteBatch.End"); }
    void begin() { require(!batch, "Nested SpriteBatch.Begin"); batch = true; }
    void end() { require(batch, "Missing SpriteBatch.Begin"); batch = false; }

    void clear(int color) {
        charge(pixels.length);
        Arrays.fill(pixels, 0xff000000 | color);
    }

    private void charge(int count) {
        budget -= count;
        require(budget >= 0, "XNA drawing limit reached");
    }

    private static int blend(int component, int tint, int dest, int inv) {
        int mix = (component & 255) * (tint & 255) + (dest & 255) * inv;
        return Math.min(255, (mix + 127) / 255);
    }

    void draw(Xap.Texture texture, Object destination, int tint) {
        require(batch, "Draw outside SpriteBatch");
        Rect rect;
        if (destination instanceof Touches.Point) {
            Touches.Point p = (Touches.Point) destination;
            rect = new Rect((int) p.x, (int) p.y, texture.width, texture.height);
        } else {
            rect = (Rect) destination;
        }
        if (rect.width <= 0 || rect.height <= 0) return;
        int left = Math.max(0, rect.x), top = Math.max(0, rect.y);
        int right = (int) Math.min(width, (long) rect.x + rect.width);
        int bottom = (int) Math.min(height, (long) rect.y + rect.height);
        if (left >= right || top >= bottom) return;
        charge((right - left) * (bottom - top));
        for (int y = top; y < bottom; y++) {
            int row = (int) (((long) y - rect.y) * texture.height / rect.height) * texture.width;
            for (int x = left; x < right; x++) {
                int src = texture.pixels[row + (int) (((long) x - rect.x) * texture.width / rect.width)];
                int index = y * width + x;
                if (tint == -1 && src >>> 24 == 255) {
                    pixels[index] = src;
                    continue;
                }
                int inv = 255 - ((src >>> 24) * (tint >>> 24) + 127) / 255;
                int dst = pixels[index];
                pixels[index] = 0xff000000 |
                        blend(src >>> 16, tint >>> 16, dst >>> 16, inv) << 16 |
                        blend(src >>> 8, tint >>> 8, dst >>> 8, inv) << 8 |
                        blend(src, tint, dst, inv);
            }
        }
    }
}
