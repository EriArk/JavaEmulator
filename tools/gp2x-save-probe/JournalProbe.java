// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

/** Linux JNI startup check for journal_cases.py. No offline recovery hook. */
final class JournalProbe {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) out.append(String.format("%02x", b));
        return out.toString();
    }

    private static int colour(String marker) {
        switch (marker) {
            case "old!": return 0xff0000ff;
            case "new!": return 0xff00ff00;
            case "cccc": return 0xffffff00;
            default: throw new AssertionError("Unexpected successful launch for " + marker);
        }
    }

    private static void display(Gp2xPortable player, String marker) throws InterruptedException {
        int expected = colour(marker);
        int[] pixels = new int[320 * 240];
        player.pause(false);
        boolean frame = false;
        for (int i = 0; i < 200 && !frame; i++) {
            frame = player.frame(pixels);
            if (!frame) Thread.sleep(5);
        }
        player.pause(true);
        check(frame, "No Caanoo frame");
        for (int pixel : pixels) {
            if (pixel != expected)
                throw new AssertionError("Expected " + marker + ", saw ARGB " + Integer.toHexString(pixel));
        }
    }

    // Resolve the four-argument API only in replay mode so the same source
    // also compiles against 192ad9f2. Never pass a recovery callback here.
    private static void prepareAgain(Path saves, File source, Properties meta, Path cache) throws Exception {
        File image = Gp2xProgram.create(source, meta, cache.toFile());
        try {
            Object imported = Gp2xLegacySaves.class.getDeclaredMethod("prepare",
                    Path.class, File.class, Properties.class, File.class).invoke(null, saves, source, meta, image);
            check(Boolean.TRUE.equals(imported), "Virtual SD ignored on second preparation");
        } finally {
            Files.delete(image.toPath());
        }
    }

    private static void run(Path root, Path work, String[] row, boolean baseline) throws Exception {
        String name = row[0], pkg = row[1];
        check(name.matches("[a-z0-9-]+") && ("caanoo.zip".equals(pkg) || "caanoo.gpe".equals(pkg)),
                "Expected a generated Caanoo case");
        String expected = baseline && row[3].equals("1") ? "pending" : row[9];
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        File source = root.resolve(pkg).toFile();
        String id = hex(sha.digest(Files.readAllBytes(source.toPath())));
        Properties meta = new Properties();
        meta.setProperty("machine", "caanoo");
        meta.setProperty("entry", pkg.endsWith(".zip") ? "Demo/demo.gpe" : "game.gpe");
        if (pkg.endsWith(".zip")) meta.setProperty("archive", "true");
        meta.setProperty("archiveSha256", id);
        Path original = root.resolve(name).resolve("sd.qcow2");
        byte[] bytes = Files.readAllBytes(original);
        byte[] hash = sha.digest(bytes);
        check(hex(hash).equals(row[10]), "Changed fixture " + name);
        Path saves = Files.createDirectory(work.resolve(id));
        Path card = Files.write(saves.resolve("sd.qcow2"), bytes, StandardOpenOption.CREATE_NEW);
        Path receipt = saves.resolve("gph.legacy"), files = saves.resolve("gph.files");
        byte[] first = null;
        for (int pass = 0; pass < 2; pass++) {
            Gp2xPortable player;
            try {
                player = new Gp2xPortable(work.toFile(), source, meta, saves.toFile());
            } catch (IOException error) {
                String message = error.getMessage();
                boolean refused = expected.equals("pending") && message.contains("journal recovery")
                        || expected.equals("empty") && message.contains("QEMU checkpoint")
                        || expected.equals("reject") && (message.contains("journal could not be verified")
                        || message.contains("Invalid or unsupported ext4"));
                if (!refused || pass != 0) throw new AssertionError(name + " expected " + expected, error);
                check(saves.toFile().list().length == 1 && Arrays.equals(bytes, Files.readAllBytes(card)),
                        "Refusal changed " + name);
                System.out.println(name + " refused unchanged: " + message);
                break;
            }
            try {
                display(player, expected);
            } finally {
                player.close();
            }
            check(Arrays.equals(bytes, Files.readAllBytes(card)), "Changed virtual SD " + name);
            check(Arrays.equals(hash, Files.readAllBytes(receipt)), "Wrong receipt " + name);
            byte[] current = Files.readAllBytes(files);
            if (pass == 0) {
                first = current;
                // Exercise real startup first. A pre-populated receipt would
                // hide the journal recovery path in the player constructor.
                if (!baseline) prepareAgain(saves, source, meta, work);
            } else check(Arrays.equals(first, current), "Changed saves after reopening " + name);
        }
        check(Arrays.equals(bytes, Files.readAllBytes(original)), "Changed input " + name);
        if (first != null) {
            System.out.printf("%s %s ARGB=%08x twice, matching receipt and unchanged card%n",
                    name, expected, colour(expected));
            Files.delete(receipt);
            Files.delete(files);
        }
        Files.delete(card);
        Files.delete(saves);
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3 || !(args[2].equals("baseline") || args[2].equals("replay")))
            throw new IllegalArgumentException("Expected cases new-work baseline|replay [case ...]");
        Path root = Paths.get(args[0]), work = Files.createDirectory(Paths.get(args[1]));
        Set<String> selected = new HashSet<>(Arrays.asList(args).subList(3, args.length));
        int count = 0;
        for (String line : Files.readAllLines(root.resolve("cases.tsv"))) {
            String[] row = line.split("\t");
            if (row[0].equals("case") || (args.length > 3 && !selected.remove(row[0]))) continue;
            run(root, work, row, args[2].equals("baseline"));
            count++;
        }
        check(count > 0 && selected.isEmpty(), "Missing cases " + selected);
        System.out.println(args[2] + " passed " + count + " Caanoo cases");
    }
}
