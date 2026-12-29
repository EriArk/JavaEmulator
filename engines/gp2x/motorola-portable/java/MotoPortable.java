// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import io.github.eriark.abyssme.moto.MotoCore;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Properties;
import java.util.function.Consumer;

/** Adapter for the existing phone activity and LinuxPhoneKeys input packets. */
final class MotoPortable extends Gp2xPlayer {
    private final boolean stylus;
    private final boolean imported;
    private volatile boolean closed;

    MotoPortable(File cache, File payload, Properties meta, File saves) throws IOException {
        stylus = "motoezx".equals(meta.getProperty("machine"));
        Files.createDirectories(saves.toPath());
        File image = MotoProgram.create(payload,meta,cache);
        try {
            imported = Gp2xPhoneSaves.prepareMotorola(saves, payload, meta, image);
            if (!MotoCore.start(image.getPath(),saves.getPath())) {
                String message = MotoCore.error();
                throw new IOException(message == null ? "Cannot start Motorola program" : message);
            }
        } catch (UnsatisfiedLinkError | NoClassDefFoundError error) {
            throw new IOException("The standalone Motorola component is missing",error);
        } finally {
            // Retain just the read-only descriptor in the native runtime.
            if (!image.delete()) image.deleteOnExit();
        }
    }

    @Override void awaitExit() {}
    @Override boolean exited() {
        if (closed || !MotoCore.exited()) return false;
        failure = MotoCore.error();
        return true;
    }
    @Override boolean frame(int[] pixels) { return !closed && MotoCore.frame(pixels); }
    @Override void axes(float x, float y) {}
    @Override synchronized void buttons(int packet) {
        if (!closed && (packet & 0x20000000) != 0)
            MotoCore.key(packet & 65535,(packet & 0x01000000) != 0);
    }
    @Override synchronized void touch(int x, int y, boolean down) {
        if (!closed && stylus) MotoCore.pen(down ? x : -1,down ? y : -1);
    }
    @Override synchronized void pause(boolean paused) {
        if (closed) return;
        MotoCore.pause(paused);
        if (paused && !MotoCore.cancel()) failure = "Could not save Motorola game files";
    }
    @Override void checkpoint(boolean save, Consumer<String> result) {
        new Thread(() -> {
            boolean success;
            synchronized (this) {
                if (closed) return;
                success = MotoCore.checkpoint(save);
            }
            result.accept(success ? null : save ? "Could not save the game state" :
                    imported ? "No standalone state found. Open QEMU checkpoints in the original phone build." :
                    "No compatible state was found for this game");
        },"Motorola checkpoint").start();
    }
    @Override synchronized void close() {
        if (!closed) {
            closed = true;
            MotoCore.stop();
        }
    }
}
