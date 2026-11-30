/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.snowfish;

final class SnowFishCore {
    static { System.loadLibrary("abysssnowfish"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native boolean checkpoint(String directory, boolean save);
    static native void phoneKey(int id, boolean down);
}
