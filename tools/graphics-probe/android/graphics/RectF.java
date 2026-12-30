/* SPDX-License-Identifier: GPL-3.0-only */
package android.graphics;

public final class RectF {
    public final float left, top, right, bottom;

    public RectF(float left, float top, float right, float bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }
    public boolean isEmpty() { return right <= left || bottom <= top; }
    public float width() { return right - left; }
    public float height() { return bottom - top; }
    public float centerX() { return (left + right) / 2; }
    public float centerY() { return (top + bottom) / 2; }
}
