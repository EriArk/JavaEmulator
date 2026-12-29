/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import ru.playsoftware.j2meloader.catalog.MicrovisionCatalog;

public final class MicrovisionGameActivity extends GameKingGameActivity {
    @Override protected String engine() { return "microvision"; }
    @Override protected File prepareCommand(String id) throws IOException {
        File game = new MicrovisionLibrary().installed(this, id);
        MicrovisionCatalog entry = MicrovisionCatalog.identify(this, game);
        File work = new File(getCacheDir(), "microvision");
        Files.createDirectories(work.toPath());
        if (entry != null && "sprblock".equals(entry.software)) usePlatformControls("microvision-sprblock");
        if (portableCore()) return portableCommand(work, game, entry);
        String args = "microvsn -skip_gameinfo -nothrottle -view \"Screen 0\" -paddle_device joystick";
        if (entry != null) {
            File cart = new File(work, entry.software);
            Files.createDirectories(cart.toPath());
            Files.copy(game.toPath(), new File(cart, entry.rom).toPath(), StandardCopyOption.REPLACE_EXISTING);
            try (InputStream in = getAssets().open(MicrovisionCatalog.ASSET)) {
                Files.copy(in, new File(work, "microvision.xml").toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            args += " -hashpath " + quoted(work) + " -rompath " + quoted(work) + " -cart " + entry.software;
        } else {
            args += " -cart " + quoted(game);
        }
        File cmd = new File(work, "microvsn.cmd");
        Files.write(cmd.toPath(), args.getBytes(StandardCharsets.UTF_8));
        return cmd;
    }

    static File portableCommand(File work, File game, MicrovisionCatalog entry) throws IOException {
        String path = game.getCanonicalPath();
        if (path.contains("\n") || path.contains("\r") || path.getBytes(StandardCharsets.UTF_8).length >= 1000)
            throw new IOException("The Microvision core cannot read this library path");
        String wiring = entry == null ? "0,0,0,0" : entry.clock + "," + entry.pla + ","
                + (entry.paddle ? 1 : 0) + "," + entry.butmask;
        File command = new File(work, "microvsn.portable");
        Files.write(command.toPath(), ("microvsn\n" + wiring + "\n" + path + "\n").getBytes(StandardCharsets.UTF_8));
        return command;
    }

    @Override protected boolean frame(int[] pixels) {
        if (!super.frame(pixels)) return false;
        // Apply the same reflector and ink colors as the driver's internal LCD layout.
        for (int i = 0; i < pixels.length; i++) {
            int light = pixels[i] & 255;
            int r = 43 + light * 150 / 255, g = 38 + light * 153 / 255, b = 69 + light * 112 / 255;
            pixels[i] = android.graphics.Color.rgb(r, g, b);
        }
        return true;
    }

    @Override protected boolean usesStylus() { return true; }
    @Override protected void stylus(float x, float y, boolean down) {
        if (down) paddle(Math.max(0, Math.min(255, Math.round(x * 255 / 15))));
    }
    @Override protected int width() { return 16; }
    @Override protected int displayWidth() { return 16; }
    @Override protected int height() { return 16; }
}
