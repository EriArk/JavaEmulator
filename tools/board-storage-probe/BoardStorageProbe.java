// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.webkit.JsPromptResult;
import io.github.eriark.abyssme.thumby.ThumbyColorActivity;
import io.github.eriark.abyssme.thumby.ThumbyGameActivity;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Linux JVM probe. The Android stand-ins in check.py expose the real host callbacks. */
public final class BoardStorageProbe {
    private static final String ID = "a".repeat(64);
    private static int checks, failures;
    private final boolean original;
    private final String engine, index, route, command;
    private final int last;
    private final Path flash;
    private PackagedWebActivity host;

    private BoardStorageProbe(boolean original) throws IOException {
        this.original = original;
        engine = original ? "thumby" : "thumby_color";
        index = original ? "/game.json" : "/sectors.json";
        route = original ? "/disk/" : "/sector/";
        command = original ? "thumby-write" : "board-sector";
        last = original ? 351 : 4095;
        Path root = Path.of("library", engine);
        flash = root.resolve("data/" + ID + (original ? "/flash-v1" : "/flash"));
        Path card = Files.createDirectories(root.resolve("packages/" + ID));
        if (original) {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(card.resolve("game.zip")))) {
                zip.putNextEntry(new ZipEntry("Test/Test.py"));
            }
        } else {
            Files.writeString(card.resolve("card.properties"), "board=rp2350\n");
        }
    }

    private void check(boolean ok, String label) {
        checks++;
        if (!ok) {
            failures++;
            System.err.println(engine + " failed " + label);
        }
    }

    private byte[] read(String path) throws IOException {
        try (InputStream stream = host.openResource(path)) {
            return stream.readAllBytes();
        }
    }

    private String launch() throws Exception {
        if (host != null) host.closeGame();
        host = original ? new ThumbyGameActivity() : new ThumbyColorActivity();
        host.openGame(ID);
        return new String(read(index), StandardCharsets.US_ASCII);
    }

    private String prompt(int sector, byte[] value) {
        JsPromptResult result = new JsPromptResult();
        String payload = sector + ":" + Base64.getEncoder().encodeToString(value);
        if (!host.gamePrompt(command, payload, result)) throw new AssertionError(command);
        return result.reply;
    }

    private boolean blocked(String path) {
        try { read(path); return false; }
        catch (IOException expected) { return true; }
    }

    private void exercise() throws Exception {
        byte[] old = new byte[4096], next = new byte[4096], partial = new byte[37];
        for (int i = 0; i < old.length; i++) old[i] = (byte) (17 * i + i / 256);
        Arrays.fill(next, (byte) 0x5a);
        String one = "[" + last + "]";
        Path sector = flash.resolve("" + last);
        Path backup = flash.resolve(last + ".bak");
        Path orphan = flash.resolve("2.new");
        check(launch().equals("[]"), "empty first launch");
        check("ok".equals(prompt(last, old)) && Arrays.equals(old, Files.readAllBytes(sector)), "write");
        check("".equals(prompt(last, partial)) && "".equals(prompt(last + 1, old))
                && Arrays.equals(old, Files.readAllBytes(sector)), "invalid writes");

        Files.move(sector, backup);
        Files.write(orphan, partial);
        Files.write(flash.resolve((last + 1) + ".bak"), next);
        check(launch().equals(one) && Arrays.equals(old, read(route + last)), "backup-only restore");
        check("ok".equals(prompt(last, next)) && launch().equals(one)
                && Arrays.equals(next, read(route + last)), "new value after recovery");
        Files.write(backup, old);
        Files.write(sector, partial);
        check(launch().equals(one) && Arrays.equals(old, read(route + last)), "interrupted replacement");
        check("ok".equals(prompt(last, next)) && Arrays.equals(next, read(route + last)), "retry");
        Files.write(backup, partial);
        boolean refused;
        try { launch(); refused = blocked(route + last); }
        catch (IOException expected) { refused = true; }
        check(refused && Arrays.equals(next, Files.readAllBytes(sector))
                && Arrays.equals(partial, Files.readAllBytes(backup)), "damaged backup kept apart");
        Files.deleteIfExists(backup);
        Files.write(sector, next);

        check(launch().equals(one), "index before removal");
        Files.delete(sector);
        check(blocked(route + last), "missing indexed sector");
        Files.write(sector, old);
        var permissions = Files.getPosixFilePermissions(flash);
        try {
            Files.setPosixFilePermissions(flash, PosixFilePermissions.fromString("r-x------"));
            if (Files.isWritable(flash)) throw new AssertionError("Use an unprivileged account");
            check("".equals(prompt(last, next)) && Arrays.equals(old, Files.readAllBytes(sector)),
                    "denied write retains bytes");
            if (!original) check("".equals(prompt(last, new byte[0])) && Files.exists(sector),
                    "denied delete reported");
            Files.setPosixFilePermissions(flash, PosixFilePermissions.fromString("--x------"));
            try { launch(); refused = false; }
            catch (IOException expected) { refused = true; }
            check(refused, "unreadable index");
        } finally {
            Files.setPosixFilePermissions(flash, permissions);
        }
        check(launch().equals(one) && Arrays.equals(old, read(route + last)), "fresh host after denied access");
        if (!original) {
            Files.move(sector, backup);
            check("ok".equals(prompt(last, new byte[0])) && launch().equals("[]")
                    && blocked(route + last), "delete restored sector");
        }
        check(Arrays.equals(partial, Files.readAllBytes(orphan))
                && Arrays.equals(next, Files.readAllBytes(flash.resolve((last + 1) + ".bak"))),
                "uncommitted and unrelated files unchanged");
        host.closeGame();
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectory(Path.of("library"));
        new BoardStorageProbe(false).exercise();
        new BoardStorageProbe(true).exercise();
        System.out.println(checks + " checks, " + failures + " failures");
        if (failures != 0) System.exit(1);
    }
}
