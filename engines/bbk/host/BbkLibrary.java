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
    private static final String PAIR = "8.BIN + E.BIN";

    public BbkLibrary() { super("bbk", BbkGameActivity.class); }
    @Override protected int firstCardId() { return -468000000; }
    @Override protected int platformId(Properties info) { return 76; }
    @Override protected String platformName(Properties info) { return "BBK A-Series"; }
    @Override protected String variant(Properties info) { return "GAM"; }
    @Override protected String filename(Properties info) { return "game.gam"; }
    // The GAM digest identifies the card. A matching import can repair just its cartridge.
    @Override protected boolean refreshContentOnImport(Properties info) { return true; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".gam"); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            if (!cartridge(name) || file.length() < 0x46 || !BbkPackage.matches(in))
                throw new IOException("Choose a BBK GAM game");
        }
    }

    private static boolean validImage(Path image) {
        return Files.isRegularFile(image, LinkOption.NOFOLLOW_LINKS) && Files.isReadable(image)
                && image.toFile().length() == ROM_SIZE;
    }

    private static String missingImages(Path dir) {
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) return PAIR;
        boolean font = validImage(dir.resolve("8.BIN")), os = validImage(dir.resolve("E.BIN"));
        if (font && os) return null;
        return font ? "E.BIN" : os ? "8.BIN" : PAIR;
    }

    private static boolean completePair(Path dir) {
        return missingImages(dir) == null;
    }

    private static String selection(Path root) {
        Path selected = root.resolve("selected");
        if (Files.notExists(selected, LinkOption.NOFOLLOW_LINKS)) {
            // Only legacy libraries without a selection can infer it from the installed pair.
            for (String model : Arrays.asList("a4980", "a4988"))
                if (completePair(root.resolve(model))) return model;
        } else if (Files.isRegularFile(selected, LinkOption.NOFOLLOW_LINKS) && selected.toFile().length() == 5) {
            try {
                String model = new String(Files.readAllBytes(selected), "US-ASCII");
                if (validModel(model)) return model;
            } catch (IOException ignored) {
                // An unreadable selection must not redirect this game to another model's saves.
            }
        }
        return null;
    }

    static synchronized String selectedModel(Context context) throws IOException {
        Path root = firmwareRoot(context);
        String model = selection(root);
        if (model == null) throw new IOException(PAIR);
        String needed = missingImages(root.resolve(model));
        if (needed == null) return model;
        throw new IOException(model.toUpperCase(Locale.ROOT) + "\n" + needed);
    }

    @Override protected String missingSystemFile(Context context, String id, String format) {
        try {
            selectedModel(context);
            return null;
        } catch (IOException missing) {
            return missing.getMessage();
        }
    }

    private static Path firmwareRoot(Context c) { return new File(StoragePaths.library(c), "bbk/system/bbkemu").toPath(); }
    private static boolean validModel(String s) { return "a4980".equals(s) || "a4988".equals(s); }
    private static String canonical(String filename, String model) throws IOException {
        String path = filename.replace('\\', '/').toLowerCase(Locale.ROOT);
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (name.equals("4988.font") || name.equals("0e00.dat")) {
            if (!"a4988".equals(model)) throw new IOException("Select A4988 for 4988.font or 0E00.DAT");
            name = name.equals("4988.font") ? "8.bin" : "e.bin";
        }
        if (!name.equals("8.bin") && !name.equals("e.bin")) return null;
        // Reject ZIP folders labelled for a different model from the one chosen on the shelf.
        for (String part : path.split("/")) {
            if (validModel(part) && !part.equals(model))
                throw new IOException("Select firmware for one BBK model");
        }
        return name.toUpperCase(Locale.ROOT);
    }

    @Override public void installSystemFile(Context context, Uri uri, String model) throws IOException {
        if (!validModel(model)) throw new IOException("Select a BBK model before installing firmware");
        Path root = firmwareRoot(context);
        String name = displayName(context, uri);
        Map<String, byte[]> images = new LinkedHashMap<>();
        try (InputStream raw = context.getContentResolver().openInputStream(uri)) {
            if (raw == null) throw new IOException("Could not open BBK firmware");
            if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw))) {
                    for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                        if (entry.isDirectory()) continue;
                        String part = canonical(entry.getName(), model);
                        if (part == null) continue;
                        if (images.containsKey(part)) throw new IOException("Select firmware for one BBK model");
                        images.put(part, readImage(zip));
                    }
                }
            } else {
                String part = canonical(name, model);
                if (part != null) images.put(part, readImage(raw));
            }
        }
        if (images.isEmpty()) throw new IOException("Choose 8.BIN, E.BIN or a ZIP with the firmware");
        installImages(root, model, images);
    }

    // The registry creates separate providers. Serialize publication with model selection.
    private static synchronized void installImages(Path root, String model, Map<String, byte[]> images) throws IOException {
        Path dir = root.resolve(model);
        Files.createDirectories(dir);
        if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid BBK model directory");
        for (Path path : Arrays.asList(dir.resolve("8.BIN"), dir.resolve("E.BIN"), root.resolve("selected"))) {
            if (!Files.notExists(path, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Invalid BBK firmware path for " + path.getFileName());
        }
        for (Map.Entry<String, byte[]> image : images.entrySet()) write(dir.resolve(image.getKey()), image.getValue());
        if (completePair(dir)) write(root.resolve("selected"), model.getBytes("US-ASCII"));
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
