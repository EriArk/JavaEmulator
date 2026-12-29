// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import ru.playsoftware.j2meloader.catalog.LinuxPhoneDeb;

final class PlayerProbe {
    private static void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void checkpoint(NokiaPlayer player, boolean save) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> failure = new AtomicReference<>();
        player.checkpoint(save, error -> { failure.set(error); done.countDown(); });
        require(done.await(3, TimeUnit.SECONDS), "No checkpoint response");
        require(failure.get() == null, failure.get());
    }

    private static void expect(NokiaPlayer player, int[] screen, int color) throws Exception {
        int width = screen.length / 480;
        for (int i = 0; i < 200; i++) {
            if (player.exited()) throw new AssertionError(player.failure);
            if (player.frame(screen) && screen[width*100+200] == color) return;
            Thread.sleep(5);
        }
        throw new AssertionError("Missing display color " + Integer.toHexString(color));
    }

    private static LinuxPhoneDeb inspect(Path file) throws Exception {
        try (InputStream in = Files.newInputStream(file)) {
            return LinuxPhoneDeb.read(in, true);
        }
    }

    private static NokiaPlayer start(Path card, Properties meta, Path saves) throws IOException {
        return (NokiaPlayer) Gp2xPhones.open(card.getParent().toFile(), card.toFile(), meta, saves.toFile());
    }

    private static void run(Path work, int id) throws Exception {
        Path card = work.resolve(id + ".deb");
        Path saves = work.resolve(id + "-data");
        LinuxPhoneDeb game = inspect(card);
        require(game.platforms.equals(Set.of(id)), "Wrong shelf " + game.platforms);
        require(game.arguments().equals("/usr/bin/target"), "Unexpected launcher");
        Properties meta = new Properties();
        meta.setProperty("machine", id == 63 ? "maemo" : "meego");
        meta.setProperty("entry", game.arguments());
        int[] screen = new int[480 * (id == 63 ? 800 : 854)];
        NokiaPlayer player = start(card, meta, saves);
        try {
            require(!player.frame(screen), "Started before resume");
            player.pause(false);
            expect(player, screen, 0xff0000ff);
            player.touch(200, 170, true);
            expect(player, screen, 0xff00ff00);
            player.touch(200, 170, false);
            expect(player, screen, 0xff0000ff);
            player.buttons(0x21000000 | 275);
            player.buttons(0x21000000 | 32);
            expect(player, screen, 0xffff0000);
            player.pause(true);
            checkpoint(player, true);
            player.frame(screen);
            Thread.sleep(60);
            require(!player.frame(screen), "Paused frame counted twice");
            player.pause(false);
            expect(player, screen, 0xff0000ff);
            player.pause(true);
            checkpoint(player, false);
            expect(player, screen, 0xffff0000);
        } finally {
            player.close();
        }
        require(Files.exists(saves.resolve("nokia-arm-v1/gph.files")), "No file save");
        player = start(card, meta, saves);
        try {
            player.pause(false);
            expect(player, screen, 0xff00ff00);
        } finally {
            player.close();
        }
        Path legacy = saves.resolve("sd.qcow2");
        Files.writeString(legacy, "test sentinel");
        try {
            start(card, meta, saves).close();
            throw new AssertionError("Expected the original disk guard");
        } catch (IOException e) {
            require(e.getMessage().contains("virtual disk"), "Wrong refusal " + e);
        }
        require(Files.readString(legacy).equals("test sentinel"), "Legacy path changed");
        System.out.println("Passed package import, JNI, pause, resume, restore and disk guard for " + id);
    }

    public static void main(String[] args) throws Exception {
        for (String engine : new String[]{"maemo", "meego", "motoezx", "motomagx", "webos", "sailfish"}) {
            for (int selection = 0; selection < 8; selection++) {
                boolean nokia = (selection & 1) != 0, ezx = (selection & 2) != 0, magx = (selection & 4) != 0;
                boolean wanted = (nokia && Set.of("maemo", "meego").contains(engine)) ||
                        (ezx && "motoezx".equals(engine)) || (magx && "motomagx".equals(engine));
                require(wanted == Gp2xPhones.supports(engine, nokia, ezx, magx), engine + " " + selection);
            }
        }
        run(Path.of(args[0]), 63);
        run(Path.of(args[0]), 64);
        if (args.length == 1) return;
        require(args.length == 3, "Expected Alien Blaster followed by A Quest Too Far");
        for (int i = 1; i < args.length; i++) {
            Path card = Path.of(args[i]);
            LinuxPhoneDeb game = inspect(card);
            int shelf = i == 1 ? LinuxPhoneDeb.MAEMO : LinuxPhoneDeb.HARMATTAN;
            require(game.platforms.contains(shelf), "Unexpected shelf " + game.platforms);
            require(game.arguments().equals(i == 1 ? "alienblaster" : "/usr/bin/questtoofar.sh"),
                    "Changed desktop launcher");
            Properties meta = new Properties();
            meta.setProperty("machine", i == 1 ? "maemo" : "meego");
            meta.setProperty("entry", game.arguments());
            NokiaPlayer player = start(card, meta, Path.of(args[0], "external-" + i));
            try {
                require(!player.exited(), "Could not open the imported phone package");
            } finally {
                player.close();
            }
            System.out.println(game.desktop.getProperty("Name") + " " + game.platforms + " " +
                    game.arch + " " + game.arguments() + " artwork=" + (game.icon != null));
        }
    }
}
