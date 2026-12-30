// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Take one snapshot per Update, retaining taps shorter than a game tick. */
final class Touches {
    static final int MOVED = 1, PRESSED = 2, RELEASED = 3;
    static final int TAP = 1, HOLD = 16, DOUBLE_TAP = 256;
    private static final long HOLD_TICKS = 10000000, DOUBLE_TICKS = 3000000;

    static final class Point {
        final float x, y;
        Point(float x, float y) { this.x = x; this.y = y; }
    }

    static final class Contact {
        final int id, state;
        final Point position;
        Contact(int id, int state, Point position) {
            this.id = id;
            this.state = state;
            this.position = position;
        }
    }

    /** Value copies have independent cursors over a single immutable Update snapshot. */
    static final class Enumerator {
        private final Contact[] items;
        private final int index;

        Enumerator(Contact[] items) { this(items, -1); }
        private Enumerator(Contact[] items, int index) { this.items = items; this.index = index; }
        Enumerator advance() { return index < items.length ? new Enumerator(items, index + 1) : this; }
        boolean valid() { return index >= 0 && index < items.length; }
        Contact current() {
            Bytes.require(valid(), "Touch enumerator has no current item");
            return items[index];
        }
        Enumerator dispose() { return new Enumerator(new Contact[0]); }
    }

    static final class Gesture {
        final int type;
        final Point position;
        final long timestamp;
        Gesture(int type, Point position, long timestamp) {
            this.type = type;
            this.position = position;
            this.timestamp = timestamp;
        }
    }

    private static final class Finger {
        int device, pointer, id;
        Point start, current;
        boolean up, cancelled;
    }

    private final List<Finger> fingers = new ArrayList<>();
    private int nextId;
    private final ArrayDeque<Gesture> gestures = new ArrayDeque<>();
    private int enabled, tracking;
    private Point anchor, lastTap;
    private long pressedAt, releasedAt;

    synchronized void enable(int flags) {
        Bytes.require((flags & ~(TAP | HOLD | DOUBLE_TAP)) == 0, "Unsupported XNA gestures");
        if (enabled != flags) resetGestures();
        enabled = flags;
    }

    synchronized int enabled() { return enabled; }
    synchronized boolean available() { return !gestures.isEmpty(); }
    synchronized Gesture read() {
        Bytes.require(!gestures.isEmpty(), "No pending XNA gesture");
        return gestures.removeFirst();
    }

    private void resetGestures() {
        gestures.clear();
        anchor = lastTap = null;
    }

    private void emit(int type, Contact point, long time) {
        if ((enabled & type) == 0) return;
        if (gestures.size() == 32) gestures.removeFirst();
        gestures.addLast(new Gesture(type, point.position, time));
    }

    private static boolean near(Point a, Point b) {
        float dx = a.x - b.x, dy = a.y - b.y;
        return dx * dx + dy * dy <= 35 * 35;
    }

    private void recognize(Contact point, long time) {
        if (point.state == PRESSED) {
            if ((enabled & DOUBLE_TAP) != 0 && lastTap != null && time - releasedAt <= DOUBLE_TICKS &&
                    near(lastTap, point.position)) {
                emit(DOUBLE_TAP, point, time);
                anchor = null;
            } else {
                anchor = point.position;
                pressedAt = time;
                tracking = point.id;
            }
            lastTap = null;
        } else if (anchor != null && tracking == point.id) {
            if (!near(anchor, point.position)) anchor = null;
            else if (time - pressedAt >= HOLD_TICKS) {
                emit(HOLD, point, time);
                anchor = null;
            } else if (point.state == RELEASED) {
                emit(TAP, point, time);
                lastTap = point.position;
                releasedAt = time;
                anchor = null;
            }
        }
    }

    synchronized void event(int device, int pointer, int state, float x, float y) {
        for (Finger f : fingers) {
            if (f.device == device && f.pointer == pointer && !f.up) {
                f.current = new Point(x, y);
                if (state == RELEASED) f.up = true;
                return;
            }
        }
        if (state != PRESSED || fingers.size() >= 8) return;
        Finger f = new Finger();
        f.id = ++nextId;
        f.device = device;
        f.pointer = pointer;
        f.start = f.current = new Point(x, y);
        fingers.add(f);
    }

    Contact[] snapshot() { return snapshot(0); }

    synchronized Contact[] snapshot(long time) {
        Contact[] points = new Contact[fingers.size()];
        int i = 0;
        int active = 0;
        for (Finger f : fingers) if (f.start != null || !f.up) active++;
        if (active > 1) anchor = lastTap = null;
        for (Iterator<Finger> it = fingers.iterator(); it.hasNext();) {
            Finger f = it.next();
            if (f.start != null) {
                points[i++] = new Contact(f.id, PRESSED, f.start);
                f.start = null;
            } else {
                points[i++] = new Contact(f.id, f.up ? RELEASED : MOVED, f.current);
                if (f.up) it.remove();
            }
            if (enabled != 0 && active <= 1 && !f.cancelled) recognize(points[i - 1], time);
        }
        return points;
    }

    synchronized void cancel(int device) {
        resetGestures();
        for (Iterator<Finger> it = fingers.iterator(); it.hasNext();) {
            Finger f = it.next();
            if (f.device != device) continue;
            if (f.start != null) it.remove();
            else f.up = f.cancelled = true;
        }
    }

    synchronized void clear() {
        fingers.clear();
        resetGestures();
    }
}
