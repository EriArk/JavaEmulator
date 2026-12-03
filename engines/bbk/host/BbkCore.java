/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.bbk;

final class BbkCore {
    static { System.loadLibrary("abyssbbk"); }
    static synchronized native void system(String directory, String model);
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static synchronized native boolean checkpoint(String directory, boolean save);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native void button(int id, boolean down);
}
