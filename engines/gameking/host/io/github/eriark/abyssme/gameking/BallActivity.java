/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.catalog.BallSet;

public final class BallActivity extends GameKingGameActivity {
    @Override protected String engine() { return "gamewatch"; }

    @Override protected File prepareCommand(String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid Ball game ID");
        File dir = new File(StoragePaths.library(this), "gamewatch/packages/" + id);
        if (!new File(dir, BallSet.ARCHIVE).isFile()) throw new IOException("Import the Ball ZIP first.");
        usePlatformControls("gamewatch-ball");
        File command = new File(getFilesDir(), BallSet.MACHINE + ".cmd");
        String args = BallSet.MACHINE + " -skip_gameinfo -nothrottle -rompath " + quoted(dir);
        Files.write(command.toPath(), args.getBytes(StandardCharsets.UTF_8));
        return command;
    }

    @Override protected int width() { return 557; }
    @Override protected int displayWidth() { return width(); }
    @Override protected int height() { return 360; }
    @Override protected boolean artworkReady() { return true; }
}
