// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.newton;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.NewtonPackage;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class NewtonLibrary extends ManagedGameLibrary {
    public NewtonLibrary() {
        super("newton", NewtonActivity.class);
    }
    @Override
    protected int firstCardId() {
        return -910000000;
    }
    @Override
    protected int platformId(Properties p) {
        return 48;
    }
    @Override
    protected String platformName(Properties p) {
        return "Apple Newton";
    }
    @Override
    protected String variant(Properties p) {
        return "Newton OS";
    }
    @Override
    protected String filename(Properties p) {
        return "game.pkg";
    }
    @Override
    public ExternalLibrary.Item install(Context c, Uri uri) throws IOException {
        String name = displayName(c, uri);
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip"))
            return super.install(c, uri);
        Path archive = Files.createTempFile(c.getCacheDir().toPath(), ".newton-games-", ".zip");
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null)
                    throw new IOException("Cannot read Newton game archive");
                Files.copy(in, archive, StandardCopyOption.REPLACE_EXISTING);
            }
            try (ZipFile zip =
                     new ZipFile(archive.toFile(), java.nio.charset.StandardCharsets.ISO_8859_1)) {
                List<ZipEntry> games = NewtonPackage.games(zip);
                if (games.isEmpty())
                    throw new IOException("No Newton package in archive");
                ExternalLibrary.Item first = null;
                for (ZipEntry entry : games) {
                    String key = SourceIdentity.key(uri);
                    if (games.size() > 1)
                        key += "#" + Uri.encode(entry.getName());
                    try (InputStream in = zip.getInputStream(entry)) {
                        ExternalLibrary.Item card =
                            installStream(c, new File(entry.getName()).getName(), key, in);
                        if (first == null)
                            first = card;
                    }
                }
                return first;
            }
        } finally {
            Files.deleteIfExists(archive);
        }
    }
    @Override
    protected String inspect(Context c, File source, String name, Properties info) throws IOException {
        String title = NewtonPackage.title(source);
        if (!title.isEmpty())
            info.setProperty("title", title);
        return SourceIdentity.sha256(source);
    }
    File game(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}"))
            throw new IOException("Invalid Newton game ID");
        File game = new File(new File(root(c), id), "game.pkg");
        if (!game.isFile())
            throw new IOException("Newton package is missing");
        return game;
    }
    private static File firmware(Context c) {
        return new File(StoragePaths.library(c), "newton/firmware");
    }
    static File selected(Context c) {
        File dir = firmware(c);
        File preferred =
            new File(dir, c.getSharedPreferences("newton", 0).getString("rom", "missing") + ".rom");
        if (!preferred.isFile()) {
            File[] restored = dir.listFiles((d, n) -> n.matches("[a-f0-9]{64}\\.rom"));
            if (restored != null && restored.length == 1)
                return restored[0];
        }
        return preferred;
    }
    @Override
    public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path dir = firmware(c).toPath();
        Files.createDirectories(dir);
        Path rom = Files.createTempFile(dir, ".import-", ".tmp");
        try (InputStream raw = c.getContentResolver().openInputStream(uri)) {
            if (raw == null)
                throw new IOException("Cannot read Newton ROM");
            if (displayName(c, uri).toLowerCase(Locale.ROOT).endsWith(".zip")) {
                Path archive = Files.createTempFile(c.getCacheDir().toPath(), ".newton-", ".zip");
                try {
                    Files.copy(raw, archive, StandardCopyOption.REPLACE_EXISTING);
                    try (ZipFile zip = new ZipFile(archive.toFile())) {
                        List<? extends ZipEntry> entries = Collections.list(zip.entries());
                        entries.sort(Comparator.comparingInt(e -> rank(e.getName())));
                        boolean found = false;
                        for (ZipEntry entry : entries) {
                            if (entry.getSize() != 8 * 1024 * 1024)
                                continue;
                            try (InputStream in = zip.getInputStream(entry)) {
                                if (copyRom(in, rom)) {
                                    found = true;
                                    break;
                                }
                            }
                        }
                        if (!found)
                            throw new IOException("No 8 MiB Newton ROM in archive");
                    }
                } finally {
                    Files.deleteIfExists(archive);
                }
            } else if (!copyRom(raw, rom))
                throw new IOException("Expected an 8 MiB Newton ROM image");
            String hash = SourceIdentity.sha256(rom.toFile());
            Files.move(rom, dir.resolve(hash + ".rom"), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
            c.getSharedPreferences("newton", 0).edit().putString("rom", hash).apply();
        } finally {
            Files.deleteIfExists(rom);
        }
    }
    private static int rank(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("2100") ? 0 : n.contains("2000") ? 1 : n.contains("emate") ? 2 : 3;
    }
    private static boolean copyRom(InputStream in, Path dest) throws IOException {
        int first = in.read();
        if (first != 0xea)
            return false;
        try (OutputStream out = Files.newOutputStream(dest)) {
            out.write(first);
            int total = 1, n;
            byte[] buf = new byte[65536];
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > 8 * 1024 * 1024)
                    return false;
                out.write(buf, 0, n);
            }
            return total == 8 * 1024 * 1024;
        }
    }
}
