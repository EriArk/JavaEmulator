// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import io.github.eriark.abyssme.moto.MotoCore;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;

/** Follow a wrapped PEP from library inspection to the Motorola JNI boundary. */
final class PhoneLaunchProbe {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void add(TarArchiveOutputStream tar, String name, byte type, byte[] data) throws IOException {
        TarArchiveEntry entry = new TarArchiveEntry(name, type);
        if (type == TarConstants.LF_SYMLINK) entry.setLinkName("assets");
        entry.setSize(data.length);
        tar.putArchiveEntry(entry);
        tar.write(data);
        tar.closeArchiveEntry();
    }

    private static byte[] installer(byte type) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new GZIPOutputStream(bytes))) {
            add(tar, "./description.ini", TarConstants.LF_NORMAL,
                    PhoneGame.ascii("[InstallApp]\nName=Probe\nExec=play.lin\n"));
            add(tar, "./app/", TarConstants.LF_DIR, new byte[0]);
            byte[] header = Arrays.copyOf(PhoneGame.ascii("\177ELF\1\1\1"), 52);
            header[16] = 2;
            header[18] = 40;
            header[39] = 5;
            add(tar, "./app/play", TarConstants.LF_NORMAL, header);
            add(tar, type == TarConstants.LF_SYMLINK ? "./app/alias/" : "./app/empty", type, new byte[0]);
        }
        return bytes.toByteArray();
    }

    private static Path install(Path root, byte type) throws Exception {
        Path stage = Files.createDirectories(root.resolve("motomagx/packages/.import"));
        byte[] pep = installer(type);
        byte[] wrapper = PhoneGame.zip("folder/probe.pep", pep);
        Path input = Files.write(stage.resolve("import"), wrapper);
        MotoMagxLibrary library = new MotoMagxLibrary();
        Properties info = new Properties();
        String id = library.inspect(null, input.toFile(), "probe.zip", info);
        check(id.equals(PhoneGame.hex(PhoneGame.sha(pep))) && "app/play".equals(info.getProperty("entry")),
                "Wrong installer identity or launch target");
        info.setProperty("archiveSha256", PhoneGame.hex(PhoneGame.sha(wrapper)));
        Files.move(input, stage.resolve(library.filename(info)));
        try (OutputStream out = Files.newOutputStream(stage.resolve("card.properties"))) { info.store(out, null); }
        return Files.move(stage, stage.resolveSibling(id));
    }

    private static boolean launch(Path root, byte type, boolean reopen) throws Exception {
        Path installed;
        if (reopen) {
            try (Stream<Path> packages = Files.list(root.resolve("motomagx/packages"))) {
                installed = packages.findFirst().orElseThrow();
            }
        } else {
            installed = install(root, type);
        }
        Properties meta = new Properties();
        try (InputStream in = Files.newInputStream(installed.resolve("card.properties"))) { meta.load(in); }
        meta.setProperty("machine", "motomagx");
        Path saves = root.resolve("motomagx/data").resolve(installed.getFileName());
        byte[] disk = new PhoneCard().file("upper/app/score", "progress").image();
        Path sd = saves.resolve("sd.qcow2"), overlay = saves.resolve("moto.files"), cache = root.resolve("cache");
        if (reopen) {
            check(Arrays.equals(disk, Files.readAllBytes(sd)), "Expected a generated card");
        } else {
            Files.createDirectories(saves);
            Files.write(sd, disk);
            Files.createDirectory(cache);
        }
        byte[] prior = reopen && Files.exists(overlay) ? Files.readAllBytes(overlay) : null;
        int starts = MotoCore.starts;
        boolean accepted;
        try {
            Gp2xPhones.open(cache.toFile(), installed.resolve("payload.zip").toFile(), meta, saves.toFile()).close();
            accepted = true;
        } catch (IOException e) {
            if (!e.getMessage().contains("regular files and directories")) throw e;
            accepted = false;
        }
        check(Arrays.equals(disk, Files.readAllBytes(sd)), "Original card changed");
        check(MotoCore.starts == starts + (accepted ? 1 : 0), "Unexpected call to MotoCore.start");
        check(cache.toFile().list().length == 0, "Temporary MOT1 survived launch");
        Path receipt = saves.resolve("phone.legacy");
        if (prior != null) check(Arrays.equals(prior, Files.readAllBytes(overlay)), "Existing save changed");
        if (accepted || prior != null) {
            check(Arrays.equals(PhoneGame.sha(disk), Files.readAllBytes(receipt)), "Wrong transfer receipt");
        } else {
            check(saves.toFile().list().length == 1, "Refused transfer left output");
        }
        return accepted;
    }

    public static void main(String[] args) throws Exception {
        boolean reopen = args.length == 2 && "--reopen".equals(args[1]);
        if (args.length != 1 && !reopen) throw new IllegalArgumentException("Use a fixture directory and optional --reopen");
        Path root = Path.of(args[0]);
        if (!reopen) Files.createDirectory(root);
        boolean regular = launch(root.resolve("regular"), TarConstants.LF_OLDNORM, reopen);
        boolean fifo = launch(root.resolve("fifo"), TarConstants.LF_FIFO, reopen);
        boolean link = launch(root.resolve("link"), TarConstants.LF_SYMLINK, reopen);
        System.out.printf("Launch reached start: regular=%b fifo=%b link=%b%n", regular, fifo, link);
        check(regular && !fifo && !link, "Incorrect MAGX tar entry handling");
    }
}
