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

public class CasioLibrary extends CartridgeLibrary {
    public static final class Prizm extends CasioLibrary {
        public Prizm() { super(true); }
    }
    private final boolean color;
    final String storageName;
    private final String extension;

    public CasioLibrary() { this(false); }
    private CasioLibrary(boolean color) {
        super(color ? "prizm" : "casio", CasioActivity.class);
        this.color = color;
        storageName = color ? "prizm" : "casio";
        extension = color ? ".g3a" : ".g1a";
    }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(extension); }
    @Override protected String filename(Properties info) { return "addin" + extension; }
    @Override protected String variant(Properties info) { return color ? "G3A" : "G1A"; }
    // Calculator actions use PlatformControls defaults and the player's physical profile.
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {}
    @Override protected int firstCardId() { return color ? -452000000 : -451000000; }
    @Override protected int platformId(Properties info) { return color ? 86 : 85; }
    @Override protected String platformName(Properties info) { return color ? "Casio Prizm / fx-CG" : "Casio fx-9860G"; }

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
        mergeSeed(seed, new File(StoragePaths.library(context), storageName + "/data/" + id + "/fls0"));
        removeTree(seed);
    }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            if (!cartridge(name) || in.length() <= (color ? 0x7000 : 512) || in.readLong() != 0xaaacbdaf90889a8dL || in.read() != (color ? 0xd3 : 12))
                throw new IOException("Invalid " + platformName(info) + " add-in");
            byte[] title = new byte[color ? 16 : 8];
            in.seek(color ? 0x40 : 0x1d4);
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
        int width = color ? 92 : 30, height = color ? 64 : 17;
        int[] pixels = new int[width * height];
        boolean drawn = false;
        try (RandomAccessFile file = new RandomAccessFile(game, "r")) {
            if (color) {
                for (int address : new int[]{0x1000, 0x4000}) {
                    byte[] icon = new byte[pixels.length * 2];
                    file.seek(address);
                    file.readFully(icon);
                    for (int i = 0; i < pixels.length; i++) {
                        int rgb = (icon[i * 2] & 255) << 8 | (icon[i * 2 + 1] & 255);
                        drawn |= rgb != 0;
                        pixels[i] = 0xff000000 | (rgb >> 11) * 255 / 31 << 16
                                | (rgb >> 5 & 63) * 255 / 63 << 8 | (rgb & 31) * 255 / 31;
                    }
                    if (drawn) break;
                }
            } else {
                byte[] icon = new byte[68];
                file.seek(0x4c);
                file.readFully(icon);
                for (int i = 0; i < pixels.length; i++) {
                    int x = i % width, y = i / width;
                    boolean dark = (icon[y * 4 + x / 8] & (128 >> (x % 8))) != 0;
                    drawn |= dark;
                    pixels[i] = dark ? 0xff20291f : 0xffc9d5ad;
                }
            }
        }
        if (!drawn) return;
        Bitmap image = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
        try (OutputStream out = new FileOutputStream(new File(directory,"icon.png"))) {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("Cannot write add-in icon");
        } finally { image.recycle(); }
    }
}
