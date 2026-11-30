// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.mythroad;

final class MythroadCore {
    static { System.loadLibrary("abyssmythroad"); }
    static native boolean start(String path, String work, int width, int height);
    static native void stop();
    static native void pause(boolean paused);
    static native void event(int type, int first, int second);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static native String error();
}
