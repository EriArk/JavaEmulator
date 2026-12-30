// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import java.io.*;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Iterator;
import java.util.concurrent.locks.LockSupport;

/** All native calls run on the player thread, including EGL creation and shutdown. */
final class OspPlayer {
    // Activity recreation can start another worker while the old one still owns EGL and the save files.
    private static final Object SESSION = new Object();
    static final int DOWN = 0, MOVE = 1, UP = 2;
    private static final int KEY_DOWN = 3, KEY_UP = 4;
    // HandheldScreen uses 0..31 for fingers and 32..39 for controller zones.
    private static final int FREE = -1, PEN = Integer.MAX_VALUE;
    private static final int CONTACTS = 2, LIMIT = 128;
    private static final class Input {
        final int contact, type;
        int x, y;
        Input(int contact, int type, int x, int y) {
            this.contact = contact;
            this.type = type;
            this.x = x;
            this.y = y;
        }
    }
    private final ArrayDeque<Input> queue = new ArrayDeque<>();
    // The UI can reuse a slot once its UP is queued. The worker can still be
    // holding the previous press in that slot when a pause discards the queue.
    private final int[] owner = {FREE, FREE};
    private final Input[] active = new Input[CONTACTS];
    private boolean paused = true;
    private volatile boolean closed, keyboard;
    private volatile int speed = 100;
    private long serial;
    private int[] latest;

    boolean canType() { return keyboard && !closed; }
    synchronized void pause(boolean value) {
        if (closed) return;
        if (value && !paused) {
            Arrays.fill(owner, FREE);
            queue.removeIf(input -> input.type <= UP);
            for (int i = CONTACTS - 1; i >= 0; --i) {
                Input point = active[i];
                if (point != null) queue.addFirst(new Input(i, UP, point.x, point.y));
            }
        }
        paused = value;
    }
    void speed(int percent) { speed = Math.max(10, Math.min(800, percent)); }
    synchronized void close() {
        closed = true;
        queue.clear();
        Arrays.fill(owner, FREE);
    }
    synchronized long presented() { return serial; }

    void touch(boolean down, boolean wasDown, int x, int y) {
        finger(PEN, down ? wasDown ? MOVE : DOWN : UP, x, y);
    }

    synchronized void finger(int source, int type, int x, int y) {
        if (closed || source < 0 || type < DOWN || type > UP) return;
        int contact = -1, free = -1;
        for (int i = 0; i < CONTACTS; ++i) {
            if (owner[i] == source) contact = i;
            if (owner[i] == FREE && free < 0) free = i;
        }
        if (type == DOWN) {
            if (contact >= 0 || free < 0) return;
            contact = free;
        } else if (contact < 0) return; // A missed DOWN cannot join a later gesture.

        x = Math.max(0, Math.min(OspArchive.WIDTH - 1, x));
        y = Math.max(0, Math.min(OspArchive.HEIGHT - 1, y));
        if (type == MOVE) {
            // Keep each pending drag's place even if both fingers move every
            // poll. A key or touch edge ends the run of replaceable samples.
            for (Iterator<Input> it = queue.descendingIterator(); it.hasNext();) {
                Input pending = it.next();
                if (pending.type != MOVE) break;
                if (pending.contact == contact) {
                    pending.x = x;
                    pending.y = y;
                    return;
                }
            }
        }
        // Reserve an UP for every contact, including when text fills the queue.
        if (type != UP && queue.size() >= LIMIT - CONTACTS) return;
        owner[contact] = type == UP ? FREE : source;
        queue.add(new Input(contact, type, x, y));
    }

    synchronized void text(String text) {
        if (!canType()) return;
        for (int i = 0; i < text.length() && queue.size() <= LIMIT - CONTACTS - 2; ++i) {
            int c = text.charAt(i);
            if (c == '\n') c = 13;
            if (c == 13 || (c >= 32 && c < 127)) {
                queue.add(new Input(FREE, KEY_DOWN, c, 0));
                queue.add(new Input(FREE, KEY_UP, c, 0));
            }
        }
    }

    synchronized boolean read(int[] pixels) {
        if (latest == null) return false;
        System.arraycopy(latest, 0, pixels, 0, latest.length);
        latest = null;
        return true;
    }

    // Called under the same lock as pause, before dispatching outside the lock.
    private Input nextInput() {
        Input input = queue.poll();
        if (input != null && input.type <= UP)
            active[input.contact] = input.type == UP ? null : input;
        return input;
    }

    void play(File program, File resources, File saves) throws IOException {
        synchronized (SESSION) {
            runSession(program, resources, saves);
        }
    }

    private void runSession(File program, File resources, File saves) throws IOException {
        if (closed) return;
        try {
            keyboard = OspCore.start(program.getPath(), resources.getPath(), saves.getPath());
            int[] front = new int[OspArchive.WIDTH * OspArchive.HEIGHT];
            int[] back = new int[front.length];
            long due = System.nanoTime();
            while (!closed) {
                boolean suspended;
                Input input;
                synchronized (this) {
                    suspended = paused;
                    input = suspended || serial == 0 ? null : nextInput();
                }
                if (suspended) {
                    LockSupport.parkNanos(10000000L);
                    due = System.nanoTime();
                    continue;
                }
                if (input != null) {
                    if (input.type >= KEY_DOWN) OspCore.key(input.x, input.type == KEY_DOWN);
                    else OspCore.finger(input.contact, input.type, input.x, input.y);
                }
                if (!OspCore.frame(back)) return;
                synchronized (this) {
                    int[] swap = front;
                    front = latest = back;
                    back = swap;
                    ++serial;
                }
                due += 1666666667L / speed;
                long now = System.nanoTime();
                if (due < now) due = now;
                else LockSupport.parkNanos(due - now);
            }
            // Host close (including replacement) can end a pause without
            // another frame. Release only dispatched touches before teardown.
            for (Input point : active)
                if (point != null) OspCore.finger(point.contact, UP, point.x, point.y);
        } finally {
            close();
            OspCore.stop();
        }
    }
}
