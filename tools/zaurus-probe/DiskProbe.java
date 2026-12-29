// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zaurus;

import android.app.Activity;
import android.net.Uri;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.*;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.ZaurusDiskBackup;

/** Generated packages and storage. The test NAND is never executed. */
public final class DiskProbe {
    private static final Activity host = new Activity();
    private static final ZaurusLibrary library = new ZaurusLibrary();
    private static File game, system, cache, runner;
    private static final long TAIL = ZaurusDiskBackup.SIZE - 1;
    private interface Action { void run() throws IOException; }

    private static void reject(Action action) throws IOException {
        try { action.run(); throw new AssertionError("Expected rejection"); }
        catch (IOException expected) { /* rejected */ }
    }

    private static void importSystem(Path image) throws IOException {
        library.installSystemFile(host, Uri.fromFile(image.toFile()), null);
    }

    private static void nand(Path file, long length, boolean valid) throws IOException {
        try (RandomAccessFile out = new RandomAccessFile(file.toFile(), "rw")) {
            out.setLength(0);
            out.setLength(length);
            if (valid) out.writeBytes("[I]JFFS2TOP:");
        }
    }

    private static File open() throws IOException { return ZaurusDisk.open(system, game, runner, cache); }

    private static void compact(Path backup, boolean valid) throws IOException {
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(backup))) {
            out.writeInt(0x5a4d4431);
            out.writeLong(0);
            byte[] sector = new byte[65536];
            if (valid) { sector[510] = 0x55; sector[511] = (byte) 0xaa; }
            sector[151] = 42;
            out.write(sector);
            out.writeLong(-1);
        }
    }

    public static void main(String[] args) throws Exception {
        Path work = Path.of(args[0]);
        cache = work.toFile();
        host.root = work.resolve("lib").toFile();
        system = ZaurusLibrary.system(host);
        runner = work.resolve("runner").toFile();
        File ipk = work.resolve("probe.ipk").toFile();
        Item item = args[1].equals("import") ? ExternalLibrary.packageProvider(78).install(host, Uri.fromFile(ipk))
                : (Item) ExternalLibrary.readPlatform(host, 78).get(0);
        assert item.platformId() == 78 && "Card probe".equals(item.getTitle());
        game = library.installed(host, item.getPath().substring("zaurus/".length()));
        assert game.isFile();
        Path folder = game.getParentFile().toPath().resolve("machine");
        Path drive = folder.resolve("microdrive.img"), backup = folder.resolve(ZaurusDiskBackup.PORTABLE);
        Path seed = system.toPath().resolve("hdd1.tar"), rom = ZaurusDisk.nand(system).toPath();
        if (args[1].equals("import")) {
            String both = item.missingSystemFile(host);
            assert both.contains("NAND") && both.contains("HDD1");
            item.launch(host, false);
            assert host.starts == 0 && !system.exists() && Files.notExists(folder);
            item.launch(host, true);
            assert host.starts == 1;
            Path dbk = work.resolve("SYSTC300.DBK");
            nand(dbk, 17317904L, false);
            reject(() -> importSystem(dbk));
            nand(dbk, 17317904L, true);
            importSystem(dbk);
            String need = item.missingSystemFile(host);
            assert need.contains("HDD1") && !need.contains("NAND");
            reject(DiskProbe::open);
            reject(() -> importSystem(ipk.toPath()));
            assert Files.notExists(seed) && Files.notExists(folder);
            importSystem(work.resolve("hdd1.tgz"));
            assert item.missingSystemFile(host) == null;
            item.launch(host, false);
            assert host.starts == 2;
            // Model a replacement launch during first preparation. Build only once.
            ExecutorService first = Executors.newSingleThreadExecutor();
            try {
                Future<File> other = first.submit(DiskProbe::open);
                assert open().toPath().equals(drive) && other.get().toPath().equals(drive);
            } finally { first.shutdownNow(); }
            try (RandomAccessFile disk = new RandomAccessFile(drive.toFile(), "rw")) {
                assert disk.length() == TAIL + 1;
                disk.seek(510);
                assert disk.readUnsignedShort() == 0x55aa;
                disk.seek(205632L * 512 + 1080);
                assert disk.readUnsignedShort() == 0x53ef;
                disk.seek(TAIL);
                disk.writeByte(73);
            }
            Files.delete(seed);
            System.out.println("PASS Play setup, bad imports, generated IPK + HDD1, concurrent launch and real disk builder");
        } else if (args[1].equals("cold")) {
            assert item.getPlayCount() == 1 && item.missingSystemFile(host) == null;
            assert item.getId() == library.install(host, Uri.fromFile(ipk)).getId();
            assert Files.notExists(seed);
            item.launch(host, false);
            assert host.starts == 1;
            try (RandomAccessFile disk = new RandomAccessFile(open(), "r")) {
                disk.seek(TAIL);
                assert disk.read() == 73;
            }
            Files.delete(rom);
            String needed = item.missingSystemFile(host);
            assert needed.contains("NAND") && !needed.contains("HDD1");
            item.launch(host, false);
            assert host.starts == 1;
            reject(DiskProbe::open);
            nand(rom, 17317904L, false);
            assert item.missingSystemFile(host).contains("NAND");
            nand(rom, 17301504L, false);
            assert open().length() == TAIL + 1;
            System.out.println("PASS fresh JVM, reimport, Play without HDD1, persistent game marker, NAND required");
        } else {
            assert item.getPlayCount() == 2;
            Files.delete(drive);
            Path checkpoint = Files.writeString(folder.resolve("machine.frond"), "session");
            importSystem(work.resolve("hdd1.tgz"));
            reject(DiskProbe::open);
            assert Files.notExists(drive) && Files.readString(checkpoint).equals("session");
            Files.createSymbolicLink(drive, work.resolve("absent"));
            reject(DiskProbe::open);
            assert Files.isSymbolicLink(drive);
            Files.delete(drive);
            Files.writeString(drive, "damaged");
            reject(DiskProbe::open);
            assert Files.readString(drive).equals("damaged");
            Files.delete(drive);
            Files.delete(seed);
            compact(backup, false);
            byte[] before = Files.readAllBytes(backup);
            reject(DiskProbe::open);
            assert Files.notExists(drive) && Arrays.equals(before, Files.readAllBytes(backup));
            compact(backup, true);
            assert item.missingSystemFile(host) == null;
            try (RandomAccessFile restored = new RandomAccessFile(open(), "r")) {
                assert restored.length() == TAIL + 1;
                restored.seek(151);
                assert restored.read() == 42;
            }
            assert Files.notExists(backup) && Files.readString(checkpoint).equals("session");
            assert open().toPath().equals(drive);
            assert folder.toFile().list().length == 2;
            System.out.println("PASS orphan, dangling link, damaged disk, malformed and valid extents, checkpoint retention");
        }
    }
}
