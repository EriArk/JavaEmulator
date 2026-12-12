package ru.playsoftware.j2meloader.input;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Stateful controller input, independent of Android views and MIDlet threads. */
public final class ControllerInput {
    public static final int UNBOUND = Integer.MIN_VALUE;
    public static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8;
    public static final int STICK_UP = -1001, STICK_DOWN = -1002;
    public static final int STICK_LEFT = -1003, STICK_RIGHT = -1004;
    public static final int STICK_UL = -1005, STICK_UR = -1006;
    public static final int STICK_DL = -1007, STICK_DR = -1008;
    public static final int RIGHT_STICK_UP = -1021, RIGHT_STICK_DOWN = -1022;
    public static final int RIGHT_STICK_LEFT = -1023, RIGHT_STICK_RIGHT = -1024;
    public static final int RIGHT_STICK_UL = -1025, RIGHT_STICK_UR = -1026;
    public static final int RIGHT_STICK_DL = -1027, RIGHT_STICK_DR = -1028;
    public static final int DPAD_UL = -1011, DPAD_UR = -1012;
    public static final int DPAD_DL = -1013, DPAD_DR = -1014;

    public interface Mapping { int get(int input); }
    public interface Sink {
        void press(int key);
        void release(int key);
        void repeat(int key);
    }

    private static final class Device {
        final Set<Integer> buttons = new LinkedHashSet<>();
        int dpad, hat, stick, rightStick;
        boolean leftTrigger, rightTrigger;
    }

    private final Mapping mapping;
    private final Sink sink;
    private final Map<Integer, Device> devices = new LinkedHashMap<>();
    private Set<Integer> held = new LinkedHashSet<>();
    private static final int SHORTCUT = Integer.MAX_VALUE;
    private java.util.function.IntSupplier shortcutKey = () -> 0;
    private java.util.function.Consumer<Boolean> shortcut = down -> { };

    public synchronized void shortcut(java.util.function.IntSupplier key, java.util.function.Consumer<Boolean> action) {
        clear(); shortcutKey = key; shortcut = action;
    }
    private ControllerZones zones;
    public synchronized void touchZones(ControllerZones next) { clear(); zones = next; }
    private boolean dpadStick() { return zones != null && zones.bound(ControllerZones.DPAD_STICK); }
    public boolean hasTouchButton(int code) {
        return (direction(code) != 0 && dpadStick()) || (zones != null && zones.buttonTarget(code) != 0);
    }
    public boolean mapsTo(int input, int key) { return mapped(input) == key; }

    private int target(int code) {
        int zone = zones == null ? 0 : zones.buttonTarget(code);
        return zone == 0 ? mapping.get(code) : zone;
    }
    private int mapped(int input) {
        if (hasTouchButton(input)) return zones.buttonTarget(input);
        return input != 0 && input == shortcutKey.getAsInt() ? SHORTCUT : mapping.get(input);
    }

    public ControllerInput(Mapping mapping, Sink sink) {
        this.mapping = mapping;
        this.sink = sink;
    }

    // Android's stable DPAD key codes; keeping these here permits plain JVM tests.
    public static int direction(int key) {
        switch (key) {
            case 19: return UP;
            case 20: return DOWN;
            case 21: return LEFT;
            case 22: return RIGHT;
            default: return 0;
        }
    }

    public static int diagonal(int mask, boolean stick) {
        switch (mask) {
            case UP | LEFT: return stick ? STICK_UL : DPAD_UL;
            case UP | RIGHT: return stick ? STICK_UR : DPAD_UR;
            case DOWN | LEFT: return stick ? STICK_DL : DPAD_DL;
            case DOWN | RIGHT: return stick ? STICK_DR : DPAD_DR;
            default: return 0;
        }
    }

    public static int rightDiagonal(int mask) {
        int left = diagonal(mask, true);
        return left == 0 ? 0 : left - 20;
    }

    public static boolean isDiagonal(int input) {
        return (input <= STICK_UL && input >= STICK_DR) || (input <= DPAD_UL && input >= DPAD_DR)
                || (input <= RIGHT_STICK_UL && input >= RIGHT_STICK_DR);
    }

    public static int axisMask(float x, float y, int previous) {
        int result = 0;
        if (x < -threshold(previous, LEFT)) result |= LEFT;
        if (x > threshold(previous, RIGHT)) result |= RIGHT;
        if (y < -threshold(previous, UP)) result |= UP;
        if (y > threshold(previous, DOWN)) result |= DOWN;
        return result;
    }

    private static float threshold(int mask, int bit) {
        return (mask & bit) != 0 ? 0.30f : 0.45f;
    }

    public synchronized void key(int deviceId, int input, boolean down, boolean repeat) {
        Device device = devices.computeIfAbsent(deviceId, id -> new Device());
        int bit = direction(input);
        if (repeat) {
            if (!down || (bit != 0 ? (device.dpad & bit) == 0 : !device.buttons.contains(input))) return;
            if (bit != 0 && dpadStick()) return;
            Set<Integer> repeated = new LinkedHashSet<>();
            if (bit != 0) addDirections(repeated, device.dpad | device.hat, false);
            else add(repeated, mapped(input));
            for (int key : repeated) if (key != SHORTCUT && !ControllerZones.isButton(key) && held.contains(key)) sink.repeat(key);
            return;
        }
        if (bit != 0) device.dpad = down ? device.dpad | bit : device.dpad & ~bit;
        else if (down) device.buttons.add(input);
        else device.buttons.remove(input);
        reconcile();
    }

    public synchronized void axes(int deviceId, float x, float y, float hatX, float hatY,
                     float leftTrigger, float rightTrigger) {
        axes(deviceId, x, y, hatX, hatY, leftTrigger, rightTrigger, 0, 0);
    }

    public synchronized void axes(int deviceId, float x, float y, float hatX, float hatY,
                     float leftTrigger, float rightTrigger, float rightX, float rightY) {
        Device device = devices.computeIfAbsent(deviceId, id -> new Device());
        device.stick = zones != null && zones.stick(deviceId, ControllerZones.LEFT_STICK, x, y) ? 0 : axisMask(x, y, device.stick);
        device.rightStick = zones != null && zones.stick(deviceId, ControllerZones.RIGHT_STICK, rightX, rightY) ? 0 : axisMask(rightX, rightY, device.rightStick);
        device.hat = axisMask(hatX, hatY, device.hat);
        device.leftTrigger = leftTrigger > (device.leftTrigger ? 0.30f : 0.55f);
        device.rightTrigger = rightTrigger > (device.rightTrigger ? 0.30f : 0.55f);
        reconcile();
    }

    public synchronized void removeDevice(int deviceId) {
        devices.remove(deviceId);
        if (zones != null) zones.removeDevice(deviceId);
        reconcile();
    }

    public synchronized void clear() {
        devices.clear();
        reconcile();
        if (zones != null) zones.clear();
    }

    private void reconcile() {
        Set<Integer> next = new LinkedHashSet<>();
        boolean simulateStick = dpadStick();
        int pad = 0;
        for (Device device : devices.values()) {
            if (simulateStick) {
                // Take both axes from the same pad, even with several devices connected.
                if (pad == 0) pad = device.dpad | device.hat;
            }
            else addDirections(next, device.dpad | device.hat, false);
            addDirections(next, device.stick, true);
            addRightDirections(next, device.rightStick);
            for (int button : device.buttons) add(next, mapped(button));
            if (device.leftTrigger) add(next, mapped(104));
            if (device.rightTrigger) add(next, mapped(105));
        }
        // Release replaced cardinal outputs before pressing a diagonal. Output sets
        // also prevent a second source from releasing a key that is still held.
        for (int key : held) if (!next.contains(key)) {
            if (key == SHORTCUT) shortcut.accept(false);
            else if (zones != null && ControllerZones.isButton(key)) zones.button(key, false);
            else sink.release(key);
        }
        if (zones != null) zones.dpad(pad);
        for (int key : next) if (!held.contains(key)) {
            if (key == SHORTCUT) shortcut.accept(true);
            else if (zones != null && ControllerZones.isButton(key)) zones.button(key, true);
            else sink.press(key);
        }
        held = next;
    }

    private void addDirections(Set<Integer> output, int mask, boolean stick) {
        int diagonal = diagonal(mask, stick);
        boolean zoneDirection = !stick && zones != null && (
                (mask & UP) != 0 && hasTouchButton(19) || (mask & DOWN) != 0 && hasTouchButton(20) ||
                (mask & LEFT) != 0 && hasTouchButton(21) || (mask & RIGHT) != 0 && hasTouchButton(22));
        int target = diagonal == 0 || zoneDirection ? 0 : mapping.get(diagonal);
        if (target != 0) {
            add(output, target);
            return;
        }
        if ((mask & UP) != 0) add(output, target(stick ? STICK_UP : 19));
        if ((mask & DOWN) != 0) add(output, target(stick ? STICK_DOWN : 20));
        if ((mask & LEFT) != 0) add(output, target(stick ? STICK_LEFT : 21));
        if ((mask & RIGHT) != 0) add(output, target(stick ? STICK_RIGHT : 22));
    }

    private void addRightDirections(Set<Integer> output, int mask) {
        int diagonal = rightDiagonal(mask);
        int target = diagonal == 0 ? 0 : mapping.get(diagonal);
        if (target != 0) {
            add(output, target);
            return;
        }
        if ((mask & UP) != 0) add(output, mapping.get(RIGHT_STICK_UP));
        if ((mask & DOWN) != 0) add(output, mapping.get(RIGHT_STICK_DOWN));
        if ((mask & LEFT) != 0) add(output, mapping.get(RIGHT_STICK_LEFT));
        if ((mask & RIGHT) != 0) add(output, mapping.get(RIGHT_STICK_RIGHT));
    }

    private static void add(Set<Integer> output, int key) {
        if (key != 0 && key != UNBOUND) output.add(key);
    }
}
