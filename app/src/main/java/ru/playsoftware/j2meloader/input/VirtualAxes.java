// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

/** A captured touch stick owns only its axis pair. Releasing it restores the physical position. */
public final class VirtualAxes {
    public interface Output { void send(float lx, float ly, float rx, float ry); }
    private final Output output;
    private final boolean[] active = new boolean[2];
    private final float[] touch = new float[4], pad = new float[4];

    public VirtualAxes(Output output) { this.output = output; }
    public void physical(float lx, float ly, float rx, float ry) {
        pad[0] = lx; pad[1] = ly; pad[2] = rx; pad[3] = ry;
        publish();
    }
    public void touch(int side, boolean captured, float x, float y) {
        active[side] = captured;
        touch[2 * side] = x; touch[2 * side + 1] = y;
        publish();
    }
    private void publish() {
        float[] left = active[0] ? touch : pad, right = active[1] ? touch : pad;
        output.send(left[0], left[1], right[2], right[3]);
    }
}
