/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

final class GameKingCore {
    static { System.loadLibrary("abyssgameking"); }
    static synchronized native boolean start(String file, String saves);
    static synchronized native void stop();
    static synchronized native boolean checkpoint(String directory, boolean save);
    static native void speed(int percent);
    static native void pause(boolean paused);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native int displaySlot();
    static native void pen(int cell);
    static native void paddle(int value);
    static native void button(int id, boolean down);
}
