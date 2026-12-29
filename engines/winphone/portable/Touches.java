// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Take one snapshot per Update, retaining taps shorter than a game tick. */
final class Touches {
    static final int MOVED = 1, PRESSED = 2, RELEASED = 3;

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

    private static final class Finger {
        int device, pointer, id;
        Point start, current;
        boolean up;
    }

    private final List<Finger> fingers = new ArrayList<>();
    private int nextId;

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

    synchronized Contact[] snapshot() {
        Contact[] points = new Contact[fingers.size()];
        int i = 0;
        for (Iterator<Finger> it = fingers.iterator(); it.hasNext();) {
            Finger f = it.next();
            if (f.start != null) {
                points[i++] = new Contact(f.id, PRESSED, f.start);
                f.start = null;
            } else {
                points[i++] = new Contact(f.id, f.up ? RELEASED : MOVED, f.current);
                if (f.up) it.remove();
            }
        }
        return points;
    }

    synchronized void cancel(int device) {
        for (Iterator<Finger> it = fingers.iterator(); it.hasNext();) {
            Finger f = it.next();
            if (f.device != device) continue;
            if (f.start != null) it.remove();
            else f.up = true;
        }
    }

    synchronized void clear() { fingers.clear(); }
}
