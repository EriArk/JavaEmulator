// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import android.net.Uri;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.LeapsterMedia;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** Linux workflow with local Android stand-ins. Run portable, both and mame in that order. */
public final class ActivitySession {
    private static final LeapsterLibrary library = new LeapsterLibrary();
    private static final String core = System.getProperty("core");
    private static final Path root = Path.of(System.getProperty("library")).toAbsolutePath();
    private static final Path system = root.resolve("leapster/system");
    private static final Path bios = system.resolve("leapster/155-10072-a.bin");
    private static final Path second = system.resolve("leapster2/152-12659_m9.bin");
    private static final Path console = system.resolve("console/uni15.eeprom");
    private static final int[] pixels = new int[160 * 160];

    private static void install(Path input, LeapsterActivity context) throws Exception {
        Files.createDirectories(root);
        Path zip = root.resolve("generated.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("nested/diagnostic.LEAPSTER"));
            Files.copy(input.resolve("game.bin"), out);
            out.closeEntry();
        }
        assert LeapsterMedia.recognized(context, 2 << 20, 0x0134af49L);
        assert !LeapsterMedia.recognized(context, 0x9000, 0x970bd042L);
        assert LeapsterMedia.firmware(8 << 20, 0x57bde604L).equals(second.getFileName().toString());
        assert LeapsterMedia.firmware(2 << 20, 0xaf05e5a0L).equals(bios.getFileName().toString());
        try {
            library.installSystemFile(context, Uri.fromFile(input.resolve("first.bin").toFile()), "");
            throw new AssertionError("Unknown system image accepted by installer");
        } catch (IOException expected) {
            assert expected.getMessage().contains("BIOS");
        }
        ExternalLibrary.Item game = library.install(context, Uri.fromFile(zip.toFile()));
        assert game.platformId() == 53 && game.missingSystemFile(context) != null;
        assert game.getPath().equals(library.install(context, Uri.fromFile(input.resolve("game.bin").toFile())).getPath());
        assert library.read(context).size() == 1;
        HandheldActivity.installed = game.getPath().split("/")[1];
        Path data = root.resolve("leapster/data").resolve(HandheldActivity.installed);
        Files.createDirectories(data);
        Path marker = data.resolve("console-model");
        Files.createDirectories(second.getParent());
        Files.copy(input.resolve("second.bin"), second);
        assert game.missingSystemFile(context) == null;
        assert context.sessionData(HandheldActivity.installed).toPath().equals(data.resolve("leapster2"));
        Files.writeString(marker, "leapster");
        assert game.missingSystemFile(context) != null;
        Files.createDirectories(bios.getParent());
        Files.copy(input.resolve("first.bin"), bios);
        assert game.missingSystemFile(context) == null;
        Files.createDirectories(console.getParent());
        Files.write(console, new byte[512]);
        Files.writeString(data.resolve("slot.gamekingstate"), "previous state");
    }

    private static void switchModel(LeapsterActivity activity, String from, String to) {
        GameMenuDialog menu = new GameMenuDialog();
        activity.more(menu);
        menu.actions.get("Console model · " + from).run();
        menu.actions.get(to).run();
    }

    private static void play(LeapsterActivity activity, Path data) throws Exception {
        String dir = data.toString();
        boolean create = core.equals("portable");
        assert !activity.frame(pixels);
        assert activity.width() == 160 && activity.displayWidth() == 160 && activity.height() == 160;
        assert activity.usesStylus() && activity.directTouchFirst();
        if (!create) assert PocketCore.checkpoint(dir, false);
        activity.stylus(200, -10, true);
        activity.sendButton(8, true);
        activity.pauseCore(false);
        long start = System.nanoTime();
        for (;;) {
            assert activity.error() == null;
            if (activity.frame(pixels) && pixels[4] == 0xffffffaa && pixels[5] == 0xff000000 &&
                    pixels[80 * 160 + 75] == 0xff0000ff) break;
            if (System.nanoTime() - start > 2_000_000_000L) throw new AssertionError("Missing touch or button");
            Thread.sleep(3);
        }
        activity.pauseCore(true);
        activity.stylus(0, 0, false);
        activity.sendButton(8, false);
        if (create) assert PocketCore.checkpoint(dir, true);
        assert !activity.exited();
    }

    public static void main(String[] args) throws Exception {
        if (!ActivitySession.class.desiredAssertionStatus() || args.length != 1 || !core.matches("portable|both|mame"))
            throw new IllegalArgumentException("Use -ea, -Dcore, -Dlibrary and the generated directory");
        Path input = Path.of(args[0]);
        LeapsterActivity a = new LeapsterActivity();
        boolean create = core.equals("portable");
        if (create) install(input, a);
        String id = library.install(a, Uri.fromFile(input.resolve("game.bin").toFile())).getPath().split("/")[1];
        HandheldActivity.installed = id;
        Path data = root.resolve("leapster/data").resolve(id);
        Path marker = data.resolve("console-model");
        Path slot = data.resolve("slot.pocketstate");
        Path game = library.cart(a, id).toPath();
        assert Arrays.equals(Files.readAllBytes(game), Files.readAllBytes(input.resolve("game.bin")));
        assert Files.readString(marker).equals("leapster");
        byte[] before = create ? null : Files.readAllBytes(slot);
        byte[] privateSettings = Files.readAllBytes(console);
        assert GameKingGameActivity.usePortable("leapster", data.resolve("empty").toFile()) == create;
        a.onCreate(null);
        try {
            if (core.equals("mame")) {
                assert !a.portableCore();
                String expected = "leapster -skip_gameinfo -nothrottle -bios uni15 -rompath \"" + system
                        + "\" -nvram_directory \"" + data + "\" -cart \"" + game + "\"";
                assert GameKingCore.command.equals(expected);
                a.stylus(159, 120, true);
                assert GameKingCore.cell == 0x789f;
                a.stylus(0, 0, false);
                assert GameKingCore.cell == -1;
            } else {
                assert a.portableCore();
                String expected = "leapster\n" + bios + "\n" + game + "\n" + system.resolve("portable") + "\n";
                assert Files.readString(a.getFilesDir().toPath().resolve("leapster.portable")).equals(expected);
                play(a, data);
                switchModel(a, "Leapster", "Leapster 2");
            }
        } finally {
            a.stopCore();
        }
        if (!core.equals("mame")) {
            assert Files.readString(marker).equals("leapster2");
            assert !Files.exists(data.resolve("leapster/nvram"));
            Path other = data.resolve("leapster2");
            LeapsterActivity b = new LeapsterActivity();
            b.onCreate(null);
            try {
                assert b.portableCore();
                String expected = "leapster2\n" + second + "\n" + game + "\n" + system.resolve("portable") + "\n";
                assert Files.readString(b.getFilesDir().toPath().resolve("leapster2.portable")).equals(expected);
                assert !PocketCore.checkpoint(data.toString(), true);
                assert PocketCore.checkpoint(other.toString(), create);
                assert Files.size(other.resolve("slot.pocketstate")) == 17004464;
                switchModel(b, "Leapster 2", "Leapster");
            } finally {
                b.stopCore();
            }
            assert Files.readString(marker).equals("leapster");
            assert !Files.exists(other.resolve("leapster2/nvram"));
            assert !Files.exists(system.resolve("console/2xcip3_m9.eeprom"));
        }
        assert Files.size(slot) == 2324400;
        if (!create) assert Arrays.equals(before, Files.readAllBytes(slot));
        assert Files.readString(data.resolve("slot.gamekingstate")).equals("previous state");
        assert Arrays.equals(privateSettings, Files.readAllBytes(console));
        System.out.println("PASS " + core + " library, launch, controls, settings and slots");
    }
}
