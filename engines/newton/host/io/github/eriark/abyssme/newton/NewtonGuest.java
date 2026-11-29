// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.newton;

import java.io.IOException;
final class NewtonGuest {
    static {
        System.loadLibrary("abyssnewton");
    }
    static native long open(String rom, String directory, String pkg) throws IOException;
    static native void run(long handle, boolean running);
    static native void save(long handle) throws IOException;
    static native void close(long handle);
    static native boolean frame(long handle, int[] pixels);
    static native int audio(long handle, short[] samples);
    static native void pen(long handle, int x, int y, boolean down);
    static native void key(long handle, int code, boolean down);
    static native void install(long handle);
}
