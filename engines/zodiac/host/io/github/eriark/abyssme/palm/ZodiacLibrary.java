// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.*;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class ZodiacLibrary extends ManagedGameLibrary {
    public ZodiacLibrary() {
        super("zodiac", ZodiacActivity.class);
    }
    @Override
    protected int firstCardId() {
        return -920000000;
    }
    @Override
    protected int platformId(Properties p) {
        return 49;
    }
    @Override
    protected String platformName(Properties p) {
        return "Tapwave Zodiac";
    }
    @Override
    protected String variant(Properties p) {
        return "Tapwave Native Application";
    }
    @Override
    protected String filename(Properties p) {
        return p.getProperty("bundle", "false").equals("true") ? "game.zip" : "game.prc";
    }

    static ZipFile zip(File file) throws IOException {
        return new ZipFile(file, StandardCharsets.ISO_8859_1);
    }
    @Override
    protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        String title;
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = zip(file)) {
                List<ZipEntry> apps = ZodiacMedia.games(zip);
                if (apps.isEmpty())
                    throw new IOException("No Tapwave Native Application found");
                try (InputStream in = zip.getInputStream(apps.get(0))) {
                    title = apps.size() == 1 ? ZodiacMedia.title(in) : null;
                }
                info.setProperty("bundle", "true");
            }
        } else {
            try (InputStream in = new FileInputStream(file)) {
                title = ZodiacMedia.title(in);
            }
            if (title == null)
                throw new IOException("Expected a Tapwave Native Application");
        }
        if (title != null)
            info.setProperty("title", title);
        return SourceIdentity.sha256(file);
    }

    File game(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}"))
            throw new IOException("Missing Zodiac game");
        File dir = new File(root(c), id);
        return new File(dir, filename(load(dir)));
    }
    static File firmware(Context c) {
        return new File(StoragePaths.library(c), "zodiac/firmware/zodiac.rom");
    }
    @Override
    public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        File dest = firmware(c);
        Files.createDirectories(dest.toPath().getParent());
        Path tmp = Files.createTempFile(dest.toPath().getParent(), ".zodiac-", ".tmp");
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null)
                throw new IOException("Cannot open Zodiac firmware");
            boolean found = false;
            if (displayName(c, uri).toLowerCase(Locale.ROOT).endsWith(".zip")) {
                Path archive = Files.createTempFile(c.getCacheDir().toPath(), "zodiac-rom-", ".zip");
                try {
                    Files.copy(in, archive, StandardCopyOption.REPLACE_EXISTING);
                    try (ZipFile z = zip(archive.toFile())) {
                        for (ZipEntry e : Collections.list(z.entries())) {
                            if (!e.getName().toLowerCase(Locale.ROOT).matches(".*\\.(prc|bin|rom)"))
                                continue;
                            try (InputStream part = z.getInputStream(e);
                                 OutputStream out = Files.newOutputStream(tmp)) {
                                if (ZodiacMedia.firmware(part, out)) {
                                    found = true;
                                    break;
                                }
                            }
                        }
                    }
                } finally {
                    Files.deleteIfExists(archive);
                }
            } else
                try (OutputStream out = Files.newOutputStream(tmp)) {
                    found = ZodiacMedia.firmware(in, out);
                }
            if (!found)
                throw new IOException("Choose a Zodiac ROM image or the 1.1 ROM updater");
            Files.move(
                tmp, dest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
