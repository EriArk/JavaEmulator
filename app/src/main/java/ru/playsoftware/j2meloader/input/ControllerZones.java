/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Turns pad inputs into contacts in guest coordinates, independently of the Android viewport. */
public final class ControllerZones {
    public static final int LEFT_STICK = -2001, RIGHT_STICK = -2002, DPAD_STICK = -2003;
    public static final int DOWN = 0, UP = 1, MOVE = 2;
    public static final float DEFAULT_RADIUS = .22f;
    private static final int BUTTON_BASE = 0x40000000;
    public interface Surface {
        int width();
        int height();
        int contacts();
        void pointer(int slot, int action, int x, int y);
    }

    // Values are [normalized x, normalized y, stick radius as a fraction of the short side].
    private final Supplier<Map<Integer, float[]>> bindings;
    private final Surface surface;
    private final Map<Integer, Contact> active = new HashMap<>();

    private static final class Contact {
        final int owner, slot;
        int x, y;
        Contact(int owner, int slot) { this.owner = owner; this.slot = slot; }
    }

    public ControllerZones(Supplier<Map<Integer, float[]>> bindings, Surface surface) {
        this.bindings = bindings;
        this.surface = surface;
    }

    private float[] binding(int source) {
        Map<Integer, float[]> map = bindings.get();
        return valid(map, source) ? map.get(source) : null;
    }

    private static boolean valid(Map<Integer, float[]> map, int source) {
        float[] b = map == null ? null : map.get(source);
        return b != null && b.length >= 3 && Float.isFinite(b[0]) && Float.isFinite(b[1])
                && Float.isFinite(b[2]);
    }

    static boolean overrides(Map<Integer, float[]> bindings, int input) {
        if (valid(bindings, input)) return true;
        if (input <= ControllerInput.STICK_UP && input >= ControllerInput.STICK_DR)
            return valid(bindings, ControllerZones.LEFT_STICK);
        if (input <= ControllerInput.RIGHT_STICK_UP && input >= ControllerInput.RIGHT_STICK_DR)
            return valid(bindings, ControllerZones.RIGHT_STICK);
        if (ControllerInput.direction(input) != 0) return valid(bindings, ControllerZones.DPAD_STICK);
        if (input <= ControllerInput.DPAD_UL && input >= ControllerInput.DPAD_DR) {
            return valid(bindings, ControllerZones.DPAD_STICK)
                    || valid(bindings, input >= ControllerInput.DPAD_UR ? 19 : 20)
                    || valid(bindings, input == ControllerInput.DPAD_UL || input == ControllerInput.DPAD_DL ? 21 : 22);
        }
        return false;
    }

    boolean bound(int source) { return binding(source) != null; }
    int buttonTarget(int source) { return source > 0 && source < 512 && bound(source) ? BUTTON_BASE + source : 0; }
    static boolean isButton(int key) { return key > BUTTON_BASE && key < BUTTON_BASE + 512; }

    void button(int target, boolean down) {
        int source = target - BUTTON_BASE;
        if (down) begin(source, 0);
        else end(source);
    }

    private Contact begin(int source, int owner) {
        float[] b = binding(source);
        int count = surface.contacts();
        if (b == null || count <= active.size()) return null;
        boolean[] used = new boolean[count];
        for (Contact c : active.values()) if (c.slot < count) used[c.slot] = true;
        int slot = 0;
        while (used[slot]) slot++;
        Contact c = new Contact(owner, slot);
        active.put(source, c);
        send(c, DOWN, b[0], b[1]);
        return c;
    }

    private void send(Contact c, int action, float x, float y) {
        int px = Math.round(Math.max(0, Math.min(1, x)) * (surface.width() - 1));
        int py = Math.round(Math.max(0, Math.min(1, y)) * (surface.height() - 1));
        if (action == MOVE && c.x == px && c.y == py) return;
        c.x = px; c.y = py;
        surface.pointer(c.slot, action, px, py);
    }

    private void end(int source) {
        Contact c = active.remove(source);
        if (c != null) surface.pointer(c.slot, UP, c.x, c.y);
    }

    boolean stick(int owner, int source, float x, float y) {
        float[] b = binding(source);
        if (b == null) return false;
        Contact c = active.get(source);
        if (c != null && c.owner != owner) return true;
        float length = (float)Math.hypot(x, y);
        if (!Float.isFinite(length) || length < (c == null ? .24f : .16f)) { end(source); return true; }
        if (c == null) c = begin(source, owner);
        if (c != null) {
            int w = Math.max(1, surface.width() - 1), h = Math.max(1, surface.height() - 1);
            float reach = Math.min(w, h) * Math.max(.04f, Math.min(1, b[2])) / Math.max(1, length);
            send(c, MOVE, b[0] + x * reach / w, b[1] + y * reach / h);
        }
        return true;
    }

    // Digital keys and HAT axes share the same contact, even while turning diagonally.
    void dpad(int mask) {
        if (!bound(DPAD_STICK)) {
            end(DPAD_STICK);
            return;
        }
        int x = ((mask & ControllerInput.RIGHT) != 0 ? 1 : 0) - ((mask & ControllerInput.LEFT) != 0 ? 1 : 0);
        int y = ((mask & ControllerInput.DOWN) != 0 ? 1 : 0) - ((mask & ControllerInput.UP) != 0 ? 1 : 0);
        stick(0, DPAD_STICK, x, y);
    }

    void removeDevice(int owner) {
        for (int source : new int[]{LEFT_STICK, RIGHT_STICK}) {
            Contact c = active.get(source);
            if (c != null && c.owner == owner) end(source);
        }
    }

    void clear() {
        while (!active.isEmpty()) end(active.keySet().iterator().next());
    }
}
