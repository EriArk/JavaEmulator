/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

final class PlaydateCore {
    static { System.loadLibrary("abyssplaydate"); }
    static native String open(String library);
    static native boolean start(String game,String saves);
    static native void step();
    static native float rate();
    static native void pause(boolean paused);
    static native void stop();
    static native void buttons(int mask);
    static native void turn(float delta,boolean docked);
    static native int frame(int[] pixels);
    static native int audio(short[] samples);
    static native int status();
    static native String error();
    static native String menu();
    static native void menuOpen(boolean value);
    static native void select(int id,int value);
}
