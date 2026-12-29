// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import java.nio.charset.StandardCharsets;

/** Current library import, direct frontend and player lifecycle on isolated cards. */
final class JniProbe {
    private static final int BLUE = 0xff0000ff, RED = 0xffff0000, GREEN = 0xff00ff00;
    private static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static void expect(Gp2xPortable player, int color) throws InterruptedException {
        int[] pixels = new int[320 * 240];
        for (int i = 0; i < 200; ++i) {
            if (player.exited()) throw new AssertionError(player.failure);
            if (player.frame(pixels) && pixels[0] == color && pixels[pixels.length - 1] == color) return;
            Thread.sleep(5);
        }
        throw new AssertionError("No matching image: " + Integer.toHexString(color) +
                ", last was " + Integer.toHexString(pixels[0]));
    }

    private static void checkpoint(Gp2xPortable player, boolean save, boolean expected) throws Exception {
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        player.checkpoint(save, error -> { result.set(error); completed.countDown(); });
        require(completed.await(4, TimeUnit.SECONDS), "Checkpoint timed out");
        require((result.get() == null) == expected, "Unexpected checkpoint result " + result.get());
    }

    private static void run(Path parent, String model, Gp2xLibrary library) throws Exception {
        File card = parent.resolve(model + ".zip").toFile();
        Path work = Files.createDirectory(parent.resolve("session-" + model));
        File cache = Files.createDirectory(work.resolve("cache")).toFile();
        File saves = work.resolve("saves").toFile();
        Properties meta = new Properties();
        String identity = library.inspect(null, card, card.getName(), meta);
        meta.setProperty("machine", model);
        Gp2xPortable player = new Gp2xPortable(cache, card, meta, saves);
        try {
            require(cache.list().length == 0, "Temporary import remains");
            checkpoint(player, false, false);
            player.pause(false);
            expect(player, BLUE);
            if (model.equals("caanoo")) {
                player.axes(1, 0);
                expect(player, 0xffffff00);
                player.axes(0, 0);
                expect(player, BLUE);
            }
            player.buttons(1 << 13);
            expect(player, RED);
            player.pause(true);
            checkpoint(player, true, true);
            int[] pixels = new int[320 * 240];
            player.frame(pixels);
            Thread.sleep(80);
            player.frame(pixels); // allow a frame already in flight
            Thread.sleep(80);
            require(!player.frame(pixels), "Paused display advanced");
            player.pause(false);
            expect(player, BLUE);
            player.pause(true);
            checkpoint(player, false, true);
            expect(player, RED);
        } finally {
            player.close();
        }
        require(new File(saves, "gph.files").isFile(), "Missing file save");
        player = new Gp2xPortable(cache, card, meta, saves);
        try {
            player.pause(false);
            expect(player, GREEN);
            player.pause(true);
            checkpoint(player, false, true);
            expect(player, RED);
        } finally {
            player.close();
        }
        Path legacy = saves.toPath().resolve("sd.qcow2");
        byte[] marker = { 'o', 'l', 'd' };
        Files.write(legacy, marker);
        try {
            Gp2xPortable unexpected = new Gp2xPortable(cache, card, meta, saves);
            unexpected.close();
            throw new AssertionError("Silently ignored a virtual SD card");
        } catch (IOException e) {
            require(e.getMessage().contains("virtual SD"), e.toString());
        }
        require(Arrays.equals(marker, Files.readAllBytes(legacy)), "Previous card was modified");
        require(identity.equals(library.inspect(null, card, card.getName(), new Properties())),
                "Source identity changed");
        System.out.println(model + " import, video, key, pause, save, reopen and legacy guard passed");
    }

    private static void archiveChecks(Path root) throws IOException {
        byte[] arm;
        try (ZipFile source = new ZipFile(root.resolve("gp2x.zip").toFile())) {
            arm = source.getInputStream(source.getEntry("Demo/demo.gpe")).readAllBytes();
        }
        Path raw = root.resolve("demo.gpe");
        Files.write(raw, arm);
        Gp2xLibrary library = new Gp2xLibrary();
        Properties meta = new Properties();
        library.inspect(null, raw.toFile(), "demo.gpe", meta);
        meta.setProperty("machine", "gp2x");
        File pack = Gp2xProgram.create(raw.toFile(), meta, root.toFile());
        require(Files.deleteIfExists(pack.toPath()), "Raw program translation");
        String[] scripts = {"#!/bin/sh\nexec ./game\n", "unrelated", "./game\n./helper",
                            "exec ./../outside", "./game > log"};
        Path archive = root.resolve("launcher.zip");
        for (int i = 0; i < scripts.length; i++) {
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(archive))) {
                out.putNextEntry(new ZipEntry("App/start.gpe"));
                out.write(scripts[i].getBytes(StandardCharsets.US_ASCII));
                for (String name : new String[]{"App/game", "App/helper"}) {
                    out.putNextEntry(new ZipEntry(name));
                    out.write(arm);
                }
            }
            meta.clear();
            try {
                library.inspect(null, archive.toFile(), "launcher.zip", meta);
                require(i == 0, "Accepted an ambiguous or missing game program");
                meta.setProperty("machine", "gp2x");
                File image = Gp2xProgram.create(archive.toFile(), meta, root.toFile());
                byte[] data = Files.readAllBytes(image.toPath());
                require("game".equals(new String(data, 20, 4, StandardCharsets.US_ASCII)),
                        "Did not select the launcher's game");
                Files.delete(image.toPath());
            } catch (IOException error) {
                if (i == 0) throw error;
            }
        }
        System.out.println("Raw ELF, relative launcher and four invalid launcher cases passed");
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        archiveChecks(root);
        run(root, "gp2x", new Gp2xLibrary());
        run(root, "wiz", new WizLibrary());
        run(root, "caanoo", new CaanooLibrary());
    }
}
