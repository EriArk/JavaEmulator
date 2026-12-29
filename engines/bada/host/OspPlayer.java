// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import java.io.*;
import java.util.ArrayDeque;
import java.util.concurrent.locks.LockSupport;

/** All native calls run on the player thread, including EGL creation and shutdown. */
final class OspPlayer {
    // Activity recreation can start another worker while the old one still owns EGL and the save files.
    private static final Object SESSION = new Object();
    private static final int DOWN = 0, MOVE = 1, UP = 2, KEY_DOWN = 3, KEY_UP = 4;
    private static final int LIMIT = 128;
    private static final class Input {
        final int type, x, y;
        Input(int type, int x, int y) { this.type = type; this.x = x; this.y = y; }
    }
    private final ArrayDeque<Input> queue = new ArrayDeque<>();
    private volatile boolean paused = true, closed, keyboard;
    private volatile int speed = 100;
    private long serial;
    private int[] latest;

    boolean canType() { return keyboard && !closed; }
    void pause(boolean value) { paused = value; }
    void speed(int percent) { speed = Math.max(10, Math.min(800, percent)); }
    void close() { closed = true; }
    synchronized long presented() { return serial; }

    synchronized void touch(boolean down, boolean wasDown, int x, int y) {
        int type = down ? wasDown ? MOVE : DOWN : UP;
        if (type == MOVE && !queue.isEmpty() && queue.getLast().type == MOVE) queue.removeLast();
        if (queue.size() >= LIMIT - 1 && type != UP) return;
        if (queue.size() < LIMIT) queue.add(new Input(type, x, y));
    }

    synchronized void text(String text) {
        if (!canType()) return;
        for (int i = 0; i < text.length() && queue.size() <= LIMIT - 3; ++i) {
            int c = text.charAt(i);
            if (c == '\n') c = 13;
            if (c == 13 || (c >= 32 && c < 127)) {
                queue.add(new Input(KEY_DOWN, c, 0));
                queue.add(new Input(KEY_UP, c, 0));
            }
        }
    }

    synchronized boolean read(int[] pixels) {
        if (latest == null) return false;
        System.arraycopy(latest, 0, pixels, 0, latest.length);
        latest = null;
        return true;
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
                if (paused) {
                    LockSupport.parkNanos(10000000L);
                    due = System.nanoTime();
                    continue;
                }
                Input input;
                synchronized (this) { input = serial == 0 ? null : queue.pollFirst(); }
                if (input != null) {
                    if (input.type >= KEY_DOWN) OspCore.key(input.x, input.type == KEY_DOWN);
                    else OspCore.touch(input.type, input.x, input.y);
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
        } finally {
            closed = true;
            OspCore.stop();
        }
    }
}
