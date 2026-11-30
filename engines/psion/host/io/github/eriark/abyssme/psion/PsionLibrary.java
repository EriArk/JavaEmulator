// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.psion;

import android.content.Context;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.SiboPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class PsionLibrary extends ManagedGameLibrary {
    public PsionLibrary() { super("psion", PsionActivity.class); }
    @Override protected int firstCardId() { return -920000000; }
    @Override protected int platformId(Properties p) { return 47; }
    @Override protected String platformName(Properties p) { return "Psion"; }
    @Override protected String variant(Properties p) { return p.getProperty("runtime", "SIBO OPL"); }
    @Override protected String activityName(Properties p) {
        return "EPOC32".equals(p.getProperty("runtime")) ? EpocActivity.class.getName() : super.activityName(p);
    }
    File installer(Context c, String id) throws IOException {
        disk(c, id);
        return new File(new File(root(c), id), "source");
    }
    @Override protected String filename(Properties p) { return "source"; }
    @Override protected String inspect(Context c, File source, String name, Properties info) throws IOException {
        if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".sis")) {
            try (InputStream in = new FileInputStream(source)) {
                if (!SiboPackage.epocInstaller(in)) throw new IOException("Expected a Psion EPOC installer");
            }
            info.setProperty("runtime", "EPOC32");
            return SourceIdentity.sha256(source);
        }
        if (!ru.playsoftware.j2meloader.BuildConfig.PSION_SIBO) {
            throw new IOException("Select an EPOC32 SIS installer for this edition.");
        }
        File disk = new File(source.getParentFile(), "drive");
        String program = SiboPackage.install(source, name, disk.toPath());
        info.setProperty("entry", program);
        String leaf = program.substring(program.lastIndexOf('/') + 1, program.lastIndexOf('.'));
        info.setProperty("title", leaf);
        return SourceIdentity.sha256(source);
    }
    File disk(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid Psion game ID");
        return new File(StoragePaths.library(c), "psion/data/" + id + "/m");
    }
    String mount(Context c, String id) throws IOException {
        Path drive = disk(c,id).toPath();
        File pkg = new File(root(c), id);
        Properties info = load(pkg);
        if (!Files.isDirectory(drive)) {
            Files.createDirectories(drive.getParent());
            Path stage = Files.createTempDirectory(drive.getParent(), ".mount-");
            try {
                Path seed = new File(pkg, "drive").toPath();
                try (java.util.stream.Stream<Path> paths = Files.walk(seed)) {
                    for (java.util.Iterator<Path> it = paths.iterator(); it.hasNext();) {
                        Path p = it.next();
                        Path dest = stage.resolve(seed.relativize(p));
                        if (Files.isDirectory(p)) Files.createDirectories(dest);
                        else Files.copy(p, dest);
                    }
                }
                Files.move(stage,drive,StandardCopyOption.ATOMIC_MOVE);
            } finally { if (Files.exists(stage)) removeTree(stage.toFile()); }
        }
        return "M:\\" + info.getProperty("entry").replace('/','\\');
    }
}
