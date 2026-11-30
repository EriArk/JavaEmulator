// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.spmp8000;

import android.content.Context;
import android.net.Uri;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.catalog.SpmpPackage;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import ru.playsoftware.j2meloader.handheld.NativeGameArchive;

public final class SpmpLibrary extends CartridgeLibrary {
    public SpmpLibrary() { super("spmp8000", SpmpActivity.class); }
    @Override protected int firstCardId() { return -910000000; }
    @Override protected int platformId(Properties info) { return 74; }
    @Override protected String platformName(Properties info) { return "Letcool / SPMP8000"; }
    @Override protected String variant(Properties info) { return "NGame1.0"; }
    @Override protected boolean cartridge(String path) { return path.toLowerCase(Locale.ROOT).endsWith(".bin"); }
    @Override protected String filename(Properties info) {
        try { return "content/" + NativeGameArchive.relative(info.getProperty("entry", "game.bin")); }
        catch (IOException e) { throw new IllegalArgumentException("Invalid installed game path", e); }
    }

    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        String bundle = null;
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            String entry = null;
            try (ZipFile zip = new ZipFile(file)) {
                for (ZipEntry candidate : Collections.list(zip.entries())) {
                    if (candidate.isDirectory() || !cartridge(candidate.getName())) continue;
                    try (InputStream in = zip.getInputStream(candidate)) {
                        if (SpmpPackage.title(in, candidate.getSize()) == null) continue;
                    }
                    if (entry != null) throw new IOException("Choose one NGame executable or a ZIP containing a single game");
                    entry = candidate.getName();
                }
                if (entry == null) throw new IOException("No NGame1.0 executable in this ZIP");
            }
            bundle = SourceIdentity.sha256(file);
            name = new File(NativeGameArchive.unpack(file, info, entry::equals, false)).getName();
        }
        try (InputStream in = new FileInputStream(file)) {
            String title = SpmpPackage.title(in, file.length());
            if (title == null) throw new IOException("Expected a native NGame1.0 game");
            if (title.isEmpty()) title = name.replaceFirst("(?i)\\.bin$", "");
            info.setProperty("title", title);
        }
        Files.createDirectories(new File(file.getParentFile(), filename(info)).toPath().getParent());
        return info.containsKey("entry") ? bundle : SourceIdentity.sha256(file);
    }

    @Override protected String packageArtMarker() { return "ngame-icon-v1"; }
    @Override protected void extractInstalledArt(File game, File directory) throws IOException {
        File target = new File(directory, "icon.png");
        if (target.isFile()) return;
        try (RandomAccessFile input = new RandomAccessFile(game, "r")) {
            input.seek(0x78);
            long size = Integer.toUnsignedLong(Integer.reverseBytes(input.readInt()));
            if (size < 3 || size > 2 * 1024 * 1024 || size > input.length() - 128) return;
            input.seek(input.length() - size);
            byte[] jpeg = new byte[(int) size];
            input.readFully(jpeg);
            if ((jpeg[0] & 255) != 255 || (jpeg[1] & 255) != 216) return;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
            if (options.outWidth < 1 || options.outHeight < 1 || options.outWidth > 1024 || options.outHeight > 1024) return;
            Bitmap icon = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
            if (icon != null) {
                try { GameArtwork.writeBitmap(target, icon); } finally { icon.recycle(); }
            }
        }
    }

    @Override public void installSystemFile(Context context, Uri uri, String model) throws IOException {
        Path dir = new File(StoragePaths.library(context),"spmp8000/system/spmp8000").toPath();
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, ".tones-", ".tmp");
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open instrument bank");
            try (OutputStream out = Files.newOutputStream(temp)) {
                byte[] block = new byte[8192];
                int total = 0;
                for (int n; (n = in.read(block)) >= 0;) {
                    total += n;
                    if (total > 8 * 1024 * 1024) throw new IOException("Instrument bank is too large");
                    out.write(block, 0, n);
                }
            }
            try (DataInputStream bank = new DataInputStream(Files.newInputStream(temp))) {
                long size = Files.size(temp);
                boolean melodic = false, percussion = false;
                for (int i = 0; i < 256; i++) {
                    long offset = Integer.toUnsignedLong(Integer.reverseBytes(bank.readInt()));
                    if (offset < 128) continue; // Alias within this half of the patch table.
                    if (offset < 1024 || offset >= size) throw new IOException("Invalid SPMP8000 instrument table");
                    if (i < 128) melodic = true; else percussion = true;
                }
                if (!melodic || !percussion) throw new IOException("Missing SPMP8000 instrument samples");
            }
            Files.move(temp, dir.resolve("tonelib.bin"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
}
