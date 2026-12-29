// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Properties;
import java.util.zip.CRC32;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Generated package layout with inert ARM headers. No executable is run. */
final class PhoneGame {
    final String machine;
    final boolean nokia, ezx;
    final int model;
    final Path saves, pkg, overlay, record, slot, sd, card;
    final Properties meta = new Properties();
    final int identity;
    private final Path cache;

    static byte[] sha(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    static String hex(byte[] data) {
        StringBuilder hex = new StringBuilder();
        for (byte b : data) hex.append(String.format(Locale.ROOT, "%02x", b));
        return hex.toString();
    }

    static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

    static byte[] zip(Object... members) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < members.length; i += 2) {
                ZipEntry entry = new ZipEntry((String)members[i]);
                entry.setTime(0);
                zip.putNextEntry(entry);
                zip.write((byte[])members[i + 1]);
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] tar(Object... entries) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < entries.length; i += 2) {
            byte[] content = (byte[])entries[i + 1];
            ByteBuffer h = ByteBuffer.allocate(512);
            h.put(ascii((String)entries[i]));
            h.position(100);
            h.put(ascii(String.format(Locale.ROOT, "0000755\0000000000\0000000000\000%011o\00000000000000\000        0", content.length)));
            h.position(257);
            h.put(ascii("ustar\00000"));
            int sum = 0;
            for (byte b : h.array()) sum += b & 255;
            h.position(148);
            h.put(ascii(String.format(Locale.ROOT, "%06o\000 ", sum)));
            out.write(h.array());
            out.write(content);
            out.write(new byte[-content.length & 511]);
        }
        out.write(new byte[1024]);
        return out.toByteArray();
    }

    private static void ar(ByteArrayOutputStream out, String name, byte[] bytes) throws IOException {
        out.write(ascii(String.format(Locale.ROOT, "%-16s%-12d%-6d%-6d%-8d%-10d%c\n", name, 0, 0, 0, 100644, bytes.length, 96)));
        out.write(bytes);
        if ((bytes.length & 1) != 0) out.write('\n');
    }

    private static byte[] deb(byte[] elf) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(ascii("!<arch>\n"));
        ar(out, "debian-binary", ascii("2.0\n"));
        ar(out, "control.tar", tar("./control", ascii("Package: probe\nVersion: 1\nArchitecture: armel\n")));
        ar(out, "data.tar", tar("./usr/games/probe", elf, "./usr/share/applications/probe.desktop",
                "[Desktop Entry]\nName=Probe\nExec=/usr/games/probe --label ä\n".getBytes(StandardCharsets.UTF_8)));
        return out.toByteArray();
    }

    PhoneGame(Path base, String machine, boolean create, boolean companion) throws Exception {
        this(base, machine, create, companion, null);
    }

    PhoneGame(Path base, String machine, boolean create, boolean companion, String tarAsset) throws Exception {
        this.machine = machine;
        model = machine.equals("maemo") ? 63 : machine.equals("meego") ? 64 : machine.equals("motoezx") ? 87 : 88;
        nokia = model < 87;
        ezx = model == 87;
        Path root = base.resolve(machine);
        cache = base.resolve("cache");
        ByteBuffer binary = ByteBuffer.allocate(88).order(ByteOrder.LITTLE_ENDIAN);
        binary.put(ascii("\177ELF\1\1\1")).putShort(16, (short)2).putShort(18, (short)40).putInt(20, 1);
        binary.putInt(24, 0x10054).putInt(28, 52).put(39, (byte)(ezx ? 0 : 4));
        binary.putShort(40, (short)52).putShort(42, (short)32).putShort(44, (short)1);
        binary.putInt(52, 1).putInt(60, 0x10000).putInt(68, 88).putInt(72, 88).putInt(76, 5);
        binary.putInt(80, 4096).putInt(84, 0xe12fff1e);
        byte[] elf = binary.array();
        String entry = nokia ? "/usr/games/probe\n--label\nä" : ezx ? "Demo/play.ezx" : "app/Play";
        String config = ezx ? "Demo/game.desktop" : "description.ini";
        byte[] text = ascii(ezx ? "[Desktop Entry]\nName=Demo\nExec=play.ezx\n" : "[InstallApp]\nName=Demo\nExec=Play\n");
        String asset = ezx ? "Demo/base" : "app/var/seed";
        byte[] data = ascii("base");
        byte[] payload = nokia ? deb(elf) : zip(entry, elf, config, text, asset, data);
        byte[] installer = model == 88 ? zip("./" + entry, elf, "./" + config, text, "./" + asset, data) : payload;
        if (model == 88 && tarAsset != null) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
                // Deliberately write assets first and include ./ prefixes.
                gzip.write(tar("./" + asset, ascii(tarAsset), config, text, "./" + entry, elf));
            }
            installer = bytes.toByteArray();
        }
        String id = hex(sha(installer));
        pkg = root.resolve("packages").resolve(id);
        saves = root.resolve("data").resolve(id);
        card = pkg.resolve(nokia ? "card.pkg" : "payload.zip");
        sd = saves.resolve("sd.qcow2");
        record = saves.resolve("phone.legacy");
        overlay = saves.resolve(nokia ? "nokia-arm-v1/gph.files" : "moto.files");
        slot = saves.resolve(nokia ? "nokia-arm-v1/slot.gphstate" : "slot.motostate");
        if (create) {
            Files.createDirectories(cache);
            Files.createDirectories(pkg);
            Files.createDirectories(saves);
            Files.write(card, payload);
            if (model == 88) Files.write(pkg.resolve("game.mgx"), installer);
            if (companion) Files.write(pkg.resolve("carddata.zip"), zip("games/data/play/base", data));
            meta.setProperty("entry", entry);
            meta.setProperty("archiveSha256", nokia ? id : hex(sha(zip("wrapper", installer))));
            try (java.io.OutputStream out = Files.newOutputStream(pkg.resolve("card.properties"))) { meta.store(out, null); }
        } else try (InputStream in = Files.newInputStream(pkg.resolve("card.properties"))) { meta.load(in); }
        meta.setProperty("machine", machine);
        CRC32 crc = new CRC32();
        if (nokia) crc.update(entry.getBytes(StandardCharsets.UTF_8));
        crc.update(nokia ? payload : elf);
        identity = (int)crc.getValue();
    }

    PhoneCard fixture() {
        if (nokia) return new PhoneCard().file("configured", "").file("home/.profile/ä.sav", "old")
                .file("home/empty", "");
        if (ezx) return new PhoneCard().file("upper/Demo/score", "old")
                .file("upper/games/data/play/user/ä", "bytes");
        return new PhoneCard().file("upper/app/var/score", "old").file("upper/app/.game/config", "bytes");
    }

    File image() throws IOException { return MotoProgram.create(card.toFile(), meta, cache.toFile()); }

    boolean prepare() throws IOException {
        if (nokia) return Gp2xPhoneSaves.prepareNokia(saves.toFile(), card.toFile(), meta, Gp2xLegacyExt4::phoneFiles);
        File image = image();
        try { return Gp2xPhoneSaves.prepareMotorola(saves.toFile(), card.toFile(), meta, image); }
        finally { Files.delete(image.toPath()); }
    }
}
