// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Take one snapshot per Update, retaining taps shorter than a game tick. */
final class Touches {
    private static final int UNSEEN = 0;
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
        int device, pointer, id, state;
        Point start, current, end;
        boolean cancelled;
    }

    private final List<Finger> fingers = new ArrayList<>();
    // At most two edges per finger, in arrival order. Moves only update the latest position.
    private final ArrayDeque<Finger> pending = new ArrayDeque<>();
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
            if (f.device == device && f.pointer == pointer && f.end == null) {
                if (state == RELEASED) {
                    f.end = new Point(x, y);
                    pending.addLast(f);
                } else f.current = new Point(x, y);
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
        pending.addLast(f);
    }

    Contact[] snapshot() { return snapshot(0); }

    // Show every new press for one update. A release after any new press marks
    // the next update, so A-down A-up B-down and A-down B-down A-up stay distinct.
    private void advanceContacts() {
        boolean pressed = false;
        while (!pending.isEmpty()) {
            Finger f = pending.getFirst();
            if (f.state == UNSEEN) {
                f.state = PRESSED;
                pressed = true;
            } else {
                if (pressed) break;
                f.state = RELEASED;
            }
            pending.removeFirst();
        }
    }

    synchronized Contact[] snapshot(long time) {
        advanceContacts();
        int visible = 0, active = 0;
        for (Finger f : fingers) {
            if (f.state == UNSEEN) break;
            visible++;
            if (f.state != RELEASED) active++;
        }
        Contact[] points = new Contact[visible];
        int i = 0;
        if (active > 1) anchor = lastTap = null;
        for (Iterator<Finger> it = fingers.iterator(); i < visible;) {
            Finger f = it.next();
            Point position = f.state == PRESSED ? f.start : f.state == RELEASED ? f.end : f.current;
            Contact point = new Contact(f.id, f.state, position);
            points[i++] = point;
            if (f.state == RELEASED) it.remove();
            else f.state = MOVED;
            if (enabled != 0 && active <= 1 && !f.cancelled) recognize(point, time);
        }
        return points;
    }

    synchronized void cancel(int device) {
        resetGestures();
        pending.removeIf(f -> f.device == device);
        for (Iterator<Finger> it = fingers.iterator(); it.hasNext();) {
            Finger f = it.next();
            if (f.device != device) continue;
            if (f.state == UNSEEN) it.remove();
            else {
                if (f.end == null) f.end = f.current;
                f.state = RELEASED;
                f.cancelled = true;
            }
        }
    }

    synchronized void clear() {
        pending.clear();
        fingers.clear();
        resetGestures();
    }
}
