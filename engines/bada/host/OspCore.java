// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import java.io.IOException;

/** One EGL context and one guest per player thread. */
final class OspCore {
    static { System.loadLibrary("abyssbada_osp"); }
    private OspCore() {}
    static native boolean inspect(String path) throws IOException;
    static native boolean start(String path, String resources, String saves) throws IOException;
    static native boolean frame(int[] pixels) throws IOException;
    static native void finger(int contact, int type, int x, int y) throws IOException;
    static native void key(int code, boolean down) throws IOException;
    static native void stop() throws IOException;
}
