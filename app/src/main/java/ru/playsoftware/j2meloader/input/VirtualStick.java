// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

/** Normalized fixed-center gesture. The cap can move inside the dead zone without sending keys. */
final class VirtualStick {
    static final String[] DIRECTIONS = {"right", "down_right", "down", "down_left",
            "left", "up_left", "up", "up_right"};
    int pointer = -1, sector = -1;
    float x, y;

    boolean sample(float dx, float dy, float deadZone) {
        double distance = Math.hypot(dx, dy);
        float scale = (float) Math.max(1, distance);
        x = dx / scale;
        y = dy / scale;
        int previous = sector;
        if (distance <= (sector < 0 ? deadZone : deadZone * .75f)) {
            sector = -1;
        } else {
            double angle = Math.atan2(dy, dx) / (Math.PI / 4);
            if (sector < 0 || Math.abs(Math.IEEEremainder(angle - sector, 8)) > .60)
                sector = Math.floorMod((int) Math.floor(angle + .5), 8);
        }
        return previous != sector;
    }

    void reset() {
        pointer = sector = -1;
        x = y = 0;
    }
}
