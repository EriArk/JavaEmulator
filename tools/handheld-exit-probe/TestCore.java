// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

/** JNI stand-in. The error only becomes available during the terminal poll. */
public class TestCore {
    public static String reason;
    public static boolean done;
    public static int polls, stops;
    public static boolean start(Object... args) { polls = stops = 0; return true; }
    public static boolean exited() { polls++; return done; }
    public static String error() { return polls > 0 ? reason : null; }
    public static void stop() { stops++; }
    public static boolean frame(int[] pixels) { return false; }
    public static void pause(boolean value) {}
    public static boolean setPaused(boolean value) { return true; }
    public static boolean cancel() { return true; }
    public static boolean checkpoint(boolean save) { return false; }
    public static void axes(int x,int y) {}
    public static void button(int n,boolean down) {}
    public static void key(int n,boolean down) {}
    public static void pen(int x,int y) {}
    public static void input(int k,int x,int y,boolean down) {}
}
