// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.picosystem;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.PicoSystemUf2;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class PicoLibrary extends CartridgeLibrary {
    public PicoLibrary() { super("picosystem", PicoActivity.class); }
    @Override protected String platformName(Properties p) { return "Pimoroni PicoSystem"; }
    @Override protected int platformId(Properties p) { return 69; }
    @Override protected int firstCardId() { return -869000000; }
    @Override protected String variant(Properties p) { return "RP2040"; }
    @Override protected String filename(Properties p) { return "game.uf2"; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".uf2"); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!cartridge(name)) throw new IOException("Choose PicoSystem UF2 firmware");
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            PicoSystemUf2.check(in, file.length(), true);
        }
        info.setProperty("format", variant(info));
    }
    // Let PlatformControls resolve defaults so saved controller overrides have priority.
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {}
    static File boot(Context context) { return new File(StoragePaths.library(context), "picosystem/system/bootrom.bin"); }
    private static byte[] bootImage(InputStream in) throws IOException {
        byte[] b = new byte[16384];
        new DataInputStream(in).readFully(b);
        if (in.read() != -1 || !ru.playsoftware.j2meloader.catalog.Rp2040SystemImage.isBootRom(b.length, b))
            return null;
        return b;
    }
    @Override public void installSystemFile(Context context, Uri uri, String model) throws IOException {
        byte[] image = null;
        try (InputStream source = context.getContentResolver().openInputStream(uri)) {
            if (source == null) throw new IOException("Could not read the RP2040 boot ROM");
            BufferedInputStream stream = new BufferedInputStream(source);
            stream.mark(4);
            boolean zip = stream.read() == 'P' && stream.read() == 'K';
            stream.reset();
            if (!zip) image = bootImage(stream);
            else try (ZipInputStream entries = new ZipInputStream(stream)) {
                for (ZipEntry e; (e = entries.getNextEntry()) != null;) {
                    if (e.isDirectory() || !e.getName().toLowerCase(Locale.ROOT).endsWith(".bin") ||
                            (e.getSize() >= 0 && e.getSize() != 16384)) continue;
                    byte[] candidate;
                    try { candidate = bootImage(entries); } catch (EOFException shortFile) { continue; }
                    if (candidate == null) continue;
                    if (image != null) throw new IOException("Choose one RP2040 boot ROM from this archive");
                    image = candidate;
                }
            }
        }
        if (image == null) throw new IOException("No RP2040 boot ROM found");
        Path target = boot(context).toPath();
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "boot-", ".tmp");
        try {
            Files.write(temp, image);
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }
}
