// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gnex;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class GnexLibrary extends ManagedGameLibrary {
    static final String ROM = "Kingston-2.12.rom";
    static final String SWERVE = "swv21brew.mod";
    static final String ROM_HASH = "743d0b9a377dc6a3f0a80b7816cee575ad2f8249643876367c4bfaac54ddd19a";
    public GnexLibrary() { super("gnex", GnexActivity.class); }
    @Override protected int platformId(Properties info) { return 59; }
    @Override protected int firstCardId() { return -858000000; }
    @Override protected String platformName(Properties info) { return "GVM / GNEX"; }
    @Override protected String variant(Properties info) { return info.getProperty("variant", "GNEX"); }
    @Override protected String filename(Properties info) { return "game.sgs"; }
    static File system(Context c) { return new File(StoragePaths.library(c), "gnex/system"); }
    @Override protected String missingSystemFile(Context c, String id, String format) {
        // Both SGS variants need the ROM. Only some 3D titles use Swerve.
        File rom = new File(system(c), ROM);
        return rom.isFile() && rom.length() > 0 ? null : "Kingston K-PEX 100 v2.12 ROM";
    }
    File installed(Context c, String id) throws IOException {
        if (id == null || !id.matches("[0-9a-f]{64}")) throw new IOException("Choose an installed SGS game");
        return new File(new File(root(c), id), "game.sgs");
    }
    @Override public ExternalLibrary.Item install(Context context, Uri uri) throws IOException {
        String name = displayName(context, uri);
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) return super.install(context, uri);
        ExternalLibrary.Item first = null;
        String source = SourceIdentity.key(uri);
        try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IOException("Cannot open game collection");
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(stream),
                    java.nio.charset.StandardCharsets.ISO_8859_1)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    String path = entry.getName();
                    if (entry.isDirectory() || path.startsWith("__MACOSX/") ||
                            !path.toLowerCase(Locale.ROOT).endsWith(".sgs")) continue;
                    ExternalLibrary.Item game = installStream(context, new File(path).getName(),
                            first == null ? source : source + "#" + Uri.encode(path), zip);
                    if (first == null) first = game;
                }
            }
        }
        if (first == null) throw new IOException("Choose a ZIP containing SGS games");
        return first;
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        byte[] h = new byte[52];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(h);
            if (h[0] == 32 && h[1] == 0 && h[2] == 0 && h[3] == 0) {
                System.arraycopy(h, 32, h, 0, 20); in.readFully(h, 20, 32);
            }
        }
        int version = h[0] & 255;
        if ((version & 128) != 0) {
            for (int i = 0; i < h.length; i++) h[i] ^= (byte)0xa5;
            version = h[0] & 255;
        }
        if (version != 1 && version != 2 && version != 4 && version != 36)
            throw new IOException("Choose the compiled SGS game file");
        int end = 10; while (end < 26 && h[end] != 0) end++;
        String title = new String(h, 10, end-10, Charset.forName("MS949")).trim();
        info.setProperty("title", title.isEmpty() ? name.replaceFirst("(?i)\\.sgs$", "") : title);
        info.setProperty("variant", version < 4 ? "GVM" : "GNEX");
        return SourceIdentity.sha256(file);
    }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        File dir = system(c); Files.createDirectories(dir.toPath());
        File tmp = File.createTempFile("firmware-", ".tmp", dir);
        try {
            try (InputStream input = c.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("Cannot open firmware");
                Files.copy(input,tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
            String hash = SourceIdentity.sha256(tmp);
            String target;
            if (ROM_HASH.equals(hash)) target = ROM;
            else if ("1e76412e158bc3948bf6ad173b181368e0f0d554d6b0e1488a29402d96b0cdab".equals(hash)) target = SWERVE;
            else throw new IOException("Choose the Kingston K-PEX 100 v2.12 ROM or Swerve 2.1 module");
            Files.move(tmp.toPath(),new File(dir,target).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp.toPath()); }
    }
}
