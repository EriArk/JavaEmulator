/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

/** Relative clockwise rotation of a touch or stick in screen coordinates. */
public final class RotaryGesture {
    private double previous = Double.NaN;

    public void reset() { previous = Double.NaN; }

    public float sample(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y) || x*x + y*y < .09f) {
            reset();
            return 0;
        }
        double angle = Math.atan2(y, x);
        double delta = Double.isNaN(previous) ? 0 : Math.IEEEremainder(angle - previous, 2 * Math.PI);
        previous = angle;
        return (float)Math.toDegrees(delta);
    }
}
