// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.psion;

/** Entry point for the Qt event loop in its own Android runtime. */
public final class PsionGuest {
    private static native void run(String drive, String executable);
    public static void main(String[] args) {
        org.qtproject.qt.android.QtNative.setClassLoader(PsionGuest.class.getClassLoader());
        System.loadLibrary("Qt6Core_arm64-v8a");
        System.loadLibrary("psionguest");
        run(args[0], args[1]);
    }
}
