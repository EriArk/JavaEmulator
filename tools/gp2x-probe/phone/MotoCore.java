// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.moto;

import java.io.File;

/** Host-only JNI boundary for PhoneLaunchProbe. Never execute the generated program. */
public final class MotoCore {
    public static int starts;

    public static boolean start(String program, String saves) {
        starts++;
        return new File(program).isFile() && new File(saves, "moto.files").isFile()
                && new File(saves, "phone.legacy").length() == 32;
    }

    public static void stop() {}
    public static String error() { return "Missing program or incomplete transfer at startup"; }
    public static boolean checkpoint(boolean save) { throw new AssertionError(); }
    public static boolean frame(int[] screen) { throw new AssertionError(); }
    public static boolean exited() { throw new AssertionError(); }
    public static void pause(boolean paused) { throw new AssertionError(); }
    public static boolean cancel() { throw new AssertionError(); }
    public static void key(int symbol, boolean down) { throw new AssertionError(); }
    public static void pen(int x, int y) { throw new AssertionError(); }
}
