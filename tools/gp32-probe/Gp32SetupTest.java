/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.util.Arrays;
import java.util.Locale;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Linux host checks. Only generated files inside a new directory. */
public final class Gp32SetupTest {
    private static final String BLANK = "ef9ada1a8298fb8b9927f141462270a47adc9b3b5a1fe202c196f7e1695b9105";
    private static final byte[] RAW = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0xea000000).putInt(0x0c000000).putInt(0x0c000040)
            .putInt(0x0c000040).putInt(0x0c000080).array();
    private static Path scratch;
    private static ExternalLibrary.PackageProvider provider;

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    private static final class Game {
        final Context context = new Context();
        final Path files, gp32, dir, game, metadata, data, saves;
        final String path, id;

        Game(String format) throws IOException {
            Path root = Files.createTempDirectory(scratch, "fixture-");
            files = Files.createDirectory(root.resolve("files"));
            context.root = Files.createDirectory(root.resolve("library")).toFile();
            gp32 = context.root.toPath().resolve("gp32");
            path = install(format);
            id = path.substring("gp32/".length());
            dir = gp32.resolve("packages").resolve(id);
            game = dir.resolve("game." + format);
            metadata = dir.resolve("card.properties");
            data = gp32.resolve("data");
            saves = data.resolve(id);
            check(path.equals("gp32/" + SourceIdentity.sha256(game.toFile())), "installed identity");
        }

        String install(String format) throws IOException {
            Path input = Files.write(files.getParent().resolve("raw." + format), RAW);
            return provider.install(context, Uri.fromFile(input.toFile())).getPath();
        }

        boolean eligible() throws IOException { return provider.canCreateSaveCard(context, path); }

        void reservationRefused() throws IOException {
            try (Closeable unexpected = provider.reserveSaveData(context)) {
                throw new AssertionError("reserved saves while busy");
            } catch (IOException expected) { /* refused */ }
        }

        void refused(String item) throws IOException {
            check(!provider.canCreateSaveCard(context, item), "offered setup for " + item);
            try {
                provider.createSaveCard(context, item);
                throw new AssertionError("accepted setup for " + item);
            } catch (IOException expected) { /* refused */ }
        }

        void create() throws IOException {
            provider.createSaveCard(context, path);
            Path card = saves.resolve(Gp32SaveCard.NAME);
            check(BLANK.equals(SourceIdentity.sha256(card.toFile())), "wrong image");
            refused(path);
            check(saves.toFile().list().length == 1 && BLANK.equals(SourceIdentity.sha256(card.toFile())),
                    "changed card on retry");
        }

        Gp32GameActivity launch(boolean reject) {
            Gp32GameActivity activity = new Gp32GameActivity();
            activity.root = context.root;
            activity.reject = reject;
            activity.getIntent().putExtra("installed", id);
            activity.onCreate(null);
            return activity;
        }
    }

    private static void beforeLaunch() throws IOException {
        for (String format : new String[]{"gxb", "fxe"}) {
            Game g = new Game(format);
            if ("fxe".equals(format)) {
                check(g.path.equals(g.install("gxb")) && Files.isRegularFile(g.game)
                        && Files.notExists(g.dir.resolve("game.gxb")), "alias changed the installation");
                Files.createDirectory(g.data);
            }
            byte[] original = Files.readAllBytes(g.metadata);
            check(g.eligible() && Files.notExists(g.saves) && Files.exists(g.data) == "fxe".equals(format)
                    && g.files.toFile().list().length == 0,
                    "hint created files");
            g.create();
            check(Arrays.equals(original, Files.readAllBytes(g.metadata))
                    && Arrays.equals(RAW, Files.readAllBytes(g.game)), "installation changed");
        }
    }

    private static void invalid() throws IOException {
        Game g = new Game("gxb");
        for (String path : new String[]{null, "", g.id, "gp32/" + g.id.toUpperCase(Locale.ROOT),
                "gp32/../gp32/" + g.id, g.path + "/", g.path + "0", g.path.substring(0, 68),
                "gp2x/" + g.id}) g.refused(path);
        check(g.eligible(), "valid input unavailable");
        StoragePaths.online = false;
        g.refused(g.path);
        StoragePaths.online = true;
        StoragePaths.moving = true;
        g.refused(g.path);
        StoragePaths.moving = false;
        byte[] altered = RAW.clone();
        altered[63] = 42;
        Files.write(g.game, altered);
        g.refused(g.path);
        check(Arrays.equals(altered, Files.readAllBytes(g.game)), "repaired hash mismatch");
        Files.write(g.game, RAW);
        for (String format : new String[]{"bin", "smc", "fpk", "fxe", "other"}) {
            Files.writeString(g.metadata, "format=" + format);
            if (!format.equals("fxe")) Files.write(g.dir.resolve("game." + format), RAW);
            g.refused(g.path);
        }
        Files.writeString(g.metadata, "format=gxb\nbad=\\uXXXX");
        g.refused(g.path);
        check(Files.notExists(g.data), "invalid item created data");

        // Force a matching ID for non-raw bytes under the accepted extension.
        Game f = new Game("fxe");
        Files.write(f.game, new byte[64]);
        String id = SourceIdentity.sha256(f.game.toFile());
        Files.move(f.dir, f.dir.resolveSibling(id));
        f.refused("gp32/" + id);
        check(Files.notExists(f.data), "non-raw FXE created data");
    }

    private static void preserve() throws IOException {
        for (String name : new String[]{"slot.gp32st", "slot.gp32portable", "card.smc",
                "card.portable.smc", Gp32SaveCard.NAME, ".unfinished"}) {
            Game g = new Game("gxb");
            Files.createDirectories(g.saves);
            check(g.eligible(), "empty directory refused");
            Path old = Files.write(g.saves.resolve(name), RAW);
            g.refused(g.path);
            check(Arrays.equals(RAW, Files.readAllBytes(old)) && g.saves.toFile().list().length == 1,
                    "changed " + name);
        }
        for (String suffix : new String[]{".bak", ".new"}) {
            Game g = new Game("gxb");
            byte[] original = Files.readAllBytes(g.metadata);
            Path extra = Files.write(g.dir.resolve("card.properties" + suffix), RAW);
            g.refused(g.path);
            check(Files.notExists(g.data) && Arrays.equals(RAW, Files.readAllBytes(extra))
                    && Arrays.equals(original, Files.readAllBytes(g.metadata)), "metadata recovery");
        }
    }

    private static void aliases() throws IOException {
        Game g = new Game("gxb");
        Files.createDirectories(g.saves);
        for (Path path : new Path[]{g.metadata, g.game, g.dir, g.dir.getParent(), g.data, g.saves,
                g.gp32, g.context.root.toPath()}) {
            Path other = Files.move(path, path.resolveSibling("other"));
            Files.createSymbolicLink(path, other);
            g.refused(g.path);
            check(Files.readSymbolicLink(path).equals(other) && g.saves.toFile().list().length == 0,
                    "followed alias " + path);
            Files.delete(path);
            Files.move(other, path);
        }
        Files.createLink(g.dir.resolve("link"), g.game);
        g.refused(g.path);
        Game missing = new Game("gxb");
        Path target = Files.createDirectory(missing.gp32.resolve("elsewhere"));
        Files.createSymbolicLink(missing.data, target);
        missing.refused(missing.path);
        check(target.toFile().list().length == 0, "created ID under aliased data");
        Game dangling = new Game("gxb");
        Files.createDirectory(dangling.data);
        Path absent = dangling.gp32.resolve("missing");
        Files.createSymbolicLink(dangling.saves, absent);
        dangling.refused(dangling.path);
        check(Files.isSymbolicLink(dangling.saves) && Files.notExists(absent), "repaired dangling link");
    }

    private static void contender(Game g, boolean busy) throws Exception {
        Process child = new ProcessBuilder("python3", "-B", "-S", "tools/gp32-probe/setup_host.py",
                "--lock", g.files.resolve("gp32-homebrew.lock").toString())
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        try (BufferedReader reply = new BufferedReader(new InputStreamReader(child.getInputStream()))) {
            check((busy ? "busy" : "held").equals(reply.readLine()), "external lock state");
            if (!busy) {
                g.refused(g.path);
                g.reservationRefused();
                check(g.launch(false).failed && Files.notExists(g.data), "launch wrote during setup");
            }
        } finally {
            child.getOutputStream().close();
            check(child.waitFor() == 0, "lock contender failed");
        }
    }

    private static void sessions() throws Exception {
        Game g = new Game("fxe");
        Runnable verifyBusy = () -> {
            try {
                g.refused(g.path);
                g.reservationRefused();
            } catch (IOException e) { throw new AssertionError(e); }
        };
        Gp32Core.onStart = Gp32Core.onStop = verifyBusy;
        try (Closeable guard = provider.reserveSaveData(g.context)) {
            check(guard != null, "missing portable reservation");
            verifyBusy.run();
            check(g.launch(false).failed && Files.notExists(g.data), "launch during reservation");
            contender(g, true); // A rejected same-process attempt must not drop the kernel lock.
        }
        contender(g, false);
        Gp32GameActivity first = g.launch(false);
        check(first.started, "first launch refused");
        verifyBusy.run();
        contender(g, true);
        Gp32GameActivity second = g.launch(false);
        check(!first.started && second.started, "previous activity still owns lock");
        first.finish();
        verifyBusy.run();
        second.finish();
        check(g.eligible() && g.saves.toFile().list().length == 0, "ordinary launch created media");
        Gp32Core.startResult = false;
        check(g.launch(false).failed && g.eligible(), "failed start retained lock");
        Gp32Core.startResult = true;
        Gp32Core.onStart = () -> { throw new UnsatisfiedLinkError("test"); };
        check(g.launch(false).failed && g.eligible(), "link failure retained lock");
        Gp32Core.onStart = verifyBusy;
        check(!g.launch(true).started && g.eligible(), "rejected session retained lock");
        g.create();
        Gp32Core.onStart = Gp32Core.onStop = () -> {};
        Game raw = new Game("gxb");
        Gp32GameActivity active = raw.launch(false);
        check(active.started, "GXB launch refused");
        raw.refused(raw.path);
        raw.reservationRefused();
        active.finish();
        check(raw.eligible(), "GXB lock retained");
    }

    private static void rawCardSession() throws IOException {
        Game g = new Game("fxe");
        // Only the activity and provider route on this extension. The host core is a double.
        Files.move(g.game, g.dir.resolve("game.smc"));
        Files.writeString(g.metadata, "format=smc");
        g.refused(g.path);
        try (Closeable reservation = provider.reserveSaveData(g.context)) {
            check(reservation != null && g.launch(false).failed && Files.notExists(g.data),
                    "raw card launch bypassed the save reservation");
        }
        Gp32GameActivity activity = g.launch(false);
        check(activity.started, "raw card start after reservation");
        g.reservationRefused();
        activity.finish();
        try (Closeable next = provider.reserveSaveData(g.context)) {
            check(next != null && g.saves.toFile().list().length == 0, "raw card stop retained the lock or created media");
        }
    }

    private static void unaffected(String format) throws IOException {
        Game g = new Game("fxe");
        if (!BuildConfig.GP32_PORTABLE) check(provider.reserveSaveData(g.context) == null, "legacy reservation");
        if (!format.equals("fxe")) {
            Files.move(g.game, g.dir.resolve("game." + format));
            Files.writeString(g.metadata, "format=" + format);
        }
        g.refused(g.path);
        try (Gp32SaveLock ignored = Gp32SaveLock.acquire(g.context)) {
            Gp32GameActivity activity = g.launch(false);
            check(activity.started, "unrelated launch took homebrew lock");
            activity.finish();
        }
        check(g.saves.toFile().list().length == 0, "unrelated launch created media");
    }

    public static void main(String[] args) throws Exception {
        scratch = Files.createDirectory(Paths.get(args[0]).toAbsolutePath());
        provider = ExternalLibrary.packageProvider(9);
        if (!BuildConfig.GP32_PORTABLE) {
            unaffected("fxe");
            unaffected("smc");
            System.out.println("Legacy FXE exclusion passed");
            return;
        }
        beforeLaunch();
        invalid();
        preserve();
        aliases();
        sessions();
        rawCardSession();
        unaffected("bin");
        System.out.println("GP32 setup, identity, preservation, paths, contention and lifecycle passed");
    }
}
