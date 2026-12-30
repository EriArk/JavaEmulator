// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.nokiageos.bridge.BuildConfig;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.file.StandardCopyOption.*;

final class GeosDisk {
    private static final long OFFSET = 63 * 512;
    private static final long CAPACITY = 32L << 20;
    private static final String BASE = BuildConfig.PORTABLE ? "portable.zip" : "base.img";
    private static final String LEGACY_IMAGE = "phone.img";
    private static final String IMAGE = BuildConfig.PORTABLE ? "portable.img" : LEGACY_IMAGE;
    private GeosDisk() {}

    private static File systemFile(Context c) throws IOException {
        File base = new File(GeosLibrary.system(c), BASE);
        if (!Files.notExists(base.toPath(), LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(base.toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid Communicator system path: " + BASE);
        return base;
    }

    private static boolean hasBaseSize(File base) {
        // The private boot template expands to exactly 32 MiB. The standalone snapshot is a ZIP.
        return BuildConfig.PORTABLE ? base.length() > 0 : base.length() == CAPACITY;
    }

    private static boolean hasDisk(File target) {
        // A ZIP can only supply a new disk. Never reset a save, even if it is damaged.
        return !Files.notExists(target.toPath(), LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean hasLegacyDisk(File saves) {
        // Check only the directory entry. The private disk belongs to a different engine.
        return BuildConfig.PORTABLE && hasDisk(new File(saves, LEGACY_IMAGE));
    }

    static boolean needsSystem(Context c, File saves) throws IOException {
        if (hasDisk(new File(saves, IMAGE)) || hasLegacyDisk(saves))
            return false;
        File base = systemFile(c);
        return !hasBaseSize(base) || (BuildConfig.PORTABLE && !GeosPortable.hasSystem(base));
    }

    static String[] components(String fsd) {
        return new String[] {"NET.INI", "LOADER.EXE", "SYSTEM/GEOS.GEO", "SYSTEM/FOAM.GEO",
            "SYSTEM/FS/" + fsd, "SYSTEM/KBD/RDKBD.GEO", "SYSTEM/VIDEO/VGA.GEO"};
    }

    static void install(Context context, Uri source) throws IOException {
        File prior = systemFile(context);
        File system = prior.getParentFile();
        Files.createDirectories(system.toPath());
        Path stage = Files.createTempDirectory(system.toPath(), ".install-");
        try {
            File archive = stage.resolve("source.zip").toFile();
            try (InputStream in = context.getContentResolver().openInputStream(source)) {
                if (in == null)
                    throw new IOException("Cannot read SDK ZIP");
                GeosLibrary.extract(in, archive, 256L << 20);
            }
            File root = stage.resolve("disk").toFile();
            File phone = new File(root, "PHONE");
            try (ZipFile zip = new ZipFile(archive, GeosLibrary.DOS)) {
                if (BuildConfig.PORTABLE && zip.size() > 16384)
                    throw new IOException("Too many Communicator system entries");
                String prefix = null;
                Map<String, ZipEntry> files = new LinkedHashMap<>();
                for (ZipEntry e : Collections.list(zip.entries())) {
                    if (e.isDirectory())
                        continue;
                    String name = GeosLibrary.path(e.getName());
                    if (files.put(name, e) != null && BuildConfig.PORTABLE)
                        throw new IOException("Duplicate Communicator system filename");
                    if (name.equals("NET.INI") || name.endsWith("/NET.INI")) {
                        String parent = name.substring(0, name.length() - 7);
                        if (prefix != null)
                            throw new IOException("Choose a ZIP containing one Nokia SDK target");
                        prefix = parent;
                    }
                }
                if (prefix == null)
                    throw new IOException("Missing NET.INI in the Nokia SDK target");
                long size = 0;
                for (Map.Entry<String, ZipEntry> item : files.entrySet()) {
                    if (!item.getKey().startsWith(prefix))
                        continue;
                    String name = item.getKey().substring(prefix.length());
                    boolean dos = BuildConfig.PORTABLE && GeosPortable.dosFile(name);
                    if (!(dos || name.equals("LOADER.EXE") || name.equals("NET.INI") || name.equals("GEOS.STR")
                            || name.startsWith("SYSTEM/") || name.startsWith("WORLD/")
                            || name.startsWith("DOCUMENT/") || name.startsWith("PRIVDATA/")
                            || name.startsWith("USERDATA/")))
                        continue;
                    ZipEntry e = item.getValue();
                    if (BuildConfig.PORTABLE && name.split("/").length > 16)
                        throw new IOException("Communicator directory is too deep");
                    if (e.getSize() < 0 || (size += e.getSize()) > CAPACITY)
                        throw new IOException("Target exceeds guest disk capacity");
                    try (InputStream in = zip.getInputStream(e)) {
                        File dest = dos ? new File(root, name.substring(4)) : new File(phone, name);
                        GeosLibrary.extract(in, dest, e.getSize());
                    }
                }
            }
            // The 9110 target can reuse the DOS drivers from a previously installed 9000i.
            String fsd = BuildConfig.PORTABLE ? GeosPortable.fileSystem(root, prior) : "MS4.GEO";
            for (String driver :
                new String[] {"SYSTEM/FS/" + fsd, "SYSTEM/KBD/RDKBD.GEO", "SYSTEM/VIDEO/VGA.GEO"}) {
                File to = new File(phone, driver);
                if (!to.isFile() && prior.isFile()) {
                    Files.createDirectories(to.getParentFile().toPath());
                    if (BuildConfig.PORTABLE)
                        GeosPortable.driver(prior, driver, to);
                    else
                        copy(context, prior, "::/PHONE/" + driver, to.getPath());
                }
            }
            for (String file : components(fsd))
                if (!new File(phone, file).isFile() || new File(phone, file).length() == 0)
                    throw new IOException("Missing Nokia SDK component: " + file);
            File ini = new File(phone, "NET.INI");
            if (BuildConfig.PORTABLE && ini.length() > 1048576)
                throw new IOException("Oversized Communicator NET.INI");
            String config = new String(Files.readAllBytes(ini.toPath()), GeosLibrary.DOS)
                                .replaceAll("(?im)^primaryFSD[ \\t]*=[^\\r\\n]*", "primaryFSD = " + fsd.toLowerCase(Locale.ROOT))
                                .replaceAll("(?im)^driver[ \\t]*=[ \\t]*gdikbd\\.geo", "driver = rdkbd.geo")
                                .replaceAll("(?im)^device[ \\t]*=[ \\t]*GDI Keyboard",
                                    "device = Responder Demo Keyboard Driver")
                                .replaceAll("(?im)^driver[ \\t]*=[ \\t]*simp4bit\\.geo", "driver = vga.geo")
                                .replaceAll("(?im)^device[ \\t]*=[ \\t]*Simple 4-Bit Greyscale Driver",
                                    "device = VGA: 640x480 8-level grayscale");
            if (!config.toLowerCase(Locale.ROOT).contains("rudy.geo"))
                throw new IOException("Choose a Nokia Communicator GEOS target");
            Files.write(ini.toPath(), config.getBytes(GeosLibrary.DOS));
            Files.write(new File(phone, "GEOS.INI").toPath(),
                "[paths]\r\nini = net.ini\r\n".getBytes(GeosLibrary.DOS));
            for (String folder : new String[] {"PRIVDATA", "USERDATA/HELP", "DOCUMENT", "WORLD/EXTRAPPS"})
                Files.createDirectories(new File(phone, folder).toPath());
            if (BuildConfig.PORTABLE) {
                GeosPortable.install(context, root, prior);
                return;
            }
            File disk = stage.resolve(BASE).toFile();
            try (InputStream in = new GZIPInputStream(context.getAssets().open("nokiageos/boot.fdpack"))) {
                Files.copy(in, disk.toPath());
            }
            copy(context, disk, "-s", phone.getPath(), "::/");
            if (disk.length() != CAPACITY)
                throw new IOException("Invalid Communicator base disk size");
            Files.move(disk.toPath(), prior.toPath(), ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            delete(stage.toFile());
        }
    }
    static synchronized File open(Context c, File card, File saves, String title) throws IOException {
        File target = new File(saves, IMAGE);
        if (Files.isSymbolicLink(saves.toPath()))
            throw new IOException("Invalid Communicator save directory");
        if (hasDisk(target)) {
            boolean regular = Files.isRegularFile(target.toPath(), LinkOption.NOFOLLOW_LINKS);
            if (BuildConfig.PORTABLE) {
                try {
                    if (!regular)
                        throw new IOException("Expected a regular file");
                    GeosFat16.externalDos(target);
                } catch (IOException invalid) {
                    throw new IOException("Cannot open portable.img. Keep this game's files and restore a portable "
                        + "backup in a separate library."
                        + (hasLegacyDisk(saves) ? " Use the original private build for phone.img." : ""), invalid);
                }
            } else if (!regular || target.length() != CAPACITY) {
                throw new IOException("Invalid Communicator disk. Restore this game's backup.");
            }
            return target;
        }
        if (hasLegacyDisk(saves))
            throw new IOException("This build cannot use this game's phone.img. Back up the nokiageos folder. "
                + "Use the original private build to resume or start fresh in a separate library.");
        File base = systemFile(c);
        if (!hasBaseSize(base))
            throw new IOException("Install the Nokia SDK target from the platform menu first");
        Files.createDirectories(saves.toPath());
        if (BuildConfig.PORTABLE)
            return GeosPortable.create(c, card, target, base, title);
        Path staging = Files.createTempDirectory(saves.toPath(), ".phone-");
        try {
            File disk = staging.resolve(IMAGE).toFile();
            Files.copy(base.toPath(), disk.toPath());
            File[] dirs = new File(card, "payload").listFiles();
            if (dirs == null || dirs.length == 0)
                throw new IOException("Missing installed GEOS package files");
            for (File dir : dirs)
                copy(c, disk, "-s", "-o", dir.getPath(), "::/PHONE/");
            File ini = staging.resolve("NET.INI").toFile();
            copy(c, disk, "::/PHONE/NET.INI", ini.getPath());
            if (launcher(ini, title))
                copy(c, disk, "-o", ini.getPath(), "::/PHONE/NET.INI");
            Files.move(disk.toPath(), target.toPath());
            return target;
        } finally {
            delete(staging.toFile());
        }
    }
    static boolean launcher(File ini, String title) throws IOException {
        // GEOS looks up the long geode name, independent of its DOS filename.
        if (title == null || title.isEmpty() || title.matches("(?s).*[\\p{Cntrl}{}\\\\/].*"))
            return false;
        String app = java.util.regex.Matcher.quoteReplacement("EXTRAPPS\\" + title);
        String config = new String(Files.readAllBytes(ini.toPath()), GeosLibrary.DOS)
            .replaceAll("(?im)^defaultLauncher[ \\t]*=[^\\r\\n]*", "defaultLauncher = " + app)
            .replaceAll("(?im)^app0[ \\t]*=[^\\r\\n]*", "app0 = " + app);
        Files.write(ini.toPath(), config.getBytes(GeosLibrary.DOS));
        return true;
    }
    private static void copy(Context c, File disk, String... args) throws IOException {
        List<String> command = new ArrayList<>(
            Arrays.asList(new File(c.getApplicationInfo().nativeLibraryDir, "libgeomtools.so").getPath(),
                "-c", "mcopy", "-i", disk.getAbsolutePath() + "@@" + OFFSET));
        command.addAll(Arrays.asList(args));
        Process child = new ProcessBuilder(command).redirectErrorStream(true).start();
        child.getOutputStream().close();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(child.getInputStream()))) {
            String first = reader.readLine();
            while (reader.readLine() != null) {
            }
            if (child.waitFor() != 0)
                throw new IOException(first == null ? "Could not copy phone files" : first);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } finally {
            child.destroy();
        }
    }
    static void delete(File f) {
        File[] kids = Files.isSymbolicLink(f.toPath()) ? null : f.listFiles();
        if (kids != null)
            for (File k : kids)
                delete(k);
        f.delete();
    }
}
