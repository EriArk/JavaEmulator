// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

final class Gp2xCore {
    static { System.loadLibrary("abyssgp2x_portable"); }
    static synchronized native boolean start(String program, String saves);
    static synchronized native void stop();
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native void button(int id, boolean down);
    static native void pen(int x, int y);
    static native void axes(int x, int y);
    static native boolean frame(int[] screen);
    static native boolean exited();
    static synchronized native String error();
    static synchronized native boolean checkpoint(boolean save);
}
