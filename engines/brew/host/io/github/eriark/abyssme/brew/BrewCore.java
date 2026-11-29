// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import java.io.IOException;

final class BrewCore {
    static { System.loadLibrary("abyssbrew"); }
    static native int open(String module, String saves, int background, boolean console) throws IOException;
    static native int frame(int[] pixels);
    static native void key(int code, boolean down);
    static native void axes(float lx, float ly, float rx, float ry);
    static native void pad(int index, boolean down);
    static native void pen(int action, int x, int y);
    static native void pause(boolean paused);
    static native String checkpoint(boolean load);
    static native String error();
    static native void close();
    static native int audio(float[] pcm);
    private BrewCore() {}
}
