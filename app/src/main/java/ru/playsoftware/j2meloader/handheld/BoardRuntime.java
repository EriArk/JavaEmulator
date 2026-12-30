// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;
import ru.playsoftware.j2meloader.catalog.BoardFirmware;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/** Board player setup and per-game flash storage. */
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

    /** The native boards and original Thumby use the same 4 KiB sector format. */
    public static final class Flash {
        private static final Pattern NUMBER = Pattern.compile("[0-9]{1,4}");
        private static final int SIZE = 4096;
        private final Path directory;
        private final int count;

        public Flash(File directory, int count) {
            this.directory = directory.toPath();
            this.count = count;
        }

        private boolean inRange(String name) throws IOException {
            if (!NUMBER.matcher(name).matches() || Integer.parseInt(name) >= count) return false;
            // A padded alias would otherwise load or overwrite a different file.
            if (name.length() > 1 && name.startsWith("0")) throw new IOException("Ambiguous flash sector");
            return true;
        }

        private Path sector(String name) throws IOException {
            if (!inRange(name)) throw new IOException("Invalid flash sector");
            return directory.resolve(name);
        }

        public Set<String> indexes() throws IOException {
            Set<String> names = new LinkedHashSet<>();
            if (Files.notExists(directory, NOFOLLOW_LINKS)) return names;
            String[] files = Files.isDirectory(directory, NOFOLLOW_LINKS) ? directory.toFile().list() : null;
            if (files == null) throw new IOException("Cannot read saved board flash");
            for (String file : files) {
                // A legacy AtomicFile may have moved the only committed copy to N.bak.
                String name = file.endsWith(".bak") ? file.substring(0, file.length() - 4) : file;
                if (inRange(name)) names.add(name);
            }
            return names;
        }

        private Path committed(Path file) throws IOException {
            Path backup = file.resolveSibling(file.getFileName() + ".bak");
            if (Files.notExists(backup, NOFOLLOW_LINKS)) return file;
            if (!Files.isRegularFile(backup, NOFOLLOW_LINKS) || Files.size(backup) != SIZE)
                throw new IOException("Invalid flash sector backup");
            return backup;
        }

        public InputStream open(String name) throws IOException {
            Path source = committed(sector(name));
            if (!Files.isDirectory(directory, NOFOLLOW_LINKS) || !Files.isRegularFile(source, NOFOLLOW_LINKS))
                throw new FileNotFoundException(name);
            return Files.newInputStream(source);
        }

        /** A null block removes the override when the guest restores the original bytes. */
        public void save(String name, byte[] block) throws IOException {
            Path file = sector(name);
            if (block != null && block.length != SIZE) throw new IOException("Incomplete flash sector");
            if (block != null) Files.createDirectories(directory);
            else if (Files.notExists(directory, NOFOLLOW_LINKS)) return;
            if (!Files.isDirectory(directory, NOFOLLOW_LINKS)
                    || !Files.notExists(file, NOFOLLOW_LINKS) && !Files.isRegularFile(file, NOFOLLOW_LINKS))
                throw new IOException("Invalid flash sector path");

            Path current = committed(file);
            Path pending = block == null ? null : Files.createTempFile(directory, ".sector-", ".tmp");
            try {
                if (pending != null) {
                    try (FileOutputStream out = new FileOutputStream(pending.toFile())) {
                        out.write(block);
                        out.getFD().sync();
                    }
                }
                // Restore the committed copy before replacement or deletion. A failed
                // update leaves it readable and a successful one cannot roll back.
                if (!current.equals(file)) Files.move(current, file, ATOMIC_MOVE, REPLACE_EXISTING);
                if (pending == null) Files.deleteIfExists(file);
                else Files.move(pending, file, ATOMIC_MOVE, REPLACE_EXISTING);
            } finally {
                if (pending != null) Files.deleteIfExists(pending);
            }
        }
    }
}
