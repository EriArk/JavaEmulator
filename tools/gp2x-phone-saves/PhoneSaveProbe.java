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
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.CRC32;

import static io.github.eriark.abyssme.gp2x.PhoneGame.*;

/** Read the result independently and check that refusals never modify the test library. */
final class PhoneSaveProbe {
    private final Path root;
    private int passed;

    private PhoneSaveProbe(Path root) { this.root = root; }

    private static void check(boolean test, String reason) {
        if (!test) throw new AssertionError(reason);
    }

    private static Map<String, String> snapshot(Path base) throws Exception {
        Map<String, String> result = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(base)) {
            for (Path file : (Iterable<Path>)paths::iterator) {
                String content = Files.isSymbolicLink(file) ? "link " + Files.readSymbolicLink(file) :
                        Files.isDirectory(file) ? "directory" : hex(sha(Files.readAllBytes(file)));
                result.put(base.relativize(file).toString(), content);
            }
        }
        return result;
    }

    private static String text(ByteBuffer buf) {
        byte[] data = new byte[buf.getInt()];
        buf.get(data);
        return new String(data, StandardCharsets.UTF_8);
    }

    private static void trailer(byte[] raw) {
        CRC32 crc = new CRC32();
        crc.update(raw, 0, raw.length - 4);
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).putInt(raw.length - 4, (int)crc.getValue());
    }

    private static byte[] verify(PhoneGame game, String score) throws Exception {
        byte[] sd = Files.readAllBytes(game.sd);
        check(Arrays.equals(sd, game.fixture().image()), "changed virtual SD");
        check(Arrays.equals(sha(sd), Files.readAllBytes(game.record)), "wrong import record");
        byte[] raw = Files.readAllBytes(game.overlay);
        ByteBuffer in = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        check(in.getInt() == 0x31465347 && in.getInt() == game.model && in.getInt() == game.identity,
                "wrong GSF1 model or identity");
        check(in.getInt() == 2, "wrong file count");
        Map<String, String> found = new TreeMap<>();
        for (int i = 0; i < 2; i++) found.put(text(in), text(in));
        CRC32 crc = new CRC32();
        crc.update(raw, 0, raw.length - 4);
        check(in.getInt() == (int)crc.getValue() && !in.hasRemaining(), "wrong GSF1 trailer");
        Map<String, String> expected = game.nokia ? Map.of("home/user/.profile/ä.sav", score, "home/user/empty", "") :
                game.ezx ? Map.of("Demo/score", score, "games/data/play/user/ä", "bytes") :
                Map.of("app/var/score", score, "app/.game/config", "bytes");
        check(found.equals(expected), "wrong overlay " + found);
        return raw;
    }

    private void roundTrip(boolean create) throws Exception {
        for (String machine : new String[]{"maemo", "meego", "motoezx", "motomagx"}) {
            Path base = root.resolve("positive");
            PhoneGame game = new PhoneGame(base, machine, create, machine.equals("motoezx"));
            if (create) {
                check(!game.prepare(), "standalone launch");
                check(Files.notExists(game.overlay.getParent()) || !game.nokia, "empty output directory");
                Files.write(game.sd, game.fixture().image());
                check(game.prepare(), "first transfer missing");
                byte[] bytes = verify(game, "old");
                // Emulate a later flush without depending on a native build.
                int at = new String(bytes, StandardCharsets.ISO_8859_1).indexOf("old");
                check(at >= 0, "missing score");
                System.arraycopy(ascii("new"), 0, bytes, at, 3);
                trailer(bytes);
                Files.write(game.overlay, bytes);
                Files.write(game.slot, ascii("opaque standalone slot"));
            }
            Map<String, String> before = snapshot(base);
            check(game.prepare(), "reopen missing");
            verify(game, "new");
            check(snapshot(base).equals(before), "overwrote newer progress");
            System.out.println(machine + " GSF1 " + Integer.toUnsignedString(game.identity, 16) + " OK");
            passed++;
        }
    }

    private interface Attempt { void run() throws Exception; }

    private void refused(String reason, Attempt attempt) throws Exception {
        Map<String, String> before = snapshot(root.resolve("negative"));
        try {
            attempt.run();
            throw new AssertionError("Unexpected success, expected " + reason);
        } catch (IOException failure) {
            check(failure.getMessage() != null && failure.getMessage().contains(reason),
                    "Expected " + reason + ", got " + failure);
        }
        check(before.equals(snapshot(root.resolve("negative"))), "refusal modified data for " + reason);
        passed++;
    }

    private PhoneGame fixture(String model, boolean companion) throws Exception {
        Path base = Files.createTempDirectory(root.resolve("negative"), "probe-");
        return new PhoneGame(base, model, true, companion);
    }

    private void badCard(PhoneGame game, PhoneCard card, String reason) throws Exception {
        Files.write(game.sd, card.image());
        refused(reason, game::prepare);
    }

    private void mapping() throws Exception {
        PhoneGame n = fixture("maemo", false);
        badCard(n, new PhoneCard().file("home/save", "old"), "configuration marker");
        badCard(n, new PhoneCard().file("configured", "value").file("home/save", "old"), "configuration marker");
        badCard(n, new PhoneCard().file("configured", ""), "QEMU checkpoint");
        badCard(n, n.fixture().file("upper/usr/games/probe", "elf"), "outside the user home");
        badCard(n, n.fixture().file("internal/data", "other"), "outside the user home");
        badCard(n, n.fixture().file("home/.wh.old", ""), "overlay");
        badCard(n, n.fixture().file("home/link", ascii("not a link target"), 7), "overlay");
        badCard(n, n.fixture().file("home/" + ("x".repeat(253) + "/").repeat(4) + "a", "x"), "oversized");
        PhoneGame e = fixture("motoezx", false);
        badCard(e, new PhoneCard(), "QEMU checkpoint");
        badCard(e, new PhoneCard().file("upper/Demo/play.ezx", "program"), "conflicts");
        badCard(e, new PhoneCard().file("upper/Demo/base/child", "file"), "conflicts");
        badCard(e, new PhoneCard().file("upper/Demo/score", "ok").file("upper/other/x", "other"), "outside");
        badCard(e, e.fixture(), "outside");
        badCard(e, new PhoneCard().file("upper/Demo/a", "file").file("home/user/score", "other"), "overlay");
        Files.write(e.sd, new PhoneCard().file("upper/Demo/score", "ok").image());
        check(e.prepare() && e.prepare(), "EZX without a companion");
        passed++;
        // The HLE program can subsequently write /game/Else/score.
        byte[] updated = Files.readAllBytes(e.overlay);
        System.arraycopy(ascii("Else/score"), 0, updated, 20, 10);
        trailer(updated);
        Files.write(e.overlay, updated);
        check(e.prepare() && Arrays.equals(updated, Files.readAllBytes(e.overlay)), "new native path blocked");
        passed++;
        PhoneGame m = fixture("motomagx", false);
        badCard(m, m.fixture().file("upper/app/Score", "a").file("upper/app/score", "b"), "conflicts");
        badCard(m, m.fixture().file("upper/app/PLAY", "executable"), "conflicts");
        badCard(m, m.fixture().file("upper/app/VAR/Save", "case"), "conflicts");
        badCard(m, new PhoneCard().file("upper/app/var", "directory"), "conflicts");
        badCard(m, m.fixture().file("upper/app/.data/added", "directory"), "data directory");
        PhoneCard journal = m.fixture();
        journal.dirty = true;
        badCard(m, journal, "journal recovery");
        byte[] invalid = m.fixture().image();
        invalid[72] = 1;
        Files.write(m.sd, invalid);
        refused("QCOW2", m::prepare);
        invalid[72] = 0;
        invalid[5 * 65536 + 1024 + 8] ^= 1;
        Files.write(m.sd, invalid);
        refused("ext4", m::prepare);
    }

    private void conflicts() throws Exception {
        PhoneGame n = fixture("meego", false);
        Files.write(n.sd, n.fixture().image());
        Path dir = n.overlay.getParent();
        Path tmp = n.saves.resolve("sd.new");
        Files.write(tmp, ascii("incomplete"));
        refused("Incomplete", n::prepare);
        Files.delete(tmp);
        Files.createSymbolicLink(dir, n.pkg.toAbsolutePath());
        refused("Linked", n::prepare);
        Files.delete(dir);
        Files.createDirectory(dir);
        Files.write(n.slot, ascii("previous"));
        refused("no matching", n::prepare);
        Files.delete(n.slot);
        Files.createSymbolicLink(n.overlay, Path.of("missing"));
        refused("Linked", n::prepare);
        Files.delete(n.overlay);
        Files.write(n.overlay, ascii("different history"));
        refused("no matching", n::prepare);
        Files.delete(n.overlay);
        Files.createSymbolicLink(n.record, n.sd);
        refused("Linked", n::prepare);
        Files.delete(n.record);
        Files.write(n.record, sha(Files.readAllBytes(n.sd)));
        refused("Incomplete", n::prepare);
        Files.delete(n.record);
        try (FileChannel channel = FileChannel.open(n.sd, StandardOpenOption.WRITE); FileLock lock = channel.lock()) {
            check(lock.isValid(), "fixture lock");
            refused("busy", n::prepare);
        }
        check(n.prepare(), "migration after unlock");
        byte[] sd = Files.readAllBytes(n.sd), file = Files.readAllBytes(n.overlay);
        sd[12 * 65536 + 1] ^= 1; // only the VM memory area
        Files.write(n.sd, sd);
        refused("card changed", n::prepare);
        Files.delete(n.sd);
        refused("Incomplete", n::prepare);
        Files.createSymbolicLink(n.sd, Path.of("missing"));
        refused("Linked", n::prepare);
        Files.delete(n.sd);
        sd[12 * 65536 + 1] ^= 1;
        Files.write(n.sd, sd);
        file[file.length - 1] ^= 1;
        Files.write(n.overlay, file);
        refused("damaged", n::prepare);
        Files.write(n.overlay, new byte[1]);
        refused("damaged", n::prepare);
        Files.write(n.record, new byte[3]);
        refused("Incomplete", n::prepare);
        PhoneGame m = fixture("motomagx", false);
        Files.write(m.sd, m.fixture().image());
        Files.write(m.slot, ascii("slot"));
        refused("no matching", m::prepare);
        Files.delete(m.slot);
        Files.write(m.overlay, ascii("progress"));
        refused("no matching", m::prepare);
        Files.delete(m.overlay);
        Files.write(m.saves.resolve("slot.gphstate"), ascii("foreign"));
        refused("Unexpected files", m::prepare);
        PhoneGame changed = fixture("maemo", false);
        byte[] disk = changed.fixture().image();
        Files.write(changed.sd, disk);
        disk[12 * 65536 + 7] ^= 1;
        try {
            Gp2xPhoneSaves.prepareNokia(changed.saves.toFile(), changed.card.toFile(), changed.meta, volume -> {
                Map<String, byte[]> files = volume.phoneFiles();
                Files.write(changed.sd, disk);
                return files;
            });
            throw new AssertionError("accepted card change during import");
        } catch (IOException failure) {
            check(failure.getMessage().contains("card changed"), "unexpected failure " + failure);
        }
        check(Arrays.equals(disk, Files.readAllBytes(changed.sd)) && Files.notExists(changed.record)
                && Files.notExists(changed.overlay.getParent()), "published data from a changing card");
        passed++;
    }

    private void identity() throws Exception {
        PhoneGame n = fixture("maemo", false);
        Files.write(n.sd, n.fixture().image());
        String archive = n.meta.getProperty("archiveSha256");
        n.meta.setProperty("archiveSha256", "0".repeat(64));
        refused("does not match", n::prepare);
        n.meta.setProperty("archiveSha256", archive);
        n.meta.setProperty("machine", "meego");
        refused("does not match", n::prepare);
        n.meta.setProperty("machine", "maemo");
        String args = n.meta.getProperty("entry");
        n.meta.setProperty("entry", "/home/user/launch");
        refused("launcher", n::prepare);
        n.meta.setProperty("entry", "probe\n\nx");
        refused("launcher", n::prepare);
        n.meta.setProperty("entry", "other");
        refused("installed phone metadata", n::prepare);
        n.meta.setProperty("entry", args);
        check(n.prepare(), "Nokia identity");
        n.meta.setProperty("entry", args + "\n--other");
        try (java.io.OutputStream out = Files.newOutputStream(n.pkg.resolve("card.properties"))) {
            n.meta.store(out, null);
        }
        refused("damaged", n::prepare);
        n.meta.setProperty("entry", args);
        Files.write(n.card, ascii("append"), StandardOpenOption.APPEND);
        refused("does not match", n::prepare);
        PhoneGame e = fixture("motoezx", true);
        Files.write(e.sd, e.fixture().image());
        File image = e.image();
        Attempt ezx = () -> Gp2xPhoneSaves.prepareMotorola(e.saves.toFile(), e.card.toFile(), e.meta, image);
        byte[] bytes = Files.readAllBytes(image.toPath());
        Files.write(image.toPath(), Arrays.copyOf(bytes, 12));
        refused("Damaged Motorola", ezx);
        bytes[4] = 88;
        Files.write(image.toPath(), bytes);
        refused("do not match", ezx);
        bytes[4] = 87;
        bytes[bytes.length - 1] ^= 1;
        Files.write(image.toPath(), bytes);
        refused("do not match", ezx);
        Path data = e.pkg.resolve("carddata.zip");
        Files.delete(data);
        Files.createSymbolicLink(data, Path.of("missing"));
        refused("Linked", ezx);
        Files.delete(data);
        Files.write(e.card, ascii("append"), StandardOpenOption.APPEND);
        refused("does not match", ezx);
        PhoneGame m = fixture("motomagx", false);
        Files.write(m.sd, m.fixture().image());
        PhoneGame other = fixture("motoezx", false);
        File foreign = other.image();
        refused("do not match", () -> Gp2xPhoneSaves.prepareMotorola(m.saves.toFile(), m.card.toFile(), m.meta, foreign));
        byte[] payload = Files.readAllBytes(m.card);
        File magx = m.image();
        Files.write(m.card, zip("app/Play", new byte[55]));
        refused("do not match", () -> Gp2xPhoneSaves.prepareMotorola(m.saves.toFile(), m.card.toFile(), m.meta, magx));
        Files.write(m.card, payload);
        byte[] installer = Files.readAllBytes(m.pkg.resolve("game.mgx"));
        Files.write(m.pkg.resolve("game.mgx"), ascii("7z"));
        refused("ZIP or gzip tar MAGX", m::prepare);
        Files.write(m.pkg.resolve("game.mgx"), installer);
        Files.write(m.pkg.resolve("game.mgx"), ascii("changed"), StandardOpenOption.APPEND);
        refused("does not match", m::prepare);
    }

    private void compressed() throws Exception {
        PhoneGame valid = new PhoneGame(root.resolve("pep"), "motomagx", true, false, "base");
        Files.write(valid.sd, valid.fixture().image());
        check(valid.prepare(), "gzip transfer");
        verify(valid, "old");
        passed++;
        check(valid.prepare(), "gzip reopen");
        verify(valid, "old");
        passed++;
        PhoneGame altered = new PhoneGame(root.resolve("negative/pep"), "motomagx", true, false, "bAse");
        Files.write(altered.sd, altered.fixture().image());
        refused("do not match", altered::prepare);
    }

    public static void main(String[] args) throws Exception {
        PhoneSaveProbe probe = new PhoneSaveProbe(Path.of(args[0]));
        Files.createDirectories(probe.root.resolve("negative"));
        switch (args[1]) {
            case "import": probe.roundTrip(true); break;
            case "replay": probe.roundTrip(false); break;
            case "compressed": probe.compressed(); break;
            case "mapping": probe.mapping(); break;
            case "conflicts": probe.conflicts(); break;
            case "identity": probe.identity(); break;
            default: throw new IllegalArgumentException(args[1]);
        }
        System.out.println(args[1] + " passed " + probe.passed);
    }
}
