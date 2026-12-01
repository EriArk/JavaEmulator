// SPDX-License-Identifier: Apache-2.0
package javax.microedition.lcdui.keyboard;

/** Portable snapshot of the inherited keyboard. Anchors use the original key order and pixel offsets. */
public final class LegacyLayout {
    public static final int KEYS = 28;
    public int variant, alpha, shape, hideDelay;
    public boolean forceOpacity;
    public int background, foreground, selectedBackground, selectedForeground, outline;
    public int[] origins = new int[KEYS], modes = new int[KEYS];
    public boolean[] visible = new boolean[KEYS];
    public float[] dx = new float[KEYS], dy = new float[KEYS], scales = new float[12];

    public boolean valid() {
        if (variant < 0 || variant > 6 || alpha < 0 || alpha > 255 || shape < 0 || shape > 2
                || hideDelay < 0 || origins == null || modes == null || visible == null || dx == null || dy == null
                || origins.length != KEYS || modes.length != KEYS || visible.length != KEYS
                || dx.length != KEYS || dy.length != KEYS || scales == null || scales.length != 12) return false;
        for (float scale : scales) if (!Float.isFinite(scale) || scale <= 0) return false;
        for (int i = 0; i < KEYS; i++) {
            if (!Float.isFinite(dx[i]) || !Float.isFinite(dy[i])) return false;
            int key = i;
            for (int depth = 0; key != -1; depth++) {
                if (key < 0 || key >= KEYS || depth == KEYS) return false;
                key = origins[key];
            }
        }
        return true;
    }
}
