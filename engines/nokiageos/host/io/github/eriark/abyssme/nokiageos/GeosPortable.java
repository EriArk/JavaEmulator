// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.file.StandardCopyOption.*;

final class GeosPortable {
    private static final String[] DOS_FILES = {"KERNEL.SYS", "COMMAND.COM", "HIMEMX.EXE"};
    private static final long CAPACITY = 32L << 20;

    private GeosPortable() {}

    static boolean dosFile(String path) {
        for (String name : DOS_FILES)
            if (path.equals("DOS/" + name))
                return true;
        return false;
    }

    // Look up the entries written by archive(). Never unpack a target on the Play path.
    static boolean hasSystem(File snapshot) {
        try (ZipFile zip = new ZipFile(snapshot)) {
            checkSystem(zip);
            return true;
        } catch (IOException | IllegalArgumentException invalid) {
            return false;
        }
    }

    private static void checkSystem(ZipFile zip) throws IOException {
        if (zip.size() > 16384)
            throw new IOException("Too many Communicator system entries");
        boolean external = false;
        for (String name : DOS_FILES)
            external |= zip.getEntry(name) != null;
        if (external)
            for (String name : DOS_FILES)
                require(zip, name, name.equals("KERNEL.SYS") ? 256 * 1024 : CAPACITY);
        ZipEntry os2 = zip.getEntry("PHONE/SYSTEM/FS/OS2.GEO");
        String fsd = !external && os2 != null && os2.getSize() > 0 ? "OS2.GEO" : "MS4.GEO";
        for (String name : GeosDisk.components(fsd))
            require(zip, "PHONE/" + name, name.equals("NET.INI") ? 1048576 : CAPACITY);
        require(zip, "PHONE/GEOS.INI", CAPACITY);
    }

    private static void require(ZipFile zip, String name, long limit) throws IOException {
        ZipEntry file = zip.getEntry(name);
        if (file == null || file.isDirectory() || file.getSize() <= 0 || file.getSize() > limit)
            throw new IOException("Missing or invalid Communicator component: " + name);
    }

    static String fileSystem(File root, File prior) throws IOException {
        if (new File(root, "KERNEL.SYS").isFile())
            return "MS4.GEO";
        if (new File(root, "PHONE/SYSTEM/FS/OS2.GEO").isFile())
            return "OS2.GEO";
        if (!new File(root, "PHONE/SYSTEM/FS/MS4.GEO").isFile() && prior.isFile()) {
            try (ZipFile zip = new ZipFile(prior)) {
                if (zip.getEntry("PHONE/SYSTEM/FS/OS2.GEO") != null)
                    return "OS2.GEO";
            }
        }
        return "MS4.GEO";
    }

    static void driver(File snapshot, String path, File output) throws IOException {
        try (ZipFile zip = new ZipFile(snapshot)) {
            ZipEntry entry = zip.getEntry("PHONE/" + path);
            if (entry != null) {
                try (InputStream in = zip.getInputStream(entry)) {
                    GeosLibrary.extract(in, output, CAPACITY);
                }
            }
        }
    }

    private static byte[] prepareDos(Context context, File root) throws IOException {
        int count = 0;
        for (String name : DOS_FILES)
            if (new File(root, name).exists())
                count++;
        if (count == 0)
            return null;
        for (String name : DOS_FILES) {
            File file = new File(root, name);
            if (!file.isFile() || file.length() == 0)
                throw new IOException("Missing FreeDOS file DOS/" + name);
        }
        String config = "FILES=80\r\nBUFFERS=20\r\nDEVICE=HIMEMX.EXE\r\nDOS=HIGH\r\n"
            + "SHELL=COMMAND.COM /P=FDAUTO.BAT\r\n";
        String auto = "@echo off\r\ncd \\PHONE\r\nLOADER.EXE\r\n";
        Files.write(new File(root, "FDCONFIG.SYS").toPath(), config.getBytes(StandardCharsets.US_ASCII));
        Files.write(new File(root, "FDAUTO.BAT").toPath(), auto.getBytes(StandardCharsets.US_ASCII));
        try (DataInputStream in = new DataInputStream(context.getAssets().open("nokiageos/boot16.bin"))) {
            byte[] code = new byte[108];
            in.readFully(code);
            if (in.read() != -1)
                throw new IOException("Unexpected Communicator boot code");
            return code;
        }
    }

    static void install(Context c, File root, File snapshot) throws IOException {
        // Validate geometry, filenames and capacity before changing the installed system.
        File stage = root.getParentFile();
        GeosFat16.create(root, new File(stage, "check.img"), prepareDos(c, root));
        Path updated = new File(stage, "portable.zip").toPath();
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(updated)))) {
            zip.setLevel(0);
            archive(root, "", zip);
        }
        try (ZipFile zip = new ZipFile(updated.toFile())) {
            checkSystem(zip);
        }
        Files.move(updated, snapshot.toPath(), ATOMIC_MOVE, REPLACE_EXISTING);
    }

    private static void archive(File dir, String prefix, ZipOutputStream zip) throws IOException {
        File[] entries = dir.listFiles();
        if (entries == null)
            throw new IOException("Unreadable Communicator folder");
        Arrays.sort(entries);
        for (File file : entries) {
            String name = prefix + file.getName();
            if (file.isDirectory()) {
                archive(file, name + "/", zip);
            } else if (name.startsWith("PHONE/") || dosFile("DOS/" + name)) {
                ZipEntry entry = new ZipEntry(name);
                entry.setTime(946684800000L);
                zip.putNextEntry(entry);
                Files.copy(file.toPath(), zip);
                zip.closeEntry();
            }
        }
    }

    private static void restore(File snapshot, File root) throws IOException {
        long remaining = CAPACITY;
        try (ZipFile zip = new ZipFile(snapshot)) {
            checkSystem(zip);
            for (Enumeration<? extends ZipEntry> all = zip.entries(); all.hasMoreElements();) {
                ZipEntry entry = all.nextElement();
                String name = GeosLibrary.path(entry.getName());
                if (!(name.startsWith("PHONE/") || dosFile("DOS/" + name))
                        || entry.getSize() < 0 || entry.getSize() > remaining || name.split("/").length > 17)
                    throw new IOException("Invalid Communicator system archive");
                remaining -= entry.getSize();
                try (InputStream in = zip.getInputStream(entry)) {
                    GeosLibrary.extract(in, new File(root, name), entry.getSize());
                }
            }
        }
        for (String folder : new String[] {"PRIVDATA", "USERDATA/HELP", "DOCUMENT", "WORLD/EXTRAPPS"})
            Files.createDirectories(new File(root, "PHONE/" + folder).toPath());
    }

    private static void merge(File from, File to, int depth) throws IOException {
        if (Files.isSymbolicLink(from.toPath()))
            throw new IOException("Unexpected link in GEOS package");
        File[] entries = from.listFiles();
        if (depth > 16 || entries == null || (depth == 0 && entries.length == 0))
            throw new IOException("Missing or invalid installed GEOS package files");
        Files.createDirectories(to.toPath());
        for (File entry : entries) {
            File dest = new File(to, GeosLibrary.path(entry.getName()));
            if (Files.isSymbolicLink(entry.toPath()))
                throw new IOException("Unexpected link in GEOS package");
            if (entry.isDirectory())
                merge(entry, dest, depth + 1);
            else if (entry.isFile() && entry.length() <= CAPACITY && !dest.isDirectory())
                Files.copy(entry.toPath(), dest.toPath(), REPLACE_EXISTING);
            else
                throw new IOException("Invalid installed GEOS package file");
        }
    }

    static File create(Context c, File card, File target, File snapshot, String title) throws IOException {
        File stage = Files.createTempDirectory(target.getParentFile().toPath(), ".portable-").toFile();
        try {
            File root = new File(stage, "disk");
            restore(snapshot, root);
            File phone = new File(root, "PHONE");
            merge(new File(card, "payload"), phone, 0);
            File ini = new File(phone, "NET.INI");
            if (ini.length() > 1048576 || !GeosDisk.launcher(ini, title))
                throw new IOException("Invalid Communicator launcher");
            File image = new File(stage, target.getName());
            GeosFat16.create(root, image, prepareDos(c, root));
            Files.move(image.toPath(), target.toPath());
            return target;
        } finally {
            GeosDisk.delete(stage);
        }
    }

    static String configuration(File disk) throws IOException {
        String image = " portable.img -t hdd -size " + GeosFat16.GEOMETRY;
        String start = GeosFat16.externalDos(disk)
            ? "imgmount 2" + image + " -fs none\nboot -l c\n"
            : "imgmount c" + image + " -fs fat\nconfig -securemode\nc:\ncd \\PHONE\nLOADER.EXE\nexit\n";
        return "[cpu]\ncore=normal\ncycles=10000\n[sblaster]\nsbtype=none\n"
            + "[midi]\nmpu401=none\nmididevice=none\n[dos]\nkeyboardlayout=none\nxms=true\n"
            + "[autoexec]\n@echo off\n" + start;
    }
}
