/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

/** One crank shared by all input sources. Shoulder speed uses elapsed real time. */
final class Crank {
    boolean docked = true;
    float angle;
    private float pending;
    private boolean clockwise, counterclockwise;
    private long last;

    void turn(float degrees) {
        if (degrees == 0) return;
        docked = false;
        angle = ((angle + degrees) % 360 + 360) % 360;
        pending += degrees;
    }

    private void advance(long now) {
        if (clockwise != counterclockwise)
            turn((now-last) * (clockwise ? 180f : -180f) / 1_000_000_000f);
        last = now;
    }

    void shoulder(boolean right, boolean down, long now) {
        advance(now);
        if (right) clockwise = down;
        else counterclockwise = down;
        if (down) docked = false;
    }

    float consume(long now) {
        advance(now);
        float result = pending;
        pending = 0;
        return result;
    }

    void toggleDock(long now) {
        advance(now);
        docked = !docked;
        clockwise = counterclockwise = false;
    }

    void pause() {
        clockwise = counterclockwise = false;
    }
}
