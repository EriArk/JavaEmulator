/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.picosystem;

final class PicoCore {
    static { System.loadLibrary(io.github.eriark.abyssme.picosystem.bridge.BuildConfig.CORE_LIBRARY); }
    static synchronized native boolean start(String file, String saves, byte[] boot);
    static synchronized native void stop();
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native void button(int id, boolean down);
}
