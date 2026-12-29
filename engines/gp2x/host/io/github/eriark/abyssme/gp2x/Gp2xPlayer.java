// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.util.function.Consumer;

abstract class Gp2xPlayer {
    static final int[] PAD={13,15,9,8,0,4,2,6,12,14,10,11,16,17,18,-1};
    volatile String failure;
    abstract void awaitExit();
    abstract boolean exited();
    abstract boolean frame(int[] pixels);
    abstract void axes(float x,float y);
    abstract void touch(int x,int y,boolean down);
    abstract void buttons(int mask);
    abstract void pause(boolean paused);
    abstract void checkpoint(boolean save, Consumer<String> result);
    abstract void close();
}
