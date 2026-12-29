// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.ZodiacMedia;

/** Host check of the same scanner, SD installer and command used by the activity. */
public final class ZodiacImportCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) throws IOException {
        Path root = Paths.get(args[0]).toAbsolutePath();
        File bin = new File(args[1]);
        Path data = root.resolve("data");
        File cache = root.resolve("cache").toFile();
        Path source = root.resolve("game.zip");
        if (args.length == 3) {
            try (ZipFile zip = new ZipFile(source.toFile(), StandardCharsets.ISO_8859_1)) {
                List<ZipEntry> apps = ZodiacMedia.games(zip);
                check(apps.size() == 1);
                ZipEntry app = apps.get(0);
                try (InputStream in = zip.getInputStream(app)) {
                    check(args[2].equals(ZodiacMedia.title(in)));
                }
                ZodiacLaunch launch = new ZodiacLaunch(bin, cache, data.toFile(), null,
                    source.toFile(), app.getName(), true);
                check(launch.directory.toPath().equals(data.resolve("portable")));
                check(!launch.command.contains("--rom"));
                Files.write(root.resolve("command.txt"), launch.command, StandardCharsets.UTF_8);
                System.out.println("PASS portable ZIP launch " + args[2]);
            }
            return;
        }
        String entry;
        try (ZipFile zip = new ZipFile(source.toFile(), StandardCharsets.ISO_8859_1)) {
            List<ZipEntry> games = ZodiacMedia.games(zip);
            check(games.size() == 1);
            entry = games.get(0).getName();
            try (InputStream in = zip.getInputStream(games.get(0))) {
                check("Probe".equals(ZodiacMedia.title(in)));
            }
        }
        try (InputStream in = Files.newInputStream(root.resolve("plain.prc"))) {
            check("Probe".equals(ZodiacMedia.title(in)));
        }
        Path old = data.resolve("card/score");
        Path privateDb = data.resolve("ram/private.pdb");
        Files.createDirectories(old.getParent());
        Files.createDirectories(privateDb.getParent());
        Files.write(old, new byte[]{7});
        Files.write(privateDb, new byte[]{9});
        File marker = root.resolve("unused.txt").toFile();
        Files.write(marker.toPath(), new byte[]{1});
        ZodiacLaunch first = new ZodiacLaunch(bin, cache, data.toFile(), marker, source.toFile(), entry, true);
        Path portable = data.resolve("portable");
        check(first.directory.toPath().equals(portable));
        check(first.command.get(0).equals(new File(bin, "libzodiac_portable.so").getPath()));
        check(!first.command.contains("--rom") && !first.command.contains(marker.getPath()));
        check(first.command.contains("--install") && !Files.exists(portable.resolve("ram/private.pdb")));
        Path score = portable.resolve("card/score");
        check(Files.readAllBytes(score)[0] == 7);
        Files.write(score, new byte[]{8});
        Path asset = portable.resolve("card/PALM/Programs/Probe/pixel.bin");
        check(Arrays.equals(Files.readAllBytes(asset), new byte[]{-1, -1}));
        check(!Files.exists(portable.resolve("escaped.bin")));
        Path cardFile = portable.resolve("card/PALM/Programs/Probe/record");
        Files.write(cardFile, new byte[]{4});
        ZodiacLaunch again = new ZodiacLaunch(bin, cache, data.toFile(), marker, source.toFile(), entry, true);
        check(first.command.equals(again.command));
        check(Files.readAllBytes(score)[0] == 8 && Files.readAllBytes(old)[0] == 7);
        check(Files.readAllBytes(cardFile)[0] == 4 && Files.readAllBytes(privateDb)[0] == 9);
        ZodiacLaunch legacy = new ZodiacLaunch(bin, cache, data.toFile(), marker,
            root.resolve("plain.prc").toFile(), null, false);
        check(legacy.command.get(0).equals(new File(bin, "libzodiac_runner.so").getPath()));
        check(legacy.directory.equals(data.toFile()) && legacy.command.contains("--rom"));
        check(legacy.command.contains(marker.getPath()) && legacy.command.contains(privateDb.getParent().toString()));
        Path bad = root.resolve("linked");
        Files.createDirectories(bad);
        Files.createSymbolicLink(bad.resolve("card"), old.getParent());
        try {
            new ZodiacLaunch(bin, cache, bad.toFile(), marker, source.toFile(), entry, true);
            throw new AssertionError("Accepted a linked card");
        } catch (IOException expected) {
            check(!Files.exists(bad.resolve("portable")));
        }
        Path existing = root.resolve("existing");
        Path linked = existing.resolve("portable/card/PALM");
        Files.createDirectories(linked.getParent());
        Files.createSymbolicLink(linked, old.getParent());
        try {
            new ZodiacLaunch(bin, cache, existing.toFile(), marker, source.toFile(), entry, true);
            throw new AssertionError("Accepted a linked card subdirectory");
        } catch (IOException expected) {
            check(!Files.exists(old.resolveSibling("Programs")));
        }
        Files.write(root.resolve("command.txt"), again.command, StandardCharsets.UTF_8);
        System.out.println("PASS PRC, ZIP, PDB, SimpleInstaller, isolated card copy, reimport and runner choice");
    }
}
