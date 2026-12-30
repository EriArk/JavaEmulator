// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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

        boolean inside(Xap.Texture texture) {
            return x >= 0 && y >= 0 && width > 0 && height > 0 &&
                    x <= texture.width - width && y <= texture.height - height;
        }
    }

    private static final class Sprite {
        final Xap.Texture texture;
        final Rect source;
        final double x, y, width, height;
        final int tint, effects;
        final float depth;

        Sprite(Xap.Texture texture, Rect source, double x, double y, double width, double height,
               int tint, int effects, float depth) {
            this.texture = texture;
            this.source = source;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.tint = tint;
            this.effects = effects;
            this.depth = depth;
        }
    }

    int width = 800, height = 480;
    int[] pixels;
    private int[] columns;
    private int budget, sprites, order = -1;
    private final List<Sprite> pending = new ArrayList<>();

    void allocate() {
        require(width > 0 && height > 0 && width <= 1600 && height <= 1600 && width * height <= 1048576,
                "Unsupported XNA back buffer size");
        pixels = new int[width * height];
        columns = new int[width];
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

    void start() {
        budget = 4 * 1024 * 1024;
        sprites = 4096;
    }

    void finish() { require(order == -1, "Missing SpriteBatch.End"); }

    void begin(int sort) {
        require(order == -1, "Nested SpriteBatch.Begin");
        require(sort == 0 || sort == 1 || sort == 3 || sort == 4, "Unsupported sprite sort mode");
        order = sort;
    }

    void end() {
        require(order >= 0, "Missing SpriteBatch.Begin");
        if (order == 3 || order == 4) {
            Collections.sort(pending, (a, b) -> order == 4 ?
                    Float.compare(a.depth, b.depth) : Float.compare(b.depth, a.depth));
        }
        for (Sprite sprite : pending) render(sprite);
        pending.clear();
        order = -1;
    }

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
        Rect source = new Rect(0, 0, texture.width, texture.height);
        if (destination instanceof Touches.Point) {
            Touches.Point p = (Touches.Point) destination;
            require(Float.isFinite(p.x) && Float.isFinite(p.y), "Unsupported sprite transform");
            submit(texture, source, p.x, p.y, texture.width, texture.height, tint, 0, 0);
        } else {
            submit(texture, source, (Rect) destination, tint, 0, 0);
        }
    }

    void draw(Xap.Texture texture, Touches.Point position, Rect source, int tint, float rotation,
              Touches.Point origin, float scale, int effects, float depth) {
        if (source == null) source = new Rect(0, 0, texture.width, texture.height);
        require(rotation == 0 && scale >= 0 && scale <= 1024 && (effects & ~3) == 0 &&
                depth >= 0 && depth <= 1 && Float.isFinite(position.x - origin.x * scale) &&
                Float.isFinite(position.y - origin.y * scale), "Unsupported sprite transform");
        double factor = scale;
        submit(texture, source, position.x - origin.x * factor, position.y - origin.y * factor,
                source.width * factor, source.height * factor, tint, effects, depth);
    }

    void requireBatch() { require(order >= 0, "Draw outside SpriteBatch"); }

    void submit(Xap.Texture texture, Rect source, Rect rect, int tint, int effects, float depth) {
        submit(texture, source, rect.x, rect.y, rect.width, rect.height, tint, effects, depth);
    }

    private void submit(Xap.Texture texture, Rect source, double x, double y, double w, double h,
                        int tint, int effects, float depth) {
        requireBatch();
        require(source.inside(texture), "Invalid sprite source");
        require(--sprites >= 0, "XNA sprite limit reached");
        if (w <= 0 || h <= 0) return;
        Sprite sprite = new Sprite(texture, source, x, y, w, h, tint, effects, depth);
        if (order == 1) render(sprite);
        else pending.add(sprite);
    }

    // Cover pixel centers in [start, end). Clipping must leave the texture mapping intact.
    private static int firstPixel(double edge) {
        return (int) Math.ceil(edge - 0.5);
    }

    private static int texel(int pixel, double start, double extent, int size) {
        return Math.min(size - 1, (int) ((pixel + 0.5 - start) * size / extent));
    }

    private void render(Sprite sprite) {
        Rect source = sprite.source;
        Xap.Texture texture = sprite.texture;
        int tint = sprite.tint;
        int left = Math.max(0, firstPixel(sprite.x)), top = Math.max(0, firstPixel(sprite.y));
        int right = Math.min(width, firstPixel(sprite.x + sprite.width));
        int bottom = Math.min(height, firstPixel(sprite.y + sprite.height));
        if (left >= right || top >= bottom) return;
        charge((right - left) * (bottom - top));
        // All rows use the same source columns for the supported axis-aligned draws.
        for (int x = left; x < right; x++) {
            int sx = texel(x, sprite.x, sprite.width, source.width);
            columns[x] = (sprite.effects & 1) != 0 ? source.width - sx - 1 : sx;
        }
        for (int y = top; y < bottom; y++) {
            int sy = texel(y, sprite.y, sprite.height, source.height);
            if ((sprite.effects & 2) != 0) sy = source.height - sy - 1;
            int row = (source.y + sy) * texture.width + source.x;
            for (int x = left; x < right; x++) {
                int src = texture.pixels[row + columns[x]];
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
