// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

// Linux JNI probe. All writes go to fresh directories, including the link tests.
public final class EarlySaveFiles {
    private static final byte[] LEGACY = {12, 30, 16, 1};
    private static final String[] DRIVERS = {"gameking", "gamekin3", "gmaster", "gamepock"};
    private static final List<String> failures = new ArrayList<>();

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static boolean unchanged(Path file, byte[] expected) throws Exception {
        return Files.isRegularFile(file) && Arrays.equals(expected, Files.readAllBytes(file));
    }

    private static void checkCleanup(Path dir) throws Exception {
        try (var files = Files.list(dir)) {
            check(files.noneMatch(f -> f.getFileName().toString().startsWith(".pocket-")), "staging leak");
        }
    }

    private static void exercise(Path images, Path output, Path previous, String driver) throws Exception {
        Path dir = Files.createDirectory(output.resolve(driver));
        String path = dir.toString();
        Path legacy = Files.write(dir.resolve("slot.gamekingstate"), LEGACY);
        Path slot = dir.resolve("slot.pocketstate");
        Path tmp = dir.resolve("slot.pocketstate.tmp");
        Path boot = Files.copy(images.resolve(driver + ".bios"), dir.resolve("system.bin"));
        Path cart = images.resolve(driver + ".cart");
        String command = Files.writeString(dir.resolve("run.portable"),
                driver + "\n" + boot + "\n" + cart + "\n").toString();
        int before = failures.size();

        check(!PocketCore.start(path + "/missing", path), "missing command accepted");
        PocketCore.stop();
        check(unchanged(legacy, LEGACY) && Files.notExists(slot), "failed start changed history");
        check(PocketCore.start(command, path), "first start");
        try {
            check(!PocketCore.checkpoint(path, false), "loaded MAME marker");
            check(PocketCore.checkpoint(path, true), "first save");
        } finally {
            PocketCore.stop();
        }
        byte[] good = Files.readAllBytes(slot);
        check(unchanged(legacy, LEGACY) && Files.notExists(tmp), "first save changed history");

        // Change only the system image for the same installed game. Save before
        // attempting a load, as a player can do immediately after an update.
        byte[] other = Files.readAllBytes(boot);
        other[other.length - 1] ^= 1;
        Files.write(boot, other);
        check(PocketCore.start(command, path), "changed system");
        boolean saved;
        try {
            saved = PocketCore.checkpoint(path, true);
        } finally {
            PocketCore.stop();
        }
        if (saved || !unchanged(slot, good)) failures.add(driver + " replaced a different system's slot");
        check(unchanged(legacy, LEGACY), "changed system damaged MAME marker");
        other[other.length - 1] ^= 1;
        Files.write(boot, other);

        byte[] version = good.clone(), damaged = good.clone(), invalid = good.clone();
        version[4]++;
        damaged[damaged.length - 1] ^= 1;
        // A matching header and checksum do not guarantee a loadable board.
        Arrays.fill(invalid, 28, invalid.length, (byte) 0xff);
        CRC32 crc = new CRC32();
        crc.update(invalid, 28, invalid.length - 28);
        ByteBuffer.wrap(invalid).order(ByteOrder.LITTLE_ENDIAN).putInt(24, (int) crc.getValue());
        check(PocketCore.start(command, path), "restart");
        try {
            String[] cases = {"legacy", "version", "checksum", "board", "trailing data"};
            byte[][] samples = {LEGACY, version, damaged, invalid, Arrays.copyOf(good, good.length + 1)};
            for (int i = 0; i < samples.length; i++) {
                byte[] rejected = samples[i];
                Files.write(slot, rejected);
                check(!PocketCore.checkpoint(path, false), "invalid state loaded");
                if (PocketCore.checkpoint(path, true) || !unchanged(slot, rejected))
                    failures.add(driver + " replaced rejected " + cases[i] + " slot");
            }
            Files.write(slot, good);
            check(PocketCore.checkpoint(path, false), "compatible slot could not be reused");
            if (previous != null) {
                // Load a played state, then save over a different, compatible state.
                // Validating that destination must never rewind the current game.
                byte[] played = Files.readAllBytes(previous.resolve(driver).resolve(slot.getFileName()));
                check(!Arrays.equals(played, good), "expected a different checkpoint");
                Files.write(slot, played);
                check(PocketCore.checkpoint(path, false), "previous generated save rejected");
                Files.write(slot, good);
                check(PocketCore.checkpoint(path, true) && unchanged(slot, played), "save rewound game");
            }
            Files.write(tmp, damaged);
            if (!PocketCore.checkpoint(path, true) || !unchanged(tmp, damaged))
                failures.add(driver + " failed to save independently of interrupted write");
            Files.deleteIfExists(tmp);
            Files.createSymbolicLink(tmp, legacy.getFileName());
            if (!PocketCore.checkpoint(path, true) || !unchanged(legacy, LEGACY)
                    || !Files.isSymbolicLink(tmp) || Files.isSymbolicLink(slot))
                failures.add(driver + " followed a staging link into MAME history");
            Files.deleteIfExists(tmp);
            Files.delete(slot);
            Files.write(legacy, LEGACY);
            // An interrupted write must never truncate another name for the old save,
            // even if the final rename cannot replace the destination directory.
            Files.createDirectory(slot);
            Files.createLink(tmp, legacy);
            check(!PocketCore.checkpoint(path, true), "saved over directory");
        } finally {
            PocketCore.stop();
        }
        if (!unchanged(legacy, LEGACY) || !Files.exists(tmp) || !Files.isSameFile(legacy, tmp))
            failures.add(driver + " failed save damaged MAME marker or staging link");
        checkCleanup(dir);
        if (before != failures.size()) return;
        Files.delete(tmp);
        Files.delete(slot);
        Files.write(slot, good);
        System.out.println(driver + " preserved, " + good.length + " bytes");
    }

    // Use a second JVM limited to 1 KiB per file on the probe's own output.
    private static void shortWrite(Path dir) throws Exception {
        Path legacy = dir.resolve("slot.gamekingstate");
        Path slot = dir.resolve("slot.pocketstate");
        check(unchanged(legacy, LEGACY), "missing probe marker");
        byte[] original = Files.readAllBytes(slot);
        check(original.length > 1024, "slot too small for short write");
        String path = dir.toString();
        check(PocketCore.start(dir.resolve("run.portable").toString(), path), "short write start");
        try {
            check(!PocketCore.checkpoint(path, true), "expected write limit");
            check(PocketCore.checkpoint(path, false), "previous slot unavailable after failure");
        } finally {
            PocketCore.stop();
        }
        check(unchanged(slot, original) && unchanged(legacy, LEGACY), "write failure damaged history");
        checkCleanup(dir);
        System.out.println(dir.getFileName() + " short write preserved both files");
    }

    public static void main(String[] args) throws Exception {
        if ("--short-write".equals(args[0])) {
            for (String driver : DRIVERS) shortWrite(Path.of(args[1]).toRealPath().resolve(driver));
            return;
        }
        Path images = Path.of(args[0]).toRealPath();
        Path output = Files.createDirectory(Path.of(args[1])).toRealPath();
        Path previous = args.length > 2 ? Path.of(args[2]).toRealPath() : null;
        for (String driver : DRIVERS) exercise(images, output, previous, driver);
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
    }
}
