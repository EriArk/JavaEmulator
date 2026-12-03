// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bbk;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.BbkPackage;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class BbkLibrary extends CartridgeLibrary {
    private static final int ROM_SIZE = 2 * 1024 * 1024;

    public BbkLibrary() { super("bbk", BbkGameActivity.class); }
    @Override protected int firstCardId() { return -468000000; }
    @Override protected int platformId(Properties info) { return 76; }
    @Override protected String platformName(Properties info) { return "BBK A-Series"; }
    @Override protected String variant(Properties info) { return "GAM"; }
    @Override protected String filename(Properties info) { return "game.gam"; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".gam"); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            if (!cartridge(name) || file.length() < 0x46 || !BbkPackage.matches(in))
                throw new IOException("Choose a BBK GAM game");
        }
    }

    static String selectedModel(Context context) throws IOException {
        Path root = firmwareRoot(context);
        Path selection = root.resolve("selected");
        String model = Files.exists(selection) ? new String(Files.readAllBytes(selection), "US-ASCII") : "a4980";
        for (String candidate : Arrays.asList(model, "a4980", "a4988")) {
            if (!validModel(candidate)) continue;
            File dir = root.resolve(candidate).toFile();
            if (new File(dir, "8.BIN").length() == ROM_SIZE && new File(dir, "E.BIN").length() == ROM_SIZE)
                return candidate;
        }
        throw new IOException("Install the 8.BIN font and E.BIN operating system for the same BBK model");
    }

    private static Path firmwareRoot(Context c) { return new File(StoragePaths.library(c), "bbk/system/bbkemu").toPath(); }
    private static boolean validModel(String s) { return "a4980".equals(s) || "a4988".equals(s); }
    private static String canonical(String filename) {
        String n = new File(filename.replace('\\','/')).getName().toUpperCase(Locale.ROOT);
        if (n.equals("8.BIN") || n.equals("4988.FONT")) return "8.BIN";
        if (n.equals("E.BIN") || n.equals("0E00.DAT")) return "E.BIN";
        return null;
    }

    @Override public synchronized void installSystemFile(Context context, Uri uri, String model) throws IOException {
        if (!validModel(model)) throw new IOException("Select a BBK model before installing firmware");
        Path root = firmwareRoot(context), dir = root.resolve(model);
        Files.createDirectories(dir);
        String name = displayName(context, uri);
        try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new IOException("Could not open BBK firmware");
            Map<String, byte[]> images = new LinkedHashMap<>();
            if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw))) {
                    for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                        String part = canonical(entry.getName());
                        if (part == null || entry.isDirectory()) continue;
                        if (images.containsKey(part)) throw new IOException("Select firmware for one BBK model");
                        images.put(part, readImage(zip));
                    }
                }
            } else if (canonical(name) != null) images.put(canonical(name), readImage(raw));
            if (images.isEmpty()) throw new IOException("Choose 8.BIN, E.BIN or a ZIP with the firmware");
            for (Map.Entry<String, byte[]> image : images.entrySet()) write(dir.resolve(image.getKey()), image.getValue());
            if (Files.isRegularFile(dir.resolve("8.BIN")) && Files.isRegularFile(dir.resolve("E.BIN")))
                write(root.resolve("selected"), model.getBytes("US-ASCII"));
        }
    }

    private static byte[] readImage(InputStream stream) throws IOException {
        byte[] bytes = new byte[ROM_SIZE];
        new DataInputStream(stream).readFully(bytes);
        if (stream.read() != -1) throw new IOException("Each BBK firmware ROM must be 2 MiB");
        return bytes;
    }

    private static void write(Path path, byte[] data) throws IOException {
        Path tmp = Files.createTempFile(path.getParent(), ".bbk-", ".tmp");
        try {
            Files.write(tmp, data);
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
