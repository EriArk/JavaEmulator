/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import ru.playsoftware.j2meloader.catalog.LcdMachineSet;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class TigerActivity extends LcdGameActivity {
    private int[] background;

    @Override protected String engine() { return "tigerlcd"; }
    @Override protected File prepareCommand(String id) throws IOException {
        File rom = new TigerLibrary().installed(this, id);
        if (portableCore()) {
            background = TigerArtwork.load(TigerLibrary.artworkDir(this), width(), height());
            return pack("tbatmana", LcdMachineSet.TIGER_BATMAN, rom);
        }
        File command = new File(getFilesDir(), "tbatmana.cmd");
        String args = "tbatmana -skip_gameinfo -nothrottle -rompath " + quoted(rom.getParentFile())
                + " -artpath " + quoted(TigerLibrary.artworkDir(this));
        Files.write(command.toPath(), args.getBytes(StandardCharsets.UTF_8));
        return command;
    }
    @Override protected int width() { return 493; }

    @Override protected boolean frame(int[] pixels) {
        if (!super.frame(pixels)) return false;
        if (background != null) TigerArtwork.apply(background, pixels);
        return true;
    }
}
