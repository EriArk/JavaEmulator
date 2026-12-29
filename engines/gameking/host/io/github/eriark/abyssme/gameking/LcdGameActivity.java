/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.os.Bundle;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import ru.playsoftware.j2meloader.catalog.LcdMachineSet;

/** A normalized region ZIP on disk, and a short-lived image for the standalone core. */
abstract class LcdGameActivity extends GameKingGameActivity {
    private String pending;

    @Override public void onCreate(Bundle state) {
        try {
            super.onCreate(state);
        } finally {
            // PocketCore.start consumes the image synchronously, before the first frame.
            if (pending != null) clearPortable(getCacheDir(), pending);
        }
    }

    private static void clearPortable(File cache, String machine) {
        new File(cache, machine + ".portable").delete();
        new File(cache, machine + ".packed").delete();
    }

    final File pack(String machine, LcdMachineSet regions, File rom) throws IOException {
        pending = machine;
        return portableCommand(getCacheDir(), machine, regions, rom);
    }

    static File portableCommand(File cache, String machine, LcdMachineSet regions, File rom) throws IOException {
        // Names are fixed by the machine registry. Never extract an archive path.
        if (!machine.matches("[a-z0-9]{1,15}")) throw new IOException("Unknown LCD machine");
        clearPortable(cache, machine);
        File packed = new File(cache, machine + ".packed");
        File command = new File(cache, machine + ".portable");
        try {
            try (OutputStream out = Files.newOutputStream(packed.toPath(), StandardOpenOption.CREATE_NEW)) {
                regions.writePacked(rom, out);
            }
            String path = packed.getCanonicalPath();
            if (path.contains("\n") || path.contains("\r") || path.getBytes(StandardCharsets.UTF_8).length >= 1000)
                throw new IOException("The LCD core cannot read this cache path");
            String args = machine + "\n\n" + path + "\n";
            Files.write(command.toPath(), args.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
            return command;
        } catch (IOException | RuntimeException e) {
            clearPortable(cache, machine);
            throw e;
        }
    }

    @Override protected int displayWidth() { return width(); }
    @Override protected int height() { return 360; }
    @Override protected boolean artworkReady() { return true; }
}
