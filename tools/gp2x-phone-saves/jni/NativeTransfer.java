// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import ru.playsoftware.j2meloader.catalog.LinuxPhoneDeb;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Exercise the real player constructors with an installed game and a generated SD. */
final class NativeTransfer {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Properties install(Path work, Path source, String machine, boolean nokia) throws Exception {
        Path stage = work.resolve("incoming");
        Properties meta;
        if (nokia) {
            Files.createDirectory(stage);
            Path card = Files.copy(source, stage.resolve("card.pkg"));
            meta = new Properties();
            try (InputStream in = Files.newInputStream(card)) {
                LinuxPhoneDeb game = LinuxPhoneDeb.read(in, true);
                require(game.platforms.contains(machine.equals("maemo") ? 63 : 64), "Wrong Debian game");
                meta.setProperty("entry", game.arguments());
                meta.setProperty("id", SourceIdentity.sha256(card.toFile()));
            }
        } else {
            meta = Import.install(machine, source.toFile(), stage.toFile());
        }
        meta.setProperty("machine", machine);
        meta.setProperty("archiveSha256", SourceIdentity.sha256(source.toFile()));
        String id = meta.getProperty("id");
        try (OutputStream out = Files.newOutputStream(stage.resolve("card.properties"))) {
            meta.store(out, null);
        }
        Files.move(stage, Files.createDirectories(work.resolve(machine + "/packages")).resolve(id));
        Path saves = Files.createDirectories(work.resolve(machine + "/data").resolve(id));
        PhoneCard disk = new PhoneCard();
        if (nokia) {
            disk.file("configured", "").file("home/.abyss-test/key", "user-progress");
        } else {
            String entry = meta.getProperty("entry");
            String base = entry.substring(0, entry.lastIndexOf('/') + 1);
            disk.file("upper/" + base + ".abyss-test/key", "user-progress");
        }
        Files.write(saves.resolve("sd.qcow2"), disk.image());
        return meta;
    }

    private static void check(Path work, String machine, Path source, boolean first) throws Exception {
        boolean nokia = machine.equals("maemo") || machine.equals("meego");
        Properties meta;
        Path packages = work.resolve(machine + "/packages");
        if (first) {
            meta = install(work, source, machine, nokia);
        } else {
            meta = new Properties();
            try (DirectoryStream<Path> list = Files.newDirectoryStream(packages)) {
                Path packageDir = list.iterator().next();
                try (InputStream in = Files.newInputStream(packageDir.resolve("card.properties"))) {
                    meta.load(in);
                }
            }
        }
        String id = meta.getProperty("id");
        File game = packages.resolve(id).resolve(nokia ? "card.pkg" : "payload.zip").toFile();
        Path saves = work.resolve(machine + "/data").resolve(id);
        Path disk = saves.resolve("sd.qcow2"), receipt = saves.resolve("phone.legacy");
        Path files = saves.resolve(nokia ? "nokia-arm-v1/gph.files" : "moto.files");
        byte[] before = PhoneGame.sha(Files.readAllBytes(disk));
        require(Files.exists(receipt) != first && Files.exists(files) != first, "Inconsistent transfer");
        if (!first) require(Arrays.equals(before, Files.readAllBytes(receipt)), "Unmatched card");
        File cache = Files.createDirectories(work.resolve("cache")).toFile();
        Gp2xPlayer player = Gp2xPhones.open(cache, game, meta, saves.toFile());
        try {
            require(!player.exited() && player.failure == null, "Native player did not open");
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<String> error = new AtomicReference<>();
            player.checkpoint(false, value -> { error.set(value); done.countDown(); });
            require(done.await(120, TimeUnit.SECONDS) && error.get() != null && error.get().contains("QEMU"),
                    "A virtual-machine state cannot be loaded by the standalone player");
        } finally { player.close(); }
        require(Arrays.equals(before, PhoneGame.sha(Files.readAllBytes(disk))), "Modified original SD");
        require(Arrays.equals(before, Files.readAllBytes(receipt)), "Wrong transfer record");
        String contents = new String(Files.readAllBytes(files), java.nio.charset.StandardCharsets.UTF_8);
        require(contents.contains(".abyss-test/key") && contents.contains("user-progress"), "Lost marker");
        System.out.println(machine + " " + (first ? "import" : "reopen") + " " + SourceIdentity.sha256(files.toFile()));
    }

    public static void main(String[] args) throws Exception {
        boolean first = "import".equals(args[0]);
        if (!first && !"reopen".equals(args[0])) throw new IllegalArgumentException("Use import or reopen");
        String[] models = {"maemo", "meego", "motoezx", "motomagx"};
        for (int i = 0; i < models.length; ++i)
            check(Path.of(args[1]), models[i], first ? Path.of(args[2+i]) : null, first);
    }
}
