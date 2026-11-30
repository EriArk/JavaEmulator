// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.lavax;

import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.LavaPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import ru.playsoftware.j2meloader.handheld.NativeGameArchive;

public final class LavaLibrary extends CartridgeLibrary {
    public LavaLibrary() { super("lavax", LavaActivity.class); }
    @Override protected int firstCardId() { return -920000000; }
    @Override protected int platformId(Properties info) { return 75; }
    @Override protected String platformName(Properties info) { return "LavaX"; }
    @Override protected String variant(Properties info) { return info.getProperty("format"); }
    @Override protected boolean cartridge(String name) { return LavaPackage.extension(name); }
    @Override protected void configureProfile(ProfileModel profile) { }
    @Override protected String filename(Properties info) {
        String entry = info.getProperty("entry", "game." + info.getProperty("format", "LAV").toLowerCase(Locale.ROOT));
        try { return "content/" + NativeGameArchive.relative(entry); }
        catch (IOException e) { throw new IllegalArgumentException("Invalid LavaX game path", e); }
    }

    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        String bundle = null;
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            String program = mainEntry(file);
            bundle = SourceIdentity.sha256(file);
            name = new File(NativeGameArchive.unpack(file, info, program::equals, false)).getName();
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            if (!cartridge(name) || !LavaPackage.playable(in, name))
                throw new IOException("Choose a LAV program or a PAC containing a LAV program");
        }
        int dot = name.lastIndexOf('.');
        info.setProperty("title", name.substring(0, dot));
        info.setProperty("format", name.substring(dot + 1).toUpperCase(Locale.ROOT));
        Files.createDirectories(new File(file.getParentFile(), filename(info)).toPath().getParent());
        return info.containsKey("entry") ? bundle : SourceIdentity.sha256(file);
    }

    private String mainEntry(File archive) throws IOException {
        List<String> programs = new ArrayList<>(), packages = new ArrayList<>();
        try (ZipFile zip = new ZipFile(archive)) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                String name = entry.getName();
                if (entry.isDirectory() || !cartridge(name)) continue;
                try (InputStream in = new BufferedInputStream(zip.getInputStream(entry))) {
                    if (LavaPackage.playable(in, name))
                        (name.toLowerCase(Locale.ROOT).endsWith(".lav") ? programs : packages).add(name);
                }
            }
        }
        List<String> entries = programs.isEmpty() ? packages : programs;
        if (entries.size() != 1) throw new IOException("Choose a ZIP with one LavaX game");
        return entries.get(0);
    }
}
