// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.espboy;

import android.net.Uri;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.BoardFirmware;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.handheld.BoardWebActivity;

public final class EspboySetupProbe {
    private static final FragmentActivity host = new FragmentActivity();
    private static final String MISSING = "64 KiB ESP8266 silicon ROM";

    private static Uri uri(Path input) {
        return Uri.fromFile(input.toAbsolutePath().toFile());
    }

    private static Item reload(Item card) throws IOException {
        for (var item : ExternalLibrary.read(host)) if (item.getId() == card.getId()) {
            Item copy = (Item) item;
            assert copy.getPath().equals(card.getPath());
            return copy;
        }
        throw new AssertionError("Lost card");
    }

    private static String id(Item card) {
        return card.getPath().substring("espboy/".length());
    }

    private static void pick(Path file) throws Exception {
        var manager = host.getSupportFragmentManager();
        DialogFragment dialog = manager.current;
        GameMenuDialog menu = (GameMenuDialog) dialog.requireDialog();
        dialog.picked = uri(file);
        menu.install.run();
        while (manager.current == dialog && menu.install == null) {
            Runnable next = MutableLiveData.events.poll(2, TimeUnit.MINUTES);
            if (next == null) throw new AssertionError("No setup result");
            next.run();
        }
    }

    private static void failure(Item item, String expected) throws IOException {
        EspboyActivity player = new EspboyActivity();
        player.root = host.root;
        try {
            player.openGame(id(item));
            throw new AssertionError("Unexpected successful launch");
        } catch (IOException error) {
            assert error.getMessage().contains(expected) : error;
        }
    }

    private static byte[] read(InputStream stream) throws IOException {
        try (InputStream input = stream) { return input.readAllBytes(); }
    }

    private static final class Color extends BoardWebActivity {
        protected String engine() { return "thumby-color"; }
        protected String platformTitle() { return "Thumby Color"; }
        protected int[][] sizes() { return new int[][]{{128,128}}; }
        protected boolean usesStylus() { return false; }
        protected boolean exited() { return false; }
        protected boolean artworkReady() { return false; }
        protected void more(GameMenuDialog menu) {}
        protected void key(int key, boolean down) {}
        protected String openGame(String path) throws IOException { return startBoard(new File(path), null); }
        protected InputStream openResource(String path) throws IOException { return boardResource(path); }
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createDirectory(Path.of("library").toAbsolutePath());
        host.root = root.toFile();
        var provider = ExternalLibrary.packageProvider(32);
        Path input;
        if (args[1].isEmpty()) {
            byte[] data = new byte[32];
            data[0] = (byte) 0xe9;
            data[1] = 1;
            data[6] = 0x10;
            data[7] = data[11] = 0x40;
            data[12] = 4;
            input = Files.write(Path.of("test.bin"), data);
        } else input = Path.of(args[1]);
        Item card = provider.install(host, uri(input));
        assert card.platformId() == 32;
        Path zip = Path.of("nested.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("test/Game.BIN"));
            Files.copy(input, out);
        }
        Item duplicate = provider.install(host, uri(zip));
        assert card.getId() == duplicate.getId() && card.getPath().equals(duplicate.getPath());
        assert MISSING.equals(reload(card).missingSystemFile(host));
        Path flash = root.resolve("espboy/data").resolve(id(card)).resolve("flash/7");
        Files.createDirectories(flash.getParent());
        Files.writeString(flash, "older sector");
        Path target = EspboyLibrary.siliconRom(host).toPath();
        Path wasm = Path.of("assets/boards/esp/core.wasm");
        Path held = Files.move(wasm, Path.of("held"));
        assert card.missingSystemFile(host) == null;
        failure(card, "working ESPboy firmware runtime");
        Files.write(wasm, new byte[16]);
        assert card.missingSystemFile(host) == null;
        failure(card, "working ESPboy firmware runtime");
        // LGE with a .bin name and no SDK header is independent of both the ROM and the board worker.
        byte[] raw = new byte[65536];
        raw[2] = 1;
        Item lge = provider.install(host, uri(Files.write(Path.of("raw.bin"), raw)));
        assert lge.missingSystemFile(host) == null;
        EspboyActivity lgePlayer = new EspboyActivity();
        lgePlayer.root = host.root;
        assert lgePlayer.openGame(id(lge)).equals("/index.html");
        assert Arrays.equals(raw, read(lgePlayer.openResource("/program.bin")));
        Color color = new Color();
        color.root = host.root;
        assert color.openGame("color/test.uf2").equals("/board.html");
        assert read(color.openResource("/system.bin")).length == 0;
        assert Arrays.equals(read(color.openResource("/core.wasm")),
                Files.readAllBytes(Path.of("assets/boards/pico/core.wasm")));
        Files.move(held, wasm, StandardCopyOption.REPLACE_EXISTING);
        assert Files.notExists(target);
        failure(card, MISSING);
        Files.createDirectories(target.getParent());
        for (int size : new int[]{0, 65535, 65536, 65537}) {
            Files.write(target, new byte[size]);
            assert MISSING.equals(card.missingSystemFile(host));
            failure(card, MISSING);
        }
        Files.delete(target);
        card.launch(host, false);
        assert host.starts == 0 && reload(card).getPlayCount() == 0;
        var dialog = host.getSupportFragmentManager().current;
        assert ((GameMenuDialog) dialog.requireDialog()).messages.contains(MISSING);
        try {
            card.launchTrial(host);
            throw new AssertionError("Allowed a trial without ROM");
        } catch (IllegalStateException expected) { assert host.starts == 0; }
        card.launch(host, true);
        assert host.starts == 1 && reload(card).getPlayCount() == 0;
        Path bad = Files.write(Path.of("wrong.rom"), new byte[65536]);
        pick(bad);
        assert Files.notExists(target) && host.starts == 1;
        assert MISSING.equals(card.missingSystemFile(host));
        assert Files.readString(flash).equals("older sector");
        System.out.println("PASS raw LGE, nested BIN, missing/invalid module priority, Color isolation, ROM checks, trial and settings");
        if (args[0].isEmpty()) {
            dialog.dismiss();
            assert reload(card).getPlayCount() == 0;
            System.out.println("Skipped positive ESPboy setup (no user ROM)");
            return;
        }
        Path rom = Path.of(args[0]);
        assert BoardFirmware.isEspRom(Files.readAllBytes(rom));
        pick(rom);
        assert host.getSupportFragmentManager().current == null;
        assert reload(card).missingSystemFile(host) == null;
        assert host.starts == 2 && reload(card).getPlayCount() == 1;
        try {
            provider.installSystemFile(host, uri(bad), null);
            throw new AssertionError("Overwrote known good ROM");
        } catch (IOException expected) { assert Arrays.equals(Files.readAllBytes(rom), Files.readAllBytes(target)); }
        for (int i = 0; i < 2; i++) {
            EspboyActivity player = new EspboyActivity();
            player.root = host.root;
            assert player.openGame(id(card)).equals("/board.html");
            assert Arrays.equals(read(player.openResource("/game.bin")), Files.readAllBytes(input));
            assert Arrays.equals(read(player.openResource("/system.bin")), Files.readAllBytes(rom));
            assert Arrays.equals(read(player.openResource("/core.wasm")), Files.readAllBytes(wasm));
            assert new String(read(player.openResource("/sector/7")), "UTF-8").equals("older sector");
        }
        Files.delete(target);
        assert MISSING.equals(reload(card).missingSystemFile(host));
        assert Files.readString(flash).equals("older sector");
        System.out.println("PASS user ROM, setup resume once, two fresh players, flash retained and ROM removal");
    }
}
