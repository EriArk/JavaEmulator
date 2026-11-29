/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.catalog.BrickSet;

public final class BrickGameActivity extends GameKingGameActivity {
    @Override protected String engine() { return "brick"; }
    @Override protected File prepareCommand(String id) throws IOException {
        File rom = new BrickLibrary().installed(this, id);
        File command = new File(getFilesDir(), BrickSet.MACHINE + ".cmd");
        String args = BrickSet.MACHINE + " -skip_gameinfo -nothrottle -rompath " + quoted(rom.getParentFile());
        Files.write(command.toPath(), args.getBytes(StandardCharsets.UTF_8));
        return command;
    }
    @Override protected int width() { return 252; }
    @Override protected int displayWidth() { return width(); }
    @Override protected int height() { return 360; }
    @Override protected boolean artworkReady() { return true; }
}
