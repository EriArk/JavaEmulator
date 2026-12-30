// SPDX-License-Identifier: GPL-3.0-only
package android.os;

/** Single pending tick and a notification when Player withdraws it on the UI thread. */
public final class Handler {
    public static Runnable next, onRemove;
    public static long delay;

    public Handler(Object looper) {}
    public void post(Runnable task) { task.run(); }

    public void postDelayed(Runnable task, long ms) {
        if (next != null) throw new AssertionError("duplicate tick");
        next = task;
        delay = ms;
    }

    public void removeCallbacks(Runnable task) {
        if (next == task) next = null;
        if (onRemove != null) onRemove.run();
    }

    public static void once() {
        Runnable task = next;
        next = null;
        task.run();
    }
}
