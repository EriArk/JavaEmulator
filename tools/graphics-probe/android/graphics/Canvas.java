/* SPDX-License-Identifier: GPL-3.0-only */
package android.graphics;

/** Record only the paint alpha submitted by LcdEffect, without rasterizing. */
public final class Canvas {
    public int wash = -1, grid = -1;

    public int save() { return 1; }
    public void restoreToCount(int count) { }
    public boolean clipRect(RectF bounds) { return !bounds.isEmpty(); }
    public void translate(float x, float y) { }
    public void rotate(float degrees) { }
    public void drawRect(float left, float top, float right, float bottom, Paint paint) {
        wash = paint.color >>> 24;
    }
    public void drawLines(float[] lines, Paint paint) {
        grid = paint.color >>> 24;
    }
}
