// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.net.Uri;
import androidx.fragment.app.*;
import androidx.lifecycle.MutableLiveData;
import io.github.eriark.abyssme.nokiageos.bridge.BuildConfig;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;
import ru.playsoftware.j2meloader.applist.SetupDialog;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.ExtractedBackup;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public final class GeosSetupProbe {
    private static final boolean PORTABLE = BuildConfig.PORTABLE;
    private static final String IMAGE = PORTABLE ? "portable.img" : "phone.img";
    private static final String BASE = PORTABLE ? "portable.zip" : "base.img";
    private static final FragmentActivity host = new FragmentActivity();
    private static final FragmentManager dialogs = host.getSupportFragmentManager();

    private static void add(ZipOutputStream zip, String name, String value) throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(946684800000L);
        zip.putNextEntry(entry);
        zip.write(value.getBytes(GeosLibrary.DOS));
        zip.closeEntry();
    }

    private static Uri target(String name, String fsd, int dos) throws IOException {
        File input = new File(name + ".zip");
        String prefix = "target/server/";
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(input))) {
            add(out, prefix + "net.ini", "ui = rudy.geo\r\nprimaryFSD = other.geo\r\napp0 = home\r\n");
            add(out, prefix + "loader.exe", name);
            add(out, prefix + "system/geos.geo", "system");
            add(out, prefix + "system/foam.geo", "phone");
            if (fsd != null) {
                add(out, prefix + "system/fs/" + fsd + ".geo", fsd);
                add(out, prefix + "system/kbd/rdkbd.geo", "keyboard");
                add(out, prefix + "system/video/vga.geo", "video");
            }
            String[] files = {"kernel.sys", "command.com", "himemx.exe"};
            for (int i = 0; i < dos; i++)
                add(out, prefix + "dos/" + files[i], "generated");
        }
        return Uri.fromFile(input);
    }

    private static Uri game(String title) throws IOException {
        byte[] header = new byte[0x138];
        System.arraycopy(new byte[]{(byte)0xc7, 'E', (byte)0xc1, 'S'}, 0, header, 0, 4);
        System.arraycopy(title.getBytes(GeosLibrary.DOS), 0, header, 4, title.length());
        System.arraycopy("app".getBytes(GeosLibrary.DOS), 0, header, 0x134, 3);
        return Uri.fromFile(Files.write(Path.of(title + ".geo"), header).toFile());
    }

    private static void fixtures() throws IOException {
        Path assets = Files.createDirectories(Path.of("assets/nokiageos"));
        Files.write(assets.resolve("boot16.bin"), new byte[108]);
        Files.writeString(Path.of("diagnostic.exe"), "Generated loader placeholder");
        if (PORTABLE) return;
        try (GZIPOutputStream out = new GZIPOutputStream(Files.newOutputStream(assets.resolve("boot.fdpack")))) {
            byte[] block = new byte[64 * 1024];
            for (int n = 0; n < 512; n++) out.write(block);
        }
        Path tool = Files.createDirectories(Path.of("bin")).resolve("libgeomtools.so");
        Files.writeString(tool, "#!/bin/sh\nexec \"$JAVA_HOME/bin/java\" -ea -Xmx24m -cp ../classes "
            + GeosSetupProbe.class.getName() + " \"$@\"\n");
        if (!tool.toFile().setExecutable(true, true)) throw new IOException("Cannot launch the Java copy double");
    }

    // The private caller passes mcopy arguments. Store generated files in a small map, without FAT or DOS.
    private static void copyDouble(String[] args) throws IOException {
        assert args[1].equals("mcopy") && args[2].equals("-i") && args[3].endsWith("@@32256");
        String source = args[args.length - 2], dest = args[args.length - 1];
        try (RandomAccessFile disk = new RandomAccessFile(args[3].split("@@")[0], "rw")) {
            assert disk.length() == (32L << 20);
            Map<String,byte[]> files = new TreeMap<>();
            int count = disk.readInt();
            for (int i = 0; i < count; i++) {
                String path = disk.readUTF();
                byte[] bytes = new byte[disk.readInt()];
                disk.readFully(bytes);
                files.put(path, bytes);
            }
            if (source.startsWith("::/")) {
                Files.write(Path.of(dest), Objects.requireNonNull(files.get(source)));
                return;
            }
            Path path = Path.of(source);
            if (Files.isDirectory(path)) {
                try (java.util.stream.Stream<Path> tree = Files.walk(path)) {
                    for (Path file : (Iterable<Path>) tree.filter(Files::isRegularFile)::iterator)
                        files.put(dest + path.getParent().relativize(file), Files.readAllBytes(file));
                }
            } else files.put(dest, Files.readAllBytes(path));
            disk.seek(0);
            disk.writeInt(files.size());
            for (Map.Entry<String,byte[]> item : files.entrySet()) {
                disk.writeUTF(item.getKey());
                disk.writeInt(item.getValue().length);
                disk.write(item.getValue());
            }
        }
    }

    private static void pick(Uri input) throws Exception {
        DialogFragment dialog = dialogs.current;
        dialog.picked = input;
        GameMenuDialog menu = (GameMenuDialog) dialog.requireDialog();
        menu.install.run();
        // Dispatch until the real dialog either offers another file or resumes the card.
        while (dialogs.current == dialog && menu.install == null) {
            Runnable event = MutableLiveData.events.poll(60, TimeUnit.SECONDS);
            if (event == null) throw new AssertionError("No setup result");
            event.run();
        }
    }

    private static Item read(String id) throws IOException {
        for (var item : ExternalLibrary.read(host))
            if (item.getPath().equals("nokiageos/" + id)) {
                assert id.equals(item.getSourceHash());
                return (Item)item;
            }
        throw new AssertionError("Missing managed card " + id);
    }

    private static File open(GeosLibrary lib, String id) throws IOException {
        File card = lib.card(host, id);
        return GeosDisk.open(host, card, GeosLibrary.saves(host, id), lib.metadata(card).getProperty("guestTitle"));
    }

    private interface Action { void run() throws IOException; }
    private static String reject(Action action) throws IOException {
        try {
            action.run();
            throw new AssertionError("Unexpected success");
        } catch (IOException expected) {
            assert expected.getMessage() != null;
            return expected.getMessage();
        }
    }

    private static void play(GeosLibrary lib, Item card, String id, Path base, Path disk) throws Exception {
        assert card.platformId() == 62 && card.missingSystemFile(host).contains("SDK target");
        assert Files.notExists(base.getParent()) && Files.notExists(disk.getParent());
        reject(() -> GeosLibrary.saves(host, "../elsewhere"));
        Files.createDirectories(base.getParent());
        Files.createDirectories(disk.getParent());
        Path other = disk.resolveSibling(PORTABLE ? "phone.img" : "portable.img");
        Files.writeString(other, "other save");
        if (PORTABLE) {
            assert card.missingSystemFile(host) == null;
            assert reject(() -> open(lib, id)).contains("phone.img");
            assert Files.notExists(disk);
            other = Files.move(other, Path.of("held-phone.img").toAbsolutePath());
        }
        Files.writeString(base.resolveSibling(PORTABLE ? "base.img" : "portable.zip"), "other target");
        Files.createDirectory(base);
        assert card.missingSystemFile(host) == null;
        reject(() -> open(lib, id));
        reject(() -> lib.installSystemFile(host, target("conflict", "ms4", 0), null));
        Files.delete(base);
        Files.createSymbolicLink(base, other);
        assert card.missingSystemFile(host) == null;
        reject(() -> open(lib, id));
        reject(() -> lib.installSystemFile(host, target("conflict", "ms4", 0), null));
        assert Files.isSymbolicLink(base) && Files.readString(other).equals("other save");
        Files.delete(base);
        Files.createFile(base);
        assert card.missingSystemFile(host) != null;
        if (PORTABLE) {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(base))) {
                add(zip, "PHONE/NET.INI", "app0 = home");
            }
        } else {
            try (RandomAccessFile file = new RandomAccessFile(base.toFile(), "rw")) {
                file.setLength((32L << 20) - 1);
            }
        }
        assert card.missingSystemFile(host) != null;
        reject(() -> open(lib, id));
        assert Files.notExists(disk);
        Files.delete(base);
        card.launch(host, true);
        assert host.starts == 1 && dialogs.current == null;
        try { card.launchTrial(host); throw new AssertionError(); }
        catch (IllegalStateException expected) { assert host.starts == 1; }
        card.launch(host, false);
        assert dialogs.current instanceof SetupDialog && host.starts == 1;
        assert dialogs.current.requireArguments().getString("missing").contains("LOADER.EXE");
        assert dialogs.current.requireArguments().getInt("shelf") == 62;
        pick(target("missing-drivers", null, 0));
        assert dialogs.current != null && read(id).getPlayCount() == 0 && Files.notExists(base);
        Files.writeString(base, "incomplete");
        assert card.missingSystemFile(host) != null;
        pick(target("first", PORTABLE ? "os2" : "ms4", 0));
        assert dialogs.current == null && host.starts == 2 && read(id).getPlayCount() == 1;
        assert card.missingSystemFile(host) == null && Files.notExists(disk);
        assert open(lib, id).toPath().equals(disk);
        if (PORTABLE) {
            assert !GeosFat16.externalDos(disk.toFile());
            other = Files.move(other, disk.resolveSibling("phone.img"));
        }
        assert Files.readString(other).equals("other save");
        System.out.println("Play, retry after missing drivers, same-card resume, settings, trial gate and creation passed");
    }

    private static String hash(Path file) throws IOException {
        CRC32 crc = new CRC32();
        try (InputStream in = new CheckedInputStream(Files.newInputStream(file), crc)) {
            return in.transferTo(OutputStream.nullOutputStream()) + "-" + crc.getValue();
        }
    }

    private static void replace(GeosLibrary lib, String id, Path base, Path disk) throws IOException {
        String progress = hash(disk);
        String original = hash(base);
        Item next = lib.install(host, game("Comet"));
        lib.installSystemFile(host, target("replacement", null, 0), null);
        assert !hash(base).equals(original) && next.missingSystemFile(host) == null;
        String replaced = hash(base);
        reject(() -> lib.installSystemFile(host, game("Wrong"), null));
        if (PORTABLE) {
            reject(() -> lib.installSystemFile(host, target("partial", "ms4", 2), null));
            reject(() -> lib.installSystemFile(host, target("wrong-fs", "os2", 3), null));
            assert hash(base).equals(replaced);
            lib.installSystemFile(host, target("internal-ms4", "ms4", 0), null);
            assert next.missingSystemFile(host) == null;
            lib.installSystemFile(host, target("external", null, 3), null);
            assert next.missingSystemFile(host) == null;
            File fresh = open(lib, next.getSourceHash());
            assert GeosFat16.externalDos(fresh) && !GeosFat16.externalDos(disk.toFile());
            Files.delete(fresh.toPath());
            lib.installSystemFile(host, target("internal-again", null, 0), null);
            try (ZipFile zip = new ZipFile(base.toFile())) {
                assert zip.getEntry("KERNEL.SYS") == null && zip.getEntry("PHONE/SYSTEM/FS/MS4.GEO") != null;
            }
        } else assert hash(base).equals(replaced);
        assert lib.install(host, game("Orbit")).getSourceHash().equals(id);
        assert open(lib, id).toPath().equals(disk) && hash(disk).equals(progress);
        Path detached = Files.move(base, Path.of("detached"));
        assert next.missingSystemFile(host) != null && read(id).missingSystemFile(host) == null;
        assert open(lib, id).toPath().equals(disk);
        read(id).launchTrial(host);
        assert host.starts == 3 && dialogs.current == null;
        Files.move(detached, base);
        Path conf = disk.resolveSibling(PORTABLE ? "portable.conf" : "phone.conf");
        Files.createSymbolicLink(conf, disk);
        assert GeosSession.writeConfiguration(disk.toFile(), disk.getParent().toFile()).toPath().equals(conf);
        assert !Files.isSymbolicLink(conf) && Files.readString(conf).contains(" " + IMAGE + " ");
        assert hash(disk).equals(progress);
        System.out.println("Driver reuse, replacement, optional files, reimport, independent cards and configuration passed");
    }

    private static void restore(GeosLibrary lib, String id, Path base, Path disk) throws IOException {
        File source = host.root;
        host.root = new File("restored").getCanonicalFile();
        Path local = host.root.toPath().resolve(source.toPath().relativize(disk));
        Path system = host.root.toPath().resolve(source.toPath().relativize(base));
        assert lib.missingSystemFile(host, id, "") != null && !host.root.exists();
        ExtractedBackup.restore(source, host.root);
        assert hash(base).equals(hash(system)) && hash(disk).equals(hash(local));
        assert read(id).missingSystemFile(host) == null && open(lib, id).toPath().equals(local);
        try (RandomAccessFile out = new RandomAccessFile(local.toFile(), "rw")) {
            out.seek(out.length() - 1);
            out.writeByte(42);
        }
        String newer = hash(local);
        assert !newer.equals(hash(disk));
        lib.installSystemFile(host, target("local", "ms4", 0), null);
        String localSystem = hash(system);
        assert !localSystem.equals(hash(base));
        ExtractedBackup.restore(source, host.root);
        assert hash(system).equals(localSystem) && hash(local).equals(newer);
        Files.delete(system);
        assert read(id).missingSystemFile(host) == null && open(lib, id).toPath().equals(local);
        assert hash(local).equals(newer);
        Files.writeString(Path.of("id"), id);
        Files.writeString(Path.of("saved-hash"), newer);
        System.out.println("Extracted backup, library switch, local disk and replacement target retained on repeat restore");
    }

    private static void invalidDisk(GeosLibrary lib, String id) throws IOException {
        String message = reject(() -> open(lib, id));
        if (PORTABLE)
            assert message.contains("portable.img") && message.contains("backup")
                && message.contains("phone.img") : message;
    }

    private static void reopen(GeosLibrary lib) throws IOException {
        host.root = new File("restored").getCanonicalFile();
        String id = Files.readString(Path.of("id"));
        String newer = Files.readString(Path.of("saved-hash"));
        Item card = read(id);
        Path disk = open(lib, id).toPath();
        assert card.missingSystemFile(host) == null && hash(disk).equals(newer);
        Path kept = Files.move(disk, Path.of("kept").toAbsolutePath());
        if (PORTABLE) {
            assert card.missingSystemFile(host) == null;
            assert reject(() -> open(lib, id)).contains("phone.img");
        } else assert card.missingSystemFile(host) != null;
        Files.writeString(disk, "damaged");
        assert card.missingSystemFile(host) == null;
        invalidDisk(lib, id);
        assert Files.readString(disk).equals("damaged");
        Files.delete(disk);
        Files.createDirectory(disk);
        invalidDisk(lib, id);
        assert Files.isDirectory(disk, LinkOption.NOFOLLOW_LINKS);
        Files.delete(disk);
        Files.createSymbolicLink(disk, kept);
        invalidDisk(lib, id);
        assert Files.readSymbolicLink(disk).equals(kept);
        Files.delete(disk);
        Files.createSymbolicLink(disk, Path.of("absent"));
        invalidDisk(lib, id);
        assert Files.readSymbolicLink(disk).equals(Path.of("absent"));
        Files.delete(disk);
        Path parent = disk.getParent();
        Path elsewhere = Files.move(parent, Path.of("other").toAbsolutePath());
        Files.createSymbolicLink(parent, elsewhere);
        reject(() -> open(lib, id));
        Files.delete(parent);
        Files.move(elsewhere, parent);
        Files.move(kept, disk);
        assert hash(open(lib, id).toPath()).equals(newer);
        if (PORTABLE) assert Files.readString(disk.resolveSibling("phone.img")).equals("other save");
        System.out.println("Cold reopen without a base, damaged disk, directory, linked disk and parent guards passed");
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("-c")) { copyDouble(args); return; }
        GeosLibrary lib = (GeosLibrary)ExternalLibrary.packageProvider(62);
        if (args.length > 0 && args[0].equals("reopen")) { reopen(lib); return; }
        fixtures();
        if (args.length > 0 && args[0].equals("fixtures")) return;
        host.root = new File("library").getCanonicalFile();
        Uri source = game("Orbit");
        Item card = lib.install(host, source);
        String id = card.getSourceHash();
        Path base = GeosLibrary.system(host).toPath().resolve(BASE);
        Path disk = host.root.toPath().resolve("nokiageos/data/" + id + "/" + IMAGE);
        try {
            play(lib, card, id, base, disk);
            replace(lib, id, base, disk);
            restore(lib, id, base, disk);
        } finally {
            if (dialogs.current != null) dialogs.current.dismiss();
        }
    }
}
