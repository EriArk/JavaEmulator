// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class GeosProbe {
    private static final Context context = new Context();
    private static final GeosLibrary library = new GeosLibrary();
    private static final File system = new File("library/nokiageos/system");
    private static final File snapshot = new File(system, "portable.zip");
    private static final File card = new File("installed");
    private static final File saves = new File("data/first");
    private static final String TITLE = "Orbit $1";
    private static final String SERVER = "Target/SERVER/";

    private static byte[] bytes(String text) {
        return text.getBytes(GeosLibrary.DOS);
    }

    private static void add(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry item = new ZipEntry(name);
        item.setTime(946684800000L);
        zip.putNextEntry(item);
        zip.write(data);
        zip.closeEntry();
    }

    private static void install(boolean drivers, String mode) throws IOException {
        File zipFile = new File("system.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(zipFile))) {
            String ini = "[system]\r\nprimaryFSD = other.geo\r\nui = rudy.geo\r\n"
                + "[keyboard]\r\ndriver = gdikbd.geo\r\ndevice = GDI Keyboard\r\n"
                + "[screen 0]\r\ndriver = simp4bit.geo\r\ndevice = Simple 4-Bit Greyscale Driver\r\n"
                + "[ui]\r\ndefaultLauncher = home\r\napp0 = home\r\n";
            add(zip, SERVER + "net.ini", bytes(ini));
            add(zip, SERVER + "loader.exe", Files.readAllBytes(Paths.get("diagnostic.exe")));
            add(zip, SERVER + "system/geos.geo", bytes(mode));
            add(zip, SERVER + "system/foam.geo", bytes("stub"));
            add(zip, SERVER + "document/count.txt", bytes("0"));
            add(zip, SERVER + "secret.dat", bytes("excluded"));
            if (drivers) {
                for (String path : new String[]{"FS/MS4", "KBD/RDKBD", "VIDEO/VGA"})
                    add(zip, SERVER + "system/" + path + ".geo", bytes("first " + path));
            }
            if (mode.equals("internal"))
                add(zip, SERVER + "system/fs/os2.geo", bytes("alternative"));
            if (mode.equals("partial") || mode.equals("external")) {
                byte[] kernel = new byte[80001];
                for (int i = 0; i < kernel.length; i++)
                    kernel[i] = (byte) (i * 31 + 7);
                add(zip, SERVER + "dos/kernel.sys", kernel);
                if (mode.equals("external")) {
                    add(zip, SERVER + "dos/command.com", bytes("synthetic shell"));
                    add(zip, SERVER + "dos/himemx.exe", bytes("synthetic manager"));
                }
            }
            if (mode.equals("ambiguous"))
                add(zip, "other/NET.INI", bytes("wrong"));
            if (mode.equals("traversal"))
                add(zip, SERVER + "SYSTEM/../FILE", bytes("wrong"));
            if (mode.equals("duplicate"))
                add(zip, SERVER + "SYSTEM/gEos.GEO", bytes("wrong"));
            if (mode.equals("long"))
                add(zip, SERVER + "SYSTEM/NOT_A_DOS_NAME.GEO", bytes("wrong"));
        }
        library.installSystemFile(context, Uri.fromFile(zipFile), "");
    }

    private static String game(File target, String name) throws IOException {
        Files.createDirectories(target.toPath());
        File file = new File(target, name);
        byte[] header = new byte[2400];
        System.arraycopy(new byte[]{(byte) 0xc7, 'E', (byte) 0xc1, 'S'}, 0, header, 0, 4);
        System.arraycopy(bytes(TITLE), 0, header, 4, TITLE.length());
        System.arraycopy(bytes("app"), 0, header, 0x134, 3);
        if (name.endsWith(".zip")) {
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
                add(zip, "a/orbit.geo", header);
                if (name.equals("installer.zip")) {
                    String ins = "GEOS Package Description File v1.0\r\nOrbit\r\n1\r\n2\r\n3\r\n"
                        + "orbit.geo\r\nWORLD\\EXTRAPPS\\ORBIT.GEO\r\n"
                        + "help.dat\r\nUSERDATA\\HELP\\ORBIT.000\r\n";
                    add(zip, "a/orbit.ins", bytes(ins));
                    add(zip, "a/help.dat", bytes("HELP"));
                } else if (name.equals("two.zip"))
                    add(zip, "a/other.geo", header);
            }
        } else {
            Files.write(file.toPath(), header);
        }
        Properties meta = new Properties();
        String id = library.inspect(context, file, name, meta);
        assert meta.getProperty("guestTitle").equals(TITLE);
        assert id.matches("[0-9a-f]{64}");
        return id;
    }

    interface Attempt { void run() throws IOException; }

    private static void legacyImage(File image) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(image, "rw")) {
            file.setLength(32L << 20);
            file.writeUTF("legacy");
        }
    }

    private static void checkLegacyImage(File image) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(image, "r")) {
            assert file.length() == (32L << 20) && file.readUTF().equals("legacy");
        }
    }

    private static String rejects(Attempt attempt) throws IOException {
        try {
            attempt.run();
            throw new AssertionError("Invalid input accepted");
        } catch (IOException expected) {
            assert expected.getMessage() != null;
            return expected.getMessage();
        }
    }

    private static void legacyOnly() throws IOException {
        assert !GeosDisk.needsSystem(context, saves);
        String message = rejects(() -> GeosDisk.open(context, card, saves, TITLE));
        assert message.contains("phone.img") && message.contains("original private build")
            && message.contains("separate library") : message;
        assert Files.notExists(saves.toPath().resolve("portable.img"), LinkOption.NOFOLLOW_LINKS);
    }

    private static void session(File disk) throws Exception {
        File events = new File(saves, "events.txt");
        try (GeosSession core = new GeosSession(context, disk, saves)) {
            int[] lcd = new int[640 * 200];
            for (int i = 0; i < 200 && core.delivered < 2 && core.error == null; i++)
                Thread.sleep(5);
            assert core.error == null : core.error;
            assert core.delivered == 2 && core.firstGuestFrame > 0;
            assert core.frame(lcd) && !core.frame(lcd);
            assert lcd[0] == 0xfffedcba && lcd[lcd.length - 1] == 0xff112233;
            core.command('S', 200);
            core.command('D', 273);
            core.command('D', 13);
            for (int i = 0; i < 200 && core.delivered == 2; i++)
                Thread.sleep(5);
            assert core.frame(lcd) && lcd[0] == 0xff123456;
            core.command('P', 1);
            for (int i = 0; i < 200 && !Files.readString(events.toPath()).contains("U273"); i++)
                Thread.sleep(5);
            long held = core.delivered;
            core.command('D', 44);
            Thread.sleep(70);
            assert core.delivered == held;
            core.command('P', 0);
            core.command('D', 282);
            for (int i = 0; i < 200 && core.delivered == held; i++)
                Thread.sleep(5);
            assert core.delivered > held;
            core.command('U', 282);
            core.close();
            assert core.error == null;
        }
        assert Files.readString(events.toPath()).equals("D273\nD13\nU13\nU273\nD282\nU282\nclosed 0\n");
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("reopen")) {
            assert game(new File("reimport"), "installer.zip").equals(Files.readString(Paths.get("id")));
            assert GeosDisk.open(context, card, saves, TITLE).getName().equals("portable.img");
            checkLegacyImage(new File(saves, "phone.img"));
            System.out.println("Cold reopen after reimport with no installed base passed");
            return;
        }
        if (args[0].equals("private")) {
            assert GeosDisk.open(context, card, saves, TITLE).getName().equals("phone.img");
            checkLegacyImage(new File(saves, "phone.img"));
            assert !GeosFat16.externalDos(new File(saves, "portable.img"));
            System.out.println("Private disk selection passed");
            return;
        }
        Files.createDirectories(system.toPath());
        Files.createDirectories(saves.toPath());
        legacyImage(new File(system, "base.img"));
        File phone = new File(saves, "phone.img");
        legacyImage(phone);
        Files.writeString(Paths.get("id"), game(card, "installer.zip"));
        game(new File("standalone"), "one.geo");
        game(new File("single"), "one.zip");
        rejects(() -> game(new File("multiple"), "two.zip"));
        legacyOnly();
        rejects(() -> install(false, "no-drivers"));
        install(true, "internal");
        byte[] first = Files.readAllBytes(snapshot.toPath());
        for (String bad : new String[]{"partial", "duplicate", "traversal", "ambiguous", "long"}) {
            rejects(() -> install(true, bad));
            assert Arrays.equals(first, Files.readAllBytes(snapshot.toPath()));
        }
        legacyOnly();
        checkLegacyImage(phone);
        Path kept = Files.move(phone.toPath(), Paths.get("kept-phone.img"));
        Files.createSymbolicLink(phone.toPath(), Paths.get("absent"));
        legacyOnly();
        assert Files.isSymbolicLink(phone.toPath());
        Files.delete(phone.toPath());
        // Create an independent history, then put both generated saves on the same card.
        File disk = GeosDisk.open(context, card, saves, TITLE);
        Files.move(kept, phone.toPath());
        assert GeosDisk.open(context, card, saves, TITLE).equals(disk);
        checkLegacyImage(phone);
        assert !GeosFat16.externalDos(disk);
        boolean disksOnly = args[0].equals("disks");
        if (disksOnly)
            Files.writeString(new File(saves, "portable.conf").toPath(), GeosPortable.configuration(disk));
        else
            session(disk);
        install(false, "external");
        assert GeosDisk.open(context, card, saves, TITLE).equals(disk);
        File second = GeosDisk.open(context, new File("standalone"), new File("data/second"), TITLE);
        assert GeosFat16.externalDos(second);
        assert GeosPortable.configuration(second).contains(" -fs none\nboot -l c\n");
        if (disksOnly) {
            Files.writeString(second.toPath().resolveSibling("portable.conf"), GeosPortable.configuration(second));
            System.out.println("Generated internal and external boot disks and configurations");
            return;
        }
        File damaged = new File("data/damaged");
        Files.createDirectories(damaged.toPath());
        Path bad = new File(damaged, "portable.img").toPath();
        Files.writeString(bad, "truncated");
        rejects(() -> GeosDisk.open(context, card, damaged, TITLE));
        assert Files.readString(bad).equals("truncated");
        checkLegacyImage(new File(system, "base.img"));
        checkLegacyImage(new File(saves, "phone.img"));
        Files.move(snapshot.toPath(), Paths.get("saved-system.zip"));
        System.out.println("Synthetic system, driver reuse, packages, FAT creation and runner protocol passed");
    }
}
