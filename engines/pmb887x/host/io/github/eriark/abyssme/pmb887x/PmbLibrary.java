// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SiemensFlash;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.PlatformControls;

public final class PmbLibrary extends ManagedGameLibrary {
    public PmbLibrary() { super("pmb887x", PmbActivity.class); }
    @Override protected int platformId(Properties info) { return SiemensFlash.SHELF; }
    @Override protected String platformName(Properties info) { return "Siemens / BenQ-Siemens"; }
    @Override protected String variant(Properties info) { return info.getProperty("model"); }
    @Override protected String filename(Properties info) { return "original.bin"; }
    @Override protected int firstCardId() { return -861000000; }
    @Override protected void configureProfile(ProfileModel profile) {
        ru.playsoftware.j2meloader.config.SharedProfiles.bindControls(profile, PlatformControls.forEngine("pmb887x"));
    }

    @Override protected String inspect(Context c, File input, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) unpack(input);
        String model;
        try (InputStream in = new FileInputStream(input)) { model = SiemensFlash.model(in, input.length()); }
        if (model == null) throw new IOException("Choose a full Siemens or BenQ-Siemens flash dump");
        String board = "siemens-" + model.toLowerCase(Locale.ROOT);
        if ("C1F0".equals(model)) board = "siemens-el71";
        try (InputStream ignored = c.getAssets().open("pmb887x/board/" + board + ".toml")) {
            info.setProperty("board", board);
        } catch (FileNotFoundException missing) {
            throw new IOException("No board definition for " + model);
        }
        info.setProperty("model", model);
        info.setProperty("title", model + " · " + name.replaceFirst("(?i)\\.(zip|bin)$", ""));
        return SourceIdentity.sha256(input);
    }

    @Override protected void mergePackage(File stage, File target) throws IOException {
        // Reimporting a ZIP may supply missing regions for an existing raw dump.
        // Once a region exists it belongs to that installation.
        for (String suffix : new String[]{"otp0", "otp1", "efa"}) {
            Path from = new File(stage, "original.bin.cfi-" + suffix).toPath();
            Path to = new File(target, "original.bin.cfi-" + suffix).toPath();
            if (Files.isRegularFile(from) && !Files.exists(to)) {
                try { Files.move(from, to); } catch (FileAlreadyExistsException ignored) {}
            }
        }
    }

    private static void unpack(File archive) throws IOException {
        Path image = archive.toPath().resolveSibling("unpacked.bin");
        try (ZipFile zip = new ZipFile(archive)) {
            ZipEntry selected = null;
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".bin")) continue;
                try (InputStream in = zip.getInputStream(entry)) {
                    if (SiemensFlash.model(in, entry.getSize()) == null) continue;
                }
                if (selected != null) throw new IOException("Choose one phone image per archive");
                selected = entry;
            }
            if (selected == null) throw new IOException("No Siemens fullflash found in the ZIP");
            try (InputStream in = zip.getInputStream(selected)) { Files.copy(in, image); }
            for (String suffix : new String[]{"otp0", "otp1", "efa"}) {
                ZipEntry side = zip.getEntry(selected.getName() + ".cfi-" + suffix);
                if (side == null) continue;
                if (side.getSize() <= 0 || side.getSize() > 131072) throw new IOException("Invalid flash sidecar");
                try (InputStream in = zip.getInputStream(side)) {
                    Files.copy(in, image.resolveSibling("original.bin.cfi-" + suffix));
                }
            }
        }
        Files.move(image, archive.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    File packageDir(Context c, String id) throws IOException { if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Choose an installed phone"); return new File(root(c), id); }
    Properties info(File dir) throws IOException { return load(dir); }
}
