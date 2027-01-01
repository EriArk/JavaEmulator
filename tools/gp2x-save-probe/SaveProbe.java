// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.zip.CRC32;

final class SaveProbe {
    private final Path root, work;
    private final Properties meta = new Properties();
    private File source;

    private SaveProbe(Path root) throws IOException {
        this.root = root;
        work = Files.createTempDirectory(root, "run-");
        game("gp2x");
    }

    private static void expect(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private void game(String machine) throws IOException {
        meta.setProperty("machine", machine);
        meta.setProperty("entry", machine.equals("wiz") ? "Demo/start.gpe" : "Demo/demo.gpe");
        meta.setProperty("archive", "true");
        source(machine + ".zip");
    }

    private void source(String name) throws IOException {
        source = root.resolve(name).toFile();
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source.toPath()));
            StringBuilder id = new StringBuilder();
            for (byte b : hash) id.append(String.format("%02x", b));
            meta.setProperty("archiveSha256", id.toString());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private Path copy(String fixture) throws IOException {
        Path saves = Files.createTempDirectory(work, fixture);
        Files.copy(root.resolve(fixture + "/sd.qcow2"), saves.resolve("sd.qcow2"));
        return saves;
    }

    private static int crc(byte[] data, int n) {
        CRC32 crc = new CRC32();
        crc.update(data, 0, n);
        return (int)crc.getValue();
    }

    private static byte[] field(ByteBuffer b) {
        byte[] value = new byte[b.getInt()];
        b.get(value);
        return value;
    }

    private void check(Path saves, String marker) throws IOException {
        File image = Gp2xProgram.create(source, meta, work.toFile());
        byte[] pack = Files.readAllBytes(image.toPath());
        expect(Gp2xLegacySaves.prepare(saves, source, meta, image), "Ignored the card");
        byte[] data = Files.readAllBytes(saves.resolve("gph.files"));
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        expect(b.getInt() == 0x31465347 && b.getInt() == pack[4] &&
                b.getInt() == crc(pack, pack.length) && b.getInt() == 3, "Wrong GSF1 header");
        Map<String, byte[]> actual = new HashMap<>();
        for (int i = 0; i < 3; i++) actual.put(new String(field(b), StandardCharsets.UTF_8), field(b));
        expect(b.getInt() == crc(data, data.length - 4) && !b.hasRemaining(), "Wrong file CRC");
        expect(Arrays.equals(actual.get("marker"), marker.getBytes(StandardCharsets.US_ASCII)), "Wrong save");
        expect(actual.get("flag").length == 0, "Missing empty flag");
        byte[] nested = new byte[256 * 33];
        for (int i = 0; i < nested.length; i++) nested[i] = (byte)i;
        expect(Arrays.equals(actual.get("profile/ä.sav"), nested), "Wrong nested file");
    }

    private static Map<String, byte[]> contents(Path path) throws IOException {
        Map<String, byte[]> result = new HashMap<>();
        for (File file : path.toFile().listFiles()) {
            Path p = file.toPath();
            result.put(file.getName(), Files.isSymbolicLink(p) ?
                    Files.readSymbolicLink(p).toString().getBytes(StandardCharsets.UTF_8) : Files.readAllBytes(p));
        }
        return result;
    }

    private static void unchanged(Path saves, Map<String, byte[]> before) throws IOException {
        Map<String, byte[]> after = contents(saves);
        expect(before.keySet().equals(after.keySet()), "Files added or removed");
        for (String name : before.keySet())
            expect(Arrays.equals(before.get(name), after.get(name)), "Changed " + name);
    }

    private void reject(Path saves, String reason) throws IOException {
        Map<String, byte[]> before = contents(saves);
        try {
            Gp2xPortable player = new Gp2xPortable(work.toFile(), source, meta, saves.toFile());
            player.close();
            throw new AssertionError("Unexpectedly accepted " + saves);
        } catch (IOException e) {
            if (!e.getMessage().contains(reason)) throw new AssertionError("Expected " + reason + " for " + saves, e);
        }
        unchanged(saves, before);
    }

    private void valid() throws Exception {
        for (String machine : new String[]{"gp2x", "wiz", "caanoo"}) {
            game(machine);
            Path saves = copy("good");
            check(saves, "cccc");
            expect(Arrays.equals(Files.readAllBytes(saves.resolve("sd.qcow2")),
                    Files.readAllBytes(root.resolve("good/sd.qcow2"))), "Changed snapshot");
            Map<String, byte[]> before = contents(saves);
            check(saves, "cccc");
            unchanged(saves, before);
        }
        game("gp2x");
        check(copy("small-block"), "old!");
        source("raw.gpe");
        meta.remove("archive");
        meta.setProperty("entry", "game.gpe");
        check(copy("raw"), "old!");
        System.out.println("All three models, snapshot divergence, cold reopen, 1/4 KiB, ZIP, launcher and raw passed");
    }

    private void invalid() throws Exception {
        for (String name : new String[]{"backing", "external", "dirty-qcow", "wrong-size",
                "compressed", "alias", "bad-offset", "truncated"}) reject(copy(name), "QCOW2");
        for (String name : new String[]{"bad-super", "bad-group"}) reject(copy(name), "ext4");
        for (String name : new String[]{"link", "hardlink", "outside", "unsafe", "opaque", "whiteout"})
            reject(copy(name), "overlay");
        for (String name : new String[]{"too-large", "too-many"}) reject(copy(name), "limits");
        reject(copy("program"), "conflicts");
        reject(copy("empty"), "QEMU checkpoint");
        System.out.println("Malformed images, unsupported files, overlay, limits and checkpoint-only cases passed");
    }

    private void journal() throws Exception {
        for (String machine : new String[]{"gp2x", "wiz", "caanoo"}) {
            game(machine);
            Path saves = copy("dirty");
            check(saves, "new!");
            Map<String, byte[]> before = contents(saves);
            byte[] original = Files.readAllBytes(root.resolve("dirty/sd.qcow2"));
            expect(Arrays.equals(original, before.get("sd.qcow2")), "Changed legacy card");
            expect(Arrays.equals(MessageDigest.getInstance("SHA-256").digest(original),
                    before.get("gph.legacy")), "Receipt does not match the unmodified original");
            check(saves, "new!");
            unchanged(saves, before);
        }
        System.out.println("Three GamePark players recovered committed data with the original card intact");
    }

    private void empty() throws Exception {
        game("caanoo");
        Path saves = copy("empty");
        File image = Gp2xProgram.create(source, meta, work.toFile());
        Map<String, byte[]> before = contents(saves);
        byte[] digest;
        try {
            Gp2xLegacySaves.prepare(saves, source, meta, image);
            throw new AssertionError("Started without asking");
        } catch (Gp2xLegacySaves.EmptyCard e) {
            digest = e.digest;
        }
        unchanged(saves, before);
        byte[] stale = digest.clone();
        stale[0] ^= 1;
        try {
            Gp2xLegacySaves.prepareGame(saves, source, meta, image, stale);
            throw new AssertionError("Accepted stale confirmation");
        } catch (IOException e) {
            expect(e.getMessage().contains("changed"), e.getMessage());
        }
        unchanged(saves, before);
        expect(Gp2xLegacySaves.prepareGame(saves, source, meta, image, digest), "Could not start fresh");
        Map<String, byte[]> after = contents(saves);
        expect(Arrays.equals(before.get("sd.qcow2"), after.get("sd.qcow2")), "Changed the checkpoint");
        expect(Arrays.equals(after.get("gph.legacy"), digest), "Wrong empty-card receipt");
        byte[] data = after.get("gph.files");
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        expect(data.length == 20 && b.getInt(0) == 0x31465347 && b.getInt(12) == 0 &&
                b.getInt(16) == crc(data, 16), "Wrong empty GSF1");
        expect(Gp2xLegacySaves.prepare(saves, source, meta, image), "Asked again on restart");
        unchanged(saves, after);
        System.out.println("Empty card cancellation, stale confirmation, start and reopen passed");
    }

    private void conflicts() throws Exception {
        Path standalone = Files.createTempDirectory(work, "standalone");
        Files.write(standalone.resolve("gph.files"), new byte[]{1});
        Files.write(standalone.resolve("slot.gphstate"), new byte[]{2});
        Map<String, byte[]> original = contents(standalone);
        File image = Gp2xProgram.create(source, meta, work.toFile());
        expect(!Gp2xLegacySaves.prepare(standalone, source, meta, image, null), "Unexpected transfer");
        unchanged(standalone, original);
        Path busy = copy("good");
        try (FileChannel channel = FileChannel.open(busy.resolve("sd.qcow2"));
             FileLock lock = channel.lock(0, Long.MAX_VALUE, true)) {
            expect(lock.isValid(), "Missing test lock");
            reject(busy, "already in use");
        }
        for (String name : new String[]{"gph.files", "slot.gphstate", "sd.new", "gph.legacy"}) {
            Path saves = copy("good");
            Files.write(saves.resolve(name), new byte[]{42});
            reject(saves, name.startsWith("sd.") || name.equals("gph.legacy") ? "Incomplete" : "matching import");
        }
        for (String name : new String[]{"gph.files", "slot.gphstate", "sd.qcow2", "gph.legacy"}) {
            Path saves = name.equals("sd.qcow2") ? Files.createTempDirectory(work, "link") : copy("good");
            Files.createSymbolicLink(saves.resolve(name), Paths.get("missing"));
            reject(saves, "Links");
        }
        Path saved = copy("good");
        check(saved, "cccc");
        Path card = saved.resolve("sd.qcow2");
        byte[] changed = Files.readAllBytes(card);
        changed[changed.length - 1] ^= 1;
        Files.write(card, changed);
        reject(saved, "changed after import");
        Path partial = copy("good");
        Files.copy(saved.resolve("gph.legacy"), partial.resolve("gph.legacy"));
        reject(partial, "Incomplete");
        Path damaged = copy("good");
        Files.copy(saved.resolve("gph.files"), damaged.resolve("gph.files"));
        Files.write(damaged.resolve("gph.legacy"), new byte[]{1});
        reject(damaged, "Incomplete");
        Path missing = Files.createTempDirectory(work, "missing-card");
        Files.copy(saved.resolve("gph.files"), missing.resolve("gph.files"));
        Files.copy(saved.resolve("gph.legacy"), missing.resolve("gph.legacy"));
        reject(missing, "Incomplete");
        meta.remove("archiveSha256");
        reject(copy("good"), "Cannot verify");
        meta.setProperty("archiveSha256", String.format("%064d", 0));
        reject(copy("good"), "does not match");
        System.out.println("Standalone conflicts, interrupted transfers, links, package mismatch and changed card passed");
    }

    private static void state(Gp2xPortable player, boolean save, String expected) throws Exception {
        ArrayBlockingQueue<String> result = new ArrayBlockingQueue<>(1);
        player.checkpoint(save, message -> result.add(message == null ? "ok" : message));
        String message = result.poll(3, TimeUnit.SECONDS);
        expect(message != null && message.contains(expected), "Checkpoint result " + message);
    }

    private void nativeTest(String machine) throws Exception {
        game(machine);
        Path saves = copy("good");
        for (int run = 0; run < 2; run++) {
            Gp2xPortable player = new Gp2xPortable(work.toFile(), source, meta, saves.toFile());
            try {
                if (run == 0) state(player, false, "QEMU");
                player.pause(false);
                int[] screen = new int[320 * 240];
                for (int i = 0; i < 150 && !player.frame(screen); i++) Thread.sleep(5);
                player.pause(true);
                expect(screen[0] == 0xff00ff00 && screen[screen.length-1] == screen[0], "Save was not visible");
                state(player, run == 0, "ok");
            } finally {
                player.close();
            }
            check(saves, "ok");
            expect(Arrays.equals(Files.readAllBytes(saves.resolve("sd.qcow2")),
                    Files.readAllBytes(root.resolve("good/sd.qcow2"))), "Changed card or checkpoint");
        }
        byte[] bad = Files.readAllBytes(saves.resolve("gph.files"));
        bad[bad.length - 1] ^= 1;
        Files.write(saves.resolve("gph.files"), bad);
        reject(saves, "Cannot read saved game files");
        System.out.println(machine + " native import, guest write, standalone state, cold reopen and damaged save passed");
    }

    public static void main(String[] args) throws Exception {
        SaveProbe test = new SaveProbe(Paths.get(args[0]));
        switch (args[1]) {
            case "valid": test.valid(); break;
            case "journal": test.journal(); break;
            case "empty": test.empty(); break;
            case "invalid": test.invalid(); break;
            case "conflicts": test.conflicts(); break;
            case "recovered":
                test.check(Paths.get(args[2]), "new!");
                System.out.println("Read the committed journal bytes after offline recovery");
                break;
            default: test.nativeTest(args[1]);
        }
    }
}
