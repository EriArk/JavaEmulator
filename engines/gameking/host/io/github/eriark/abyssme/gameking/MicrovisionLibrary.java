/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.MicrovisionCatalog;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class MicrovisionLibrary extends CartridgeLibrary {
    public MicrovisionLibrary() { super("microvision", MicrovisionGameActivity.class); }

    @Override protected boolean cartridge(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".bin") || lower.endsWith(".rom") || lower.endsWith(".mv")
                || !new File(lower).getName().contains(".");
    }

    @Override protected ZipEntry selectImage(ZipFile zip) throws IOException {
        ZipEntry image = null;
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            ZipEntry e = it.nextElement();
            if (!MicrovisionCatalog.size(e.getSize()) || !cartridge(e.getName())) continue;
            if (image != null) throw new IOException("Choose one Microvision cartridge from this collection");
            image = e;
        }
        return image;
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry image = selectImage(zip);
                if (image != null) {
                    String entry = image.getName();
                    int dot = entry.lastIndexOf('.');
                    String base = dot > entry.lastIndexOf('/') ? entry.substring(0, dot) : entry;
                    ZipEntry sticker = zip.getEntry(base + "_snap.bmp");
                    if (sticker != null && sticker.getSize() > 0 && sticker.getSize() <= 24L * 1024 * 1024)
                        copyCover(zip, sticker, new File(file.getParentFile(), "cover.png"));
                }
            }
        }
        String id = super.inspect(context, file, name, info);
        MicrovisionCatalog entry = MicrovisionCatalog.identify(context, file);
        if (entry != null) {
            info.setProperty("title", entry.title);
            if ("sprblock".equals(entry.software)) info.setProperty("controlLayout", "microvision-sprblock");
        }
        return id;
    }

    private static void copyCover(ZipFile zip, ZipEntry entry, File destination) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = zip.getInputStream(entry)) { BitmapFactory.decodeStream(in, null, options); }
        if (options.outWidth <= 0 || options.outHeight <= 0) return;
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 768) options.inSampleSize *= 2;
        try (InputStream in = zip.getInputStream(entry)) {
            Bitmap cover = BitmapFactory.decodeStream(in, null, options);
            if (cover != null) try (OutputStream out = new FileOutputStream(destination)) {
                cover.compress(Bitmap.CompressFormat.PNG, 100, out);
            } finally { cover.recycle(); }
        }
    }

    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!MicrovisionCatalog.size(file.length())) throw new IOException("Choose a 1 KiB or 2 KiB Microvision cartridge");
    }
    @Override protected String filename(Properties info) { return "game.bin"; }
    @Override protected String variant(Properties info) { return "Microvision cartridge"; }
    @Override protected int firstCardId() { return -1050000000; }
    @Override protected int platformId(Properties info) { return 37; }
    @Override protected String platformName(Properties info) { return "Microvision"; }
}
