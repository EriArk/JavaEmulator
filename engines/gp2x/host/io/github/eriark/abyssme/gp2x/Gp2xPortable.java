// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import java.util.function.Consumer;

final class Gp2xPortable extends Gp2xPlayer {
    private final boolean imported;
    private volatile boolean closed;
    private int previous;

    Gp2xPortable(File cache, File card, Properties meta, File saves) throws IOException {
        this(cache, card, meta, saves, null);
    }
    Gp2xPortable(File cache, File card, Properties meta, File saves, byte[] confirmedEmpty) throws IOException {
        Files.createDirectories(saves.toPath());
        File image=Gp2xProgram.create(card,meta,cache);
        try {
            imported=Gp2xLegacySaves.prepareGame(saves.toPath(),card,meta,image,confirmedEmpty);
            if (!Gp2xCore.start(image.getPath(),saves.getPath())) {
                String error=Gp2xCore.error();
                throw new IOException(error!=null ? error : "Could not open the GamePark program");
            }
        } catch (UnsatisfiedLinkError | NoClassDefFoundError e) {
            throw new IOException("The standalone GamePark component is missing",e);
        } finally {
            // Native code retains only the already-open read-only descriptor.
            if (!image.delete()) image.deleteOnExit();
        }
    }
    @Override void awaitExit() { /* The native frontend owns its execution thread. */ }
    @Override boolean exited() {
        if (closed || !Gp2xCore.exited()) return false;
        failure=Gp2xCore.error();
        return true;
    }
    @Override boolean frame(int[] pixels) { return !closed && Gp2xCore.frame(pixels); }
    @Override void axes(float x,float y) {
        if (!closed) Gp2xCore.axes(Math.round(32767*x),Math.round(32767*y));
    }
    @Override void touch(int x,int y,boolean down) {
        if (!closed) Gp2xCore.pen(down ? Math.max(0,Math.min(x,319)) : -1,Math.max(0,Math.min(y,239)));
    }
    @Override void buttons(int mask) {
        if (closed) return;
        for (int i=0;i<PAD.length;++i) {
            int pin=PAD[i];
            if (pin>=0 && ((previous^mask)&(1<<pin))!=0) Gp2xCore.button(i,(mask&(1<<pin))!=0);
        }
        previous=mask;
    }
    @Override void pause(boolean paused) {
        if (closed) return;
        if (paused) {
            buttons(0);
            touch(0,0,false);
            axes(0,0);
        }
        Gp2xCore.pause(paused);
    }
    @Override void checkpoint(boolean save, Consumer<String> result) {
        new Thread(()->{
            boolean success;
            synchronized (this) {
                if (closed) return;
                success=Gp2xCore.checkpoint(save);
            }
            result.accept(success ? null : save ? "Could not save the game state" :
                    imported ? "No compatible standalone state. Open QEMU checkpoints in the original GamePark build." :
                    "No compatible state was found for this game");
        },"GamePark checkpoint").start();
    }
    @Override synchronized void close() {
        if (!closed) {
            closed=true;
            Gp2xCore.stop();
        }
    }
}
