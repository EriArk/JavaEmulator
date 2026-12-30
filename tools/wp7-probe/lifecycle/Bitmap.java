// SPDX-License-Identifier: GPL-3.0-only
package android.graphics;

/** Separate a completed pixel copy from the subsequent canvas submission. */
public final class Bitmap {
    public enum Config { ARGB_8888 }
    public static int[] last;
    public static Runnable onCopy;

    public static Bitmap createBitmap(int width, int height, Config config) { return new Bitmap(); }

    public void setPixels(int[] pixels, int offset, int stride, int x, int y, int width, int height) {
        last = pixels.clone();
        if (onCopy != null) onCopy.run();
    }
}
