// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wqx;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class WqxLibrary extends CartridgeLibrary {
    static final int ROM_SIZE = 24 * 1024 * 1024;
    private static final String ROM = "obj_lu.bin";
    public WqxLibrary() { super("wqx", WqxGameActivity.class); }
    @Override protected int firstCardId() { return -469000000; }
    @Override protected int platformId(Properties info) { return 77; }
    @Override protected String platformName(Properties info) { return "Wenquxing NC1020"; }
    @Override protected String variant(Properties info) { return "FLS"; }
    @Override protected String filename(Properties info) { return "game.fls"; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".fls"); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!cartridge(name) || file.length() != 1024 * 1024)
            throw new IOException("Choose a 1 MiB NC1020 flash image (.fls)");
        info.setProperty("format", "FLS");
    }
    static File system(Context c) { return new File(StoragePaths.library(c), "wqx/system"); }
    @Override protected String missingSystemFile(Context c, String id, String format) {
        File rom = new File(system(c), ROM);
        return rom.isFile() && rom.length() == ROM_SIZE ? null : ROM + " (24 MiB)";
    }

    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path dir = system(c).toPath();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, ".rom-", ".tmp");
        try (InputStream source = c.getContentResolver().openInputStream(uri)) {
            if (source == null) throw new IOException("Cannot open the NC1020 system ROM");
            boolean found = false;
            if (displayName(c, uri).toLowerCase(Locale.ROOT).endsWith(".zip")) {
                try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(source))) {
                    for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                        if (entry.isDirectory() || !new File(entry.getName().replace('\\','/')).getName().equalsIgnoreCase(ROM)) continue;
                        if (found) throw new IOException("Choose a ZIP containing one NC1020 ROM");
                        copyRom(zip, tmp);
                        found = true;
                    }
                }
                if (!found) throw new IOException("The ZIP must contain obj_lu.bin");
            } else copyRom(source, tmp);
            Files.move(tmp, dir.resolve(ROM), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
    private static void copyRom(InputStream in, Path target) throws IOException {
        int size = 0;
        byte[] bytes = new byte[65536];
        try (OutputStream out = Files.newOutputStream(target)) {
            for (int count; (count = in.read(bytes)) != -1;) {
                size += count;
                if (size > ROM_SIZE) break;
                out.write(bytes, 0, count);
            }
        }
        if (size != ROM_SIZE) throw new IOException("The NC1020 system ROM must be 24 MiB");
    }
}
