/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import ru.playsoftware.j2meloader.catalog.RZoneCartridge;
import ru.playsoftware.j2meloader.config.ProfileModel;

public final class RZoneActivity extends GameKingGameActivity {
    private RZoneCartridge cartridge;
    @Override protected String engine() { return "rzone"; }

    @Override protected File prepareCommand(String id) throws IOException {
        File rom = new RZoneLibrary().installed(this, id);
        String machine = rom.getName().replaceFirst("\\.zip$", "");
        cartridge = RZoneCartridge.named(machine);
        File command = new File(getFilesDir(), machine + ".cmd");
        String args = machine + " -skip_gameinfo -nothrottle -rompath " + quoted(rom.getParentFile());
        Files.write(command.toPath(), args.getBytes(StandardCharsets.UTF_8));
        return command;
    }

    @Override protected void configureProfile(ProfileModel profile) { RZoneLibrary.mappings(profile); }
    @Override protected int width() { return cartridge.width; }
    @Override protected int height() { return 360; }
    @Override protected int displayWidth() { return width(); }
    @Override protected boolean artworkReady() { return true; }
}
