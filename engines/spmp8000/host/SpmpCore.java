/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.spmp8000;

final class SpmpCore {
    static { System.loadLibrary("abyssspmp8000"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static synchronized native boolean checkpoint(String directory, boolean save);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native int geometry();
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native void button(int id, boolean down);
}
