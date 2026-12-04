/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.casio;

import android.content.Context;
import android.graphics.Bitmap;
import java.nio.file.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.handheld.NativeGameArchive;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class CasioLibrary extends CartridgeLibrary {
    public CasioLibrary() { super("casio", CasioActivity.class); }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".g1a"); }
    @Override protected String filename(Properties info) { return "addin.g1a"; }
    @Override protected String variant(Properties info) { return "G1A"; }
    // Calculator actions use PlatformControls defaults and the player's physical profile.
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {}
    @Override protected int firstCardId() { return -451000000; }
    @Override protected int platformId(Properties info) { return 85; }
    @Override protected String platformName(Properties info) { return "Casio fx-9860G"; }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) return super.inspect(context, file, name, info);
        String entry = NativeGameArchive.unpack(file, info, this::cartridge, false);
        File content = new File(file.getParentFile(), "content");
        File adjacent = new File(content, entry).getParentFile();
        Files.move(adjacent.toPath(), file.toPath().resolveSibling("seed"));
        if (content.exists()) removeTree(content);
        String base = new File(entry).getName();
        info.setProperty("title", base.substring(0, base.length() - 4));
        inspectImage(file, base, info);
        return SourceIdentity.sha256(file);
    }

    /* Move verified files on the same volume. Existing game progress wins on reimport. */
    private static void mergeSeed(File source, File target) throws IOException {
        if (!source.isDirectory()) return;
        File[] children = source.listFiles();
        if (children == null) throw new IOException("Cannot read add-in data");
        Files.createDirectories(target.toPath());
        for (File child : children) {
            File destination = new File(target, child.getName());
            if (child.isDirectory()) mergeSeed(child, destination);
            else if (!destination.exists()) Files.move(child.toPath(), destination.toPath());
        }
    }

    @Override protected void mergePackage(File stage, File target) throws IOException {
        mergeSeed(new File(stage, "seed"), new File(target, "seed"));
    }

    @Override protected void imported(Context context, String id, Properties info) throws IOException {
        File seed = new File(new File(root(context), id), "seed");
        if (!seed.isDirectory()) return;
        mergeSeed(seed, new File(StoragePaths.library(context), "casio/data/" + id + "/fls0"));
        removeTree(seed);
    }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            if (!cartridge(name) || in.length() <= 512 || in.readLong() != 0xaaacbdaf90889a8dL || in.read() != 12)
                throw new IOException("Invalid monochrome Casio add-in");
            byte[] title = new byte[8];
            in.seek(0x1d4);
            in.readFully(title);
            int chars = 0;
            while (chars < title.length && title[chars] >= 32 && title[chars] < 127) chars++;
            String label = new String(title, 0, chars, StandardCharsets.US_ASCII).trim();
            if (label.isEmpty() || "Default".equalsIgnoreCase(label))
                label = name.substring(0, name.length() - 4);
            info.setProperty("title", label);
            info.setProperty("format", variant(info));
        }
    }
    @Override protected void updateImport(Properties existing, Properties info) {
        super.updateImport(existing, info);
        if ("Default".equals(existing.getProperty("title")) && !existing.containsKey("importedTitle"))
            existing.setProperty("title", info.getProperty("title"));
    }

    @Override protected void extractInstalledArt(File game, File directory) throws IOException {
        byte[] icon = new byte[68];
        try (RandomAccessFile file = new RandomAccessFile(game, "r")) {
            file.seek(0x4c);
            file.readFully(icon);
        }
        int[] pixels = new int[30 * 17];
        boolean drawn = false;
        for (int i = 0; i < pixels.length; i++) {
            int x = i % 30, y = i / 30;
            boolean dark = (icon[y * 4 + x / 8] & (128 >> (x % 8))) != 0;
            drawn |= dark;
            pixels[i] = dark ? 0xff20291f : 0xffc9d5ad;
        }
        if (!drawn) return;
        Bitmap image = Bitmap.createBitmap(pixels, 30, 17, Bitmap.Config.ARGB_8888);
        try (OutputStream out = new FileOutputStream(new File(directory,"icon.png"))) {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("Cannot write add-in icon");
        } finally { image.recycle(); }
    }
}
