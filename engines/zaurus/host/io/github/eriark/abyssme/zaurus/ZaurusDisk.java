// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zaurus;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;
import ru.playsoftware.j2meloader.catalog.ZaurusDiskBackup;
import ru.playsoftware.j2meloader.catalog.ZaurusMedia;

/** HDD1 seeds a new disk only. A disk, its ID and the checkpoint belong together. */
final class ZaurusDisk {
    private static final String NAND = "SL-C3000 NAND (SYSTC300.DBK)";
    private static final String HDD = "SL-C3000 HDD1 (.tar, .tar.gz or .tgz) with .sys/hdimage2.tgz and .sys/hdlist1.dat";
    private static final String DRIVE = "microdrive.img";
    private static final long RAW = 17301504L, DBK = 17317904L;

    private ZaurusDisk() {}

    private static boolean absent(File file) {
        return Files.notExists(file.toPath(), LinkOption.NOFOLLOW_LINKS);
    }

    private static boolean regular(File file) {
        return Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS);
    }

    static void directory(File dir) throws IOException {
        if (!absent(dir) && !Files.isDirectory(dir.toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid Zaurus storage folder");
    }

    static File nand(File system) { return new File(system, "nand.bin"); }

    static boolean nandImage(File file) throws IOException {
        if (!regular(file)) return false;
        if (file.length() == RAW) return true;
        if (file.length() != DBK) return false;
        try (DataInputStream in = new DataInputStream(Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS))) {
            byte[] header = new byte[12];
            in.readFully(header);
            if (!"[I]JFFS2TOP:".equals(new String(header, StandardCharsets.US_ASCII)))
                throw new IOException("Invalid SL-C3000 NAND header");
        }
        return true;
    }

    // Do not inspect the multi-gigabyte disk or expand the archive on the UI thread.
    static String missing(File system, File machine) throws IOException {
        directory(system.getParentFile());
        directory(system);
        directory(machine.getParentFile().getParentFile());
        directory(machine.getParentFile());
        directory(machine);
        boolean nand;
        try { nand = nandImage(nand(system)); }
        catch (IOException invalid) { nand = false; }
        if (!absent(new File(machine, DRIVE)) || !absent(new File(machine, ZaurusDiskBackup.PORTABLE)))
            return nand ? null : NAND;
        if (!absent(machine)) {
            String[] contents = machine.list();
            if (contents == null) throw new IOException("Cannot read the Zaurus machine folder");
            for (String name : contents) {
                if (name.equals(".nomedia") || name.startsWith(".disk-") && name.endsWith(".img")) continue;
                throw new IOException("The Zaurus session is missing its Microdrive. Restore this game's backup.");
            }
        }
        File seed = new File(system, "hdd1.tar");
        if (!regular(seed) || seed.length() == 0) return nand ? HDD : NAND + "\n" + HDD;
        return nand ? null : NAND;
    }

    private static void validate(File file) throws IOException {
        if (regular(file) && file.length() == ZaurusDiskBackup.SIZE) {
            try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
                input.seek(510);
                if (input.readUnsignedShort() == 0x55aa) return;
            }
        }
        throw new IOException("Invalid Zaurus Microdrive. Restore this game's backup.");
    }

    // A slow first launch and its replacement may both have passed preflight.
    // Always recheck the live disk while holding the preparation lock.
    static synchronized File open(File system, File game, File runner, File cache) throws IOException {
        File machine = new File(game.getParentFile(), "machine");
        String needed = missing(system, machine);
        if (needed != null) throw new IOException("Add the following Zaurus system files.\n" + needed);
        File drive = new File(machine, DRIVE);
        if (!absent(drive)) {
            validate(drive);
            return drive;
        }
        Files.createDirectories(machine.toPath());
        File backup = new File(machine, ZaurusDiskBackup.PORTABLE);
        boolean restoring = !absent(backup);
        File temp = File.createTempFile(".disk-", ".img", machine);
        try {
            if (restoring) {
                if (!regular(backup)) throw new IOException("Invalid Zaurus disk backup");
                ZaurusDiskBackup.decode(backup, temp);
            } else {
                build(runner, new File(system, "hdd1.tar"), game, cache, temp);
            }
            validate(temp);
            try (RandomAccessFile out = new RandomAccessFile(temp, "rw")) { out.getFD().sync(); }
            // Same directory, no REPLACE_EXISTING. Never replace a player's disk.
            Files.move(temp.toPath(), drive.toPath());
            if (restoring) Files.deleteIfExists(backup.toPath());
            return drive;
        } finally { Files.deleteIfExists(temp.toPath()); }
    }

    private static void build(File runner, File firmware, File game, File cache, File output) throws IOException {
        if (!regular(game)) throw new IOException("Missing Zaurus package");
        File archive = File.createTempFile("zaurus-", ".tgz", cache);
        try {
            List<String> args = ZaurusMedia.arguments(ZaurusMedia.launcher(new FileInputStream(game), null));
            ZaurusMedia.prepare(firmware, game, args, archive);
            Process process = new ProcessBuilder(runner.getPath(), "--prepare", archive.getPath(), output.getPath())
                    .redirectErrorStream(true).start();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String reason = "";
                for (String line; (line = in.readLine()) != null;) reason = line;
                if (process.waitFor() != 0) throw new IOException("Could not prepare Zaurus disk. " + reason);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IOException(ex);
            } finally { process.destroy(); }
        } finally { Files.deleteIfExists(archive.toPath()); }
    }
}
