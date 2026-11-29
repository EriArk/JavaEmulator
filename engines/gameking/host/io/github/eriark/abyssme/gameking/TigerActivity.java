/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class TigerActivity extends GameKingGameActivity {
    @Override protected String engine() { return "tigerlcd"; }
    @Override protected File prepareCommand(String id) throws IOException {
        File rom = new TigerLibrary().installed(this, id);
        File command = new File(getFilesDir(), "tbatmana.cmd");
        String args = "tbatmana -skip_gameinfo -nothrottle -rompath " + quoted(rom.getParentFile())
                + " -artpath " + quoted(TigerLibrary.artworkDir(this));
        Files.write(command.toPath(), args.getBytes(StandardCharsets.UTF_8));
        return command;
    }
    @Override protected int width() { return 493; }
    @Override protected int displayWidth() { return width(); }
    @Override protected int height() { return 360; }
    @Override protected boolean artworkReady() { return true; }
}
