/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamewatch;

final class WatchCore {
    static { System.loadLibrary("abyssgamewatch"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static native int width();
    static native int height();
    static native void pointer(int x,int y,boolean down);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native void button(int id, boolean down);
}
