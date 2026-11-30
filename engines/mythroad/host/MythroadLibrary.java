// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.mythroad;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.catalog.MythroadPackage;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class MythroadLibrary extends CartridgeLibrary {
    public MythroadLibrary() { super("mythroad", MythroadActivity.class); }
    @Override protected String platformName(Properties info) { return "Mythroad / Sky-Mobi MRP"; }
    @Override protected int platformId(Properties info) { return 71; }
    @Override protected int firstCardId() { return -880000000; }
    @Override protected String variant(Properties info) { return "MRP"; }
    @Override protected String filename(Properties info) { return "game.mrp"; }
    @Override protected void configureProfile(ProfileModel profile) { /* Shared phone keypad. */ }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".mrp"); }
    // Prefer the outer game to MRP plug-ins and resource packages in subdirectories.
    @Override protected ZipEntry selectImage(ZipFile zip) throws IOException {
        ZipEntry game = null;
        int depth = Integer.MAX_VALUE;
        boolean ambiguous = false;
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            ZipEntry e = it.nextElement();
            if (e.isDirectory() || !cartridge(e.getName())) continue;
            int level = e.getName().replace('\\', '/').split("/").length;
            if (level < depth) {
                game = e;
                ambiguous = false;
                depth = level;
            } else if (level == depth) ambiguous = true;
        }
        if (ambiguous) throw new IOException("Choose a ZIP with one main MRP game");
        return game;
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        String bundleId = null;
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry game = selectImage(zip);
                if (game == null) throw new IOException("No Mythroad game in ZIP");
                String main = game.getName().replace('\\', '/');
                String parent = main.substring(0, main.lastIndexOf('/') + 1);
                Path extras = file.toPath().resolveSibling("companions");
                for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
                    ZipEntry e = it.nextElement();
                    String path = e.getName().replace('\\', '/');
                    if (e.isDirectory() || path.equals(main) || !path.startsWith(parent)) continue;
                    Path target = extras.resolve(path.substring(parent.length())).normalize();
                    if (!target.startsWith(extras) || target.equals(extras)) throw new IOException("Invalid companion path");
                    if (bundleId == null) bundleId = SourceIdentity.sha256(file);
                    Files.createDirectories(target.getParent());
                    try (InputStream in = zip.getInputStream(e)) {
                        if (Files.copy(in, target) != e.getSize()) throw new IOException("Incomplete companion file");
                    }
                }
            }
        }
        String id = super.inspect(context, file, name, info);
        return bundleId == null ? id : bundleId;
    }

    @Override public void installSystemFile(Context context, Uri uri, String model) throws IOException {
        String name = displayName(context, uri);
        if (!cartridge(name) || !name.equals(new File(name).getName()) || name.indexOf('\\') >= 0)
            throw new IOException("Choose an MRP runtime plug-in");
        Path plugins = new File(StoragePaths.library(context), "mythroad/system/plugins").toPath();
        Files.createDirectories(plugins);
        Path temp = Files.createTempFile(plugins, ".install-", ".tmp");
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open plug-in");
            Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
            MythroadPackage.header(temp.toFile());
            Files.move(temp, plugins.resolve(name), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
    }

    static void preparePlugins(Context context, File game, Path guest) throws IOException {
        File[] plugins = new File(StoragePaths.library(context), "mythroad/system/plugins")
                .listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".mrp"));
        if (plugins == null || plugins.length == 0) return;
        Path targetDir = Files.createDirectories(guest.resolve("plugins"));
        for (File plugin : plugins) {
            if (new File(game.getParentFile(), "companions/plugins/" + plugin.getName()).isFile()) continue;
            Path target = targetDir.resolve(plugin.getName());
            if (Files.isRegularFile(target) && plugin.length() == Files.size(target)
                    && Files.getLastModifiedTime(target).equals(Files.getLastModifiedTime(plugin.toPath()))) continue;
            Path temp = Files.createTempFile(targetDir, ".plugin-", ".tmp");
            try {
                Files.copy(plugin.toPath(), temp, StandardCopyOption.REPLACE_EXISTING);
                Files.setLastModifiedTime(temp, Files.getLastModifiedTime(plugin.toPath()));
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(temp); }
        }
    }

    static void prepareCompanions(File game, Path guest) throws IOException {
        Path extras = game.toPath().resolveSibling("companions");
        if (!Files.isDirectory(extras)) return;
        try (java.util.stream.Stream<Path> paths = Files.walk(extras)) {
            Iterator<Path> entries = paths.iterator();
            while (entries.hasNext()) {
                Path source = entries.next();
                if (!Files.isRegularFile(source)) continue;
                Path target = guest.resolve(extras.relativize(source));
                if (Files.exists(target)) continue; // Keep changes made by the running game.
                Files.createDirectories(target.getParent());
                Path temp = Files.createTempFile(target.getParent(), "resource-", ".tmp");
                try {
                    Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(temp, target);
                } finally { Files.deleteIfExists(temp); }
            }
        }
    }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!cartridge(name)) throw new IOException("Choose an MRP game");
        String title = MythroadPackage.title(MythroadPackage.header(file));
        if (!title.isEmpty()) info.setProperty("title", title);
    }
}
