/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.exen;

import io.github.eriark.abyssme.exen.bridge.BuildConfig;

final class ExenCore {
    static final String SLOT = BuildConfig.PORTABLE ? "portable/slot.exnstate" : "slot.exnstate";
    static { System.loadLibrary(BuildConfig.PORTABLE ? "abyssexen_portable" : "abyssexen"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static synchronized native boolean checkpoint(String directory, boolean save);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native int geometry();
    static native int[] icon(String path);
    static native void button(int id, boolean down);
}
