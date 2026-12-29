/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

final class Gp32Core {
    static { System.loadLibrary(ru.playsoftware.j2meloader.BuildConfig.GP32_PORTABLE
            ? "abyssgp32_portable" : "abyssgp32"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static synchronized native boolean checkpoint(String directory, boolean save);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native void button(int id, boolean down);
}
