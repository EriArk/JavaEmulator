/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

final class TamaCore {
    static { System.loadLibrary("abysstama"); }
    static native boolean open(byte[] rom, byte[] state);
    static native byte[] save();
    static native int run(int ticks, int buttons, short[] audio);
    static native void lcd(byte[] pixels);
}
