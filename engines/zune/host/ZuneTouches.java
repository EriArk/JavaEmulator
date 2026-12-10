// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zune;

import java.util.ArrayDeque;

/** Touch transitions consumed once at the beginning of each XNA update. */
final class ZuneTouches {
    private static final int PRESSED = 2, MOVED = 3, RELEASED = 1;
    private static final int LIMIT = 128;
    private final ArrayDeque<Contact> pending = new ArrayDeque<>();
    private final Contact[] fingers = new Contact[2];
    private final Contact[] shown = new Contact[2];
    private int nextId = 1;

    private static final class Contact {
        final int pointer, slot, id, phase, x, y;
        Contact(int pointer, int slot, int id, int phase, int x, int y) {
            this.pointer = pointer;
            this.slot = slot;
            this.id = id;
            this.phase = phase;
            this.x = x;
            this.y = y;
        }
        Contact at(int phase, int x, int y) { return new Contact(pointer, slot, id, phase, x, y); }
    }

    private int find(int pointer) {
        for (int i = 0; i < fingers.length; i++)
            if (fingers[i] != null && fingers[i].pointer == pointer) return i;
        return -1;
    }

    void down(int pointer, int x, int y) {
        if (find(pointer) >= 0 || pending.size() >= LIMIT - fingers.length) return;
        for (int i = 0; i < fingers.length; i++) {
            if (fingers[i] != null) continue;
            Contact contact = new Contact(pointer, i, nextId++, PRESSED, x, y);
            if (nextId < 1) nextId = 1;
            fingers[i] = contact;
            pending.addLast(contact);
            return;
        }
    }

    void move(int pointer, int x, int y) {
        int slot = find(pointer);
        if (slot < 0) return;
        Contact current = fingers[slot];
        if (current.x == x && current.y == y) return;
        Contact tail = pending.peekLast();
        if (tail != null && tail.id == current.id && tail.phase == MOVED) pending.removeLast();
        if (pending.size() >= LIMIT - fingers.length) return;
        fingers[slot] = current.at(MOVED, x, y);
        pending.addLast(fingers[slot]);
    }

    void up(int pointer, int x, int y) {
        int slot = find(pointer);
        if (slot < 0) return;
        pending.addLast(fingers[slot].at(RELEASED, x, y));
        fingers[slot] = null;
    }

    void cancel() {
        pending.clear();
        for (int i = 0; i < shown.length; i++) {
            fingers[i] = null;
            Contact c = shown[i];
            if (c != null && c.phase != RELEASED) pending.addLast(c.at(RELEASED, c.x, c.y));
        }
    }

    void snapshot(int[] state) {
        for (int i = 0; i < shown.length; i++) {
            Contact c = shown[i];
            if (c != null && c.phase == RELEASED) shown[i] = null;
            else if (c != null && c.phase == PRESSED) shown[i] = c.at(MOVED, c.x, c.y);
        }
        int used = 0;
        while (!pending.isEmpty()) {
            Contact c = pending.peekFirst();
            int bit = 1 << c.slot;
            if ((used & bit) != 0) break;
            used |= bit;
            shown[c.slot] = pending.removeFirst();
            if (c.phase == RELEASED) break;
        }
        for (int i = 0; i < shown.length; i++) {
            Contact c = shown[i];
            state[1 + 3 * i] = c == null ? 0 : c.phase;
            state[2 + 3 * i] = c == null ? 0 : c.x;
            state[3 + 3 * i] = c == null ? 0 : c.y;
            state[11 + i] = c == null ? 0 : c.id;
        }
    }
}
