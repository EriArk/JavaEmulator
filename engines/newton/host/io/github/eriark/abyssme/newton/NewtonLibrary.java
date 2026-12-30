// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.newton;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.NewtonPackage;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class NewtonLibrary extends ManagedGameLibrary {
    private static final int ROM_SIZE = 8 * 1024 * 1024;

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
    private static boolean linked(File dir) {
        return Files.isSymbolicLink(dir.getParentFile().toPath()) || Files.isSymbolicLink(dir.toPath());
    }
    private static boolean usable(File rom) {
        Path path = rom.toPath();
        if (!rom.getName().matches("[a-f0-9]{64}\\.rom")
            || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || rom.length() != ROM_SIZE)
            return false;
        try (InputStream in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            return in.read() == 0xea;
        } catch (IOException unreadable) {
            return false;
        }
    }
    static List<File> installed(Context c, int limit) {
        File dir = firmware(c);
        if (linked(dir) || !dir.isDirectory())
            return Collections.emptyList();
        List<File> images = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir.toPath(), "*.rom")) {
            for (Path path : files) {
                File rom = path.toFile();
                if (usable(rom)) {
                    images.add(rom);
                    if (images.size() == limit)
                        break;
                }
            }
        } catch (IOException | DirectoryIteratorException unreadable) {
            return Collections.emptyList();
        }
        Collections.sort(images);
        return images;
    }
    @Override
    protected String missingSystemFile(Context c, String id, String format) {
        File preferred = preferred(c);
        if (preferred != null && usable(preferred))
            return null;
        // An installed set can still need an explicit choice in the Newton picker.
        return installed(c, 1).isEmpty() ? c.getString(R.string.platform_files_newton) : null;
    }
    @SuppressWarnings("deprecation")
    private static SharedPreferences settings(Context c) {
        // Setup runs in the library process. The player can already be alive in :newton.
        return c.getSharedPreferences("newton", Context.MODE_MULTI_PROCESS);
    }
    private static File preferred(Context c) {
        File dir = firmware(c);
        if (linked(dir))
            return null;
        String hash;
        try {
            hash = settings(c).getString("rom", "");
        } catch (ClassCastException malformed) {
            return null;
        }
        if (hash == null || !hash.matches("[a-f0-9]{64}"))
            return null;
        File preferred = new File(dir, hash + ".rom");
        return Files.exists(preferred.toPath(), LinkOption.NOFOLLOW_LINKS) ? preferred : null;
    }
    static File selected(Context c) {
        File preferred = preferred(c);
        if (preferred != null)
            return usable(preferred) ? preferred : null;
        List<File> restored = installed(c, 2);
        return restored.size() == 1 ? restored.get(0) : null;
    }
    // Worker only. Never run a different image against an existing digest's flash.
    static void verify(Context c, File rom) throws IOException {
        File dir = firmware(c);
        if (!dir.equals(rom.getParentFile()) || linked(dir) || !usable(rom))
            throw new IOException("Newton ROM is no longer available");
        if (!rom.getName().equals(SourceIdentity.sha256(rom) + ".rom"))
            throw new IOException("Newton ROM changed. Choose the original image again.");
    }
    static void select(Context c, File rom) throws IOException {
        verify(c, rom);
        remember(c, rom.getName().substring(0, 64));
    }
    private static void remember(Context c, String hash) throws IOException {
        // Finish the worker's write before resuming Play or recreating the player.
        if (!settings(c).edit().putString("rom", hash).commit())
            throw new IOException("Could not save the Newton ROM selection");
    }
    @Override
    public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path dir = firmware(c).toPath();
        if (linked(dir.toFile()))
            throw new IOException("Linked Newton firmware directory");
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
                            if (entry.isDirectory() || entry.getSize() != ROM_SIZE)
                                continue;
                            try (CheckedInputStream in = new CheckedInputStream(zip.getInputStream(entry), new CRC32())) {
                                if (copyRom(in, rom)) {
                                    if (in.getChecksum().getValue() != entry.getCrc())
                                        throw new IOException("Damaged Newton ROM in archive");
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
            remember(c, hash);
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
                if (total > ROM_SIZE)
                    return false;
                out.write(buf, 0, n);
            }
            return total == ROM_SIZE;
        }
    }
}
