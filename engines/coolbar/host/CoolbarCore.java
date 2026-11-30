/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.coolbar;

final class CoolbarCore {
    static { System.loadLibrary("abysscoolbar"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static synchronized native boolean checkpoint(String directory, boolean save);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native int geometry();
    static native void digit(int id, boolean down);
    static native void pointer(int x, int y, boolean down);
    static native void button(int id, boolean down);
}
