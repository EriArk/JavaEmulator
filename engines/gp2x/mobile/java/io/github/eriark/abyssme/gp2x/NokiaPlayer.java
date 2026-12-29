// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.Properties;
import java.util.function.Consumer;

import ru.playsoftware.j2meloader.catalog.LinuxPhoneDeb;

/** Optional player for existing LinuxPhoneLibrary cards. */
final class NokiaPlayer extends Gp2xPlayer {
    private volatile boolean closed;

    NokiaPlayer(File card, Properties meta, File saves) throws IOException {
        int model;
        switch (meta.getProperty("machine", "")) {
            case "maemo": model = LinuxPhoneDeb.MAEMO; break;
            case "meego": model = LinuxPhoneDeb.HARMATTAN; break;
            default: throw new IOException("Choose the Maemo or MeeGo shelf");
        }
        if (!Files.notExists(new File(saves, "sd.qcow2").toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("This game has a virtual disk. Open it in the original Linux build to keep your progress.");
        File dir = new File(saves, "nokia-arm-v1");
        Files.createDirectories(dir.toPath());
        byte[] args = meta.getProperty("entry", "").getBytes(StandardCharsets.UTF_8);
        if (args.length == 0 || args.length > 4096)
            throw new IOException("Invalid Nokia application launcher");
        byte[] launch = new byte[args.length + 1];
        launch[0] = (byte) model;
        System.arraycopy(args, 0, launch, 1, args.length);
        try {
            if (!NokiaCore.start(card.getPath(), dir.getPath(), launch)) {
                String message = NokiaCore.error();
                throw new IOException(message == null ? "Could not open the Nokia application" : message);
            }
        } catch (LinkageError e) {
            throw new IOException("The standalone Nokia component is missing", e);
        }
    }
    @Override void awaitExit() { /* The native frontend owns the runner. */ }
    @Override boolean exited() {
        if (closed || !NokiaCore.exited()) return false;
        failure = NokiaCore.error();
        return true;
    }
    @Override boolean frame(int[] pixels) { return !closed && NokiaCore.frame(pixels); }
    @Override void axes(float x, float y) { /* The activity maps sticks to keys or touch zones. */ }
    @Override void touch(int x, int y, boolean down) {
        if (!closed) NokiaCore.input(0, x, y, down);
    }
    @Override void buttons(int packet) {
        // Retain Gp2xActivity.sendPhoneKey and LinuxPhoneKeys symbols.
        int key = packet & 0xffff;
        if (!closed && (packet & 0x20000000) != 0 && key > 0 && key < 323)
            NokiaCore.input(key, 0, 0, (packet & 0x01000000) != 0);
    }
    @Override synchronized void pause(boolean value) {
        if (!closed && !NokiaCore.setPaused(value)) failure = "Could not save handset files";
    }
    @Override void checkpoint(boolean save, Consumer<String> result) {
        new Thread(() -> {
            boolean success;
            synchronized (this) {
                if (closed) return;
                success = NokiaCore.checkpoint(save);
            }
            result.accept(success ? null : save ? "Could not save the game state" :
                    "No compatible state was found for this game");
        }, "Nokia checkpoint").start();
    }
    @Override synchronized void close() {
        if (closed) return;
        closed = true;
        NokiaCore.stop();
    }
}

final class NokiaCore {
    static { System.loadLibrary("abyssnokia_portable"); }
    static synchronized native boolean start(String card, String saves, byte[] launch);
    static synchronized native void stop();
    static synchronized native boolean setPaused(boolean value);
    static native void input(int key, int x, int y, boolean down);
    static native boolean frame(int[] pixels);
    static native boolean exited();
    static synchronized native String error();
    static synchronized native boolean checkpoint(boolean save);
}
