// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.util3d;

public final class FastMath {
    private FastMath() {}

    /** DoJa returns the slope angle in degrees modulo 180. */
    public static float atan2(float x, float y) {
        if (x == 0 && y == 0) return Float.NaN;
        double degrees = Math.toDegrees(Math.atan2(y, x));
        return (float)((degrees + 360) % 180);
    }
}
