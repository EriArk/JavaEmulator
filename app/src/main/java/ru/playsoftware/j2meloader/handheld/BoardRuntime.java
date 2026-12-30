// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import java.io.*;
import ru.playsoftware.j2meloader.catalog.BoardFirmware;

/** Shared checks for Play and direct entry into the native board player. */
public final class BoardRuntime {
    private static final String ESP_ROM = "64 KiB ESP8266 silicon ROM";

    private BoardRuntime() {}

    public interface AssetSource {
        InputStream open(String path) throws IOException;
    }

    static String directory(boolean esp) {
        return esp ? "boards/esp" : "boards/pico";
    }

    /** The installed bytes also identify older cards and raw LGE imports named .bin. */
    public static String missingEspSystem(AssetSource assets, File game, File rom) {
        byte[] header = new byte[16];
        try (DataInputStream in = new DataInputStream(new FileInputStream(game))) {
            in.readFully(header);
        } catch (IOException unavailable) {
            return null; // Let the player report a missing or damaged game.
        }
        if (!BoardFirmware.espHeader(header) || validRom(rom)) return null;
        try {
            requireModule(assets, true);
        } catch (IOException unavailable) {
            // Installing the ROM cannot repair a missing APK component.
            return null;
        }
        return ESP_ROM;
    }

    private static boolean validRom(File file) {
        if (!file.isFile() || file.length() != BoardFirmware.ESP_ROM_SIZE) return false;
        byte[] data = new byte[BoardFirmware.ESP_ROM_SIZE];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(data);
            return in.read() == -1 && BoardFirmware.isEspRom(data);
        } catch (IOException unavailable) {
            return false;
        }
    }

    static void requireModule(AssetSource assets, boolean esp) throws IOException {
        String dir = directory(esp);
        try {
            for (String path : new String[]{"webgames/session.js", "boards/common/board.html",
                    "boards/common/screen.js", "boards/common/worker.js", dir + "/core.js"}) {
                try (InputStream in = assets.open(path)) {
                    if (in.read() < 0) throw new EOFException(path);
                }
            }
            try (DataInputStream in = new DataInputStream(assets.open(dir + "/core.wasm"))) {
                if (in.readInt() != 0x0061736d || in.readInt() != 0x01000000 || in.read() < 0)
                    throw new IOException("Invalid WebAssembly header");
            }
        } catch (IOException e) {
            String board = esp ? "ESPboy" : "Thumby Color";
            throw new IOException("This APK is missing a working " + board + " firmware runtime. "
                    + "Install a build with native board support. You can keep your games and saves.", e);
        }
    }

    static void requireRuntime(AssetSource assets, File rom) throws IOException {
        requireModule(assets, rom != null);
        // The worker uses an empty system image to identify Thumby Color.
        if (rom != null && !validRom(rom))
            throw new IOException("Install the " + ESP_ROM + " under ESPboy → Install system files.");
    }
}
