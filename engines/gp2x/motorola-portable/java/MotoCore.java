// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.moto;

public final class MotoCore {
    static { System.loadLibrary("abyssmoto_portable"); }
    public static synchronized native boolean start(String program, String saves);
    public static synchronized native void stop();
    public static synchronized native boolean checkpoint(boolean save);
    public static synchronized native String error();
    public static native boolean frame(int[] screen);
    public static native boolean exited();
    public static native void pause(boolean paused);
    public static native boolean cancel();
    public static native void key(int symbol, boolean down);
    public static native void pen(int x, int y);
}
