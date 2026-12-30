// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.exen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.CRC32;

/** Drives the actual Java host bindings. Extra clock controls only exist in the Linux test build. */
public final class JniProbe {
    private static native void manual(boolean enabled);
    private static native int advance(int ms, short[] pcm);

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static long digest(int[] argb) {
        CRC32 crc = new CRC32();
        for (int p : argb) {
            crc.update(p >>> 16);
            crc.update(p >>> 8);
            crc.update(p);
            crc.update(p >>> 24);
        }
        return crc.getValue();
    }

    private static void key(int tick, int when, int button) {
        if (tick == when) {
            ExenCore.button(button, true);
            ExenCore.button(button, true); // ignore auto-repeat
        }
        if (tick == when + 3) ExenCore.button(button, false);
    }

    private static void script(String saves, int[] frame) throws IOException {
        check(!ExenCore.frame(new int[3]) && ExenCore.frame(frame) && !ExenCore.frame(frame),
                "Frame size or duplicate submission");
        check(digest(frame) == 0x6c6942e3L, "Initial ARGB order");
        short[] audio = new short[125 * 96];
        int peak = 0;
        int frames = 0;
        for (int i = 0; i < 87; ++i) {
            key(i, 10, 0);
            key(i, 34, 0);
            key(i, 50, 0);
            key(i, 64, 0);
            key(i, 72, 4);
            key(i, 84, 7);
            check(advance(125, audio) == (i + 1) * 125, "Clock");
            for (short sample : audio) peak = Math.max(peak, Math.abs(sample));
            if (ExenCore.frame(frame)) ++frames;
            check(!ExenCore.frame(frame) && !ExenCore.exited(), "Polling advanced the game");
            if (i == 35) check(digest(frame) == 0x2c4893f4L, "Level selection");
            if (i == 72) check(digest(frame) == 0xd4ba6e12L, "Turn");
        }
        check(peak > 1000 && digest(frame) == 0x4d6867b9L, "First pickup or PCM");
        ExenCore.pause(true);
        check(advance(125, audio) == 10875 && Arrays.equals(audio, new short[audio.length]),
                "Pause advanced audio or clock");
        check(!ExenCore.checkpoint(saves + "/other", true), "Foreign directory");
        check(ExenCore.checkpoint(saves, true), "JNI save");
        check(Files.isRegularFile(Path.of(saves, ExenCore.SLOT)), "Wrong menu slot");
        ExenCore.pause(false);
        check(advance(125, audio) == 11000 && ExenCore.frame(frame), "No first tick");
        Files.write(Path.of(saves, "expected.pcm"), bytes(audio));
        check(advance(125, audio) == 11125 && ExenCore.frame(frame) &&
                digest(frame) == 0x906f2983L, "No movement");
        System.out.println("JNI gameplay passed, " + frames + " submissions, peak " + peak);
    }

    private static byte[] bytes(short[] pcm) {
        byte[] data = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; ++i) {
            data[i * 2] = (byte) pcm[i];
            data[i * 2 + 1] = (byte) (pcm[i] >> 8);
        }
        return data;
    }

    private static void replay(String saves, int[] frame) throws IOException {
        ExenCore.pause(true);
        check(ExenCore.checkpoint(saves, false), "JNI load");
        check(ExenCore.frame(frame) && !ExenCore.frame(frame) && digest(frame) == 0x4d6867b9L,
                "Missing restored frame");
        ExenCore.pause(false);
        short[] audio = new short[125 * 96];
        check(advance(125, audio) == 11000 && ExenCore.frame(frame), "Wrong resume clock");
        check(Arrays.equals(bytes(audio), Files.readAllBytes(Path.of(saves, "expected.pcm"))),
                "PCM differs after cold restore");
        check(advance(125, audio) == 11125 && ExenCore.frame(frame) && digest(frame) == 0x906f2983L,
                "Cold restore lost progress");
        ExenCore.speed(200);
        check(advance(125, audio) == 11375, "Fast forward");
        ExenCore.speed(75);
        check(advance(125, audio) == 11468 && advance(125, audio) == 11562, "Speed remainder");
        ExenCore.speed(100);
        ExenCore.button(4, true);
        ExenCore.button(0, true);
        ExenCore.pause(true); // release both
        check(ExenCore.checkpoint(saves, true), "Stuck keys after pause");
        System.out.println("JNI cold restore, exact PCM, pause and speed passed");
    }

    private static void wallClock(int[] frame) throws InterruptedException {
        long end = System.nanoTime() + 3_000_000_000L;
        int frames = 0;
        while (System.nanoTime() < end && frames < 4) {
            if (ExenCore.frame(frame)) ++frames;
            Thread.sleep(5);
        }
        check(frames == 4 && !ExenCore.exited(), "Timer thread did not submit");
        ExenCore.pause(true);
        ExenCore.frame(frame);
        Thread.sleep(180);
        check(!ExenCore.frame(frame), "Paused thread submitted a frame");
        ExenCore.pause(false);
        end = System.nanoTime() + 2_000_000_000L;
        while (System.nanoTime() < end) {
            if (ExenCore.frame(frame)) {
                System.out.println("JNI real clock and resume passed");
                return;
            }
            Thread.sleep(5);
        }
        throw new AssertionError("No frame after resume");
    }

    private static void progress(String game, Path root) throws IOException {
        String[] scenarios = {"fresh", "slot", "eeprom", "both", "short"};
        byte[] plain = null;
        for (String scenario : scenarios) {
            Path saves = Files.createDirectory(root.resolveSibling("earlier-" + scenario));
            Path old = saves.resolve("slot.exnstate"), eeprom = saves.resolve("eeprom.dat");
            boolean slot = scenario.equals("slot") || scenario.equals("both");
            boolean matching = scenario.equals("eeprom") || scenario.equals("both");
            if (slot) Files.writeString(old, "original state");
            if (matching) Files.write(eeprom, plain);
            if (scenario.equals("short")) Files.writeString(eeprom, "short");
            check(ExenCore.start(game, saves.toString()), "Start with " + scenario);
            try {
                String note = ExenCore.progressNotice(saves.toFile());
                if (scenario.equals("fresh")) {
                    check(note == null, "Spurious prior progress");
                    byte[] saved = Files.readAllBytes(saves.resolve("portable/eeprom.bin"));
                    check(saved.length == 2064, "Expected EEP1");
                    plain = Arrays.copyOfRange(saved, 12, 2060);
                } else {
                    check(note != null && note.contains("Handyplay"), "Missing guidance for " + scenario);
                    check(note.toLowerCase(java.util.Locale.ROOT).contains("copied") == matching, "Wrong import result");
                    check(note.contains("save state") == slot, "Wrong earlier state guidance");
                }
                if (slot) {
                    check(!Files.exists(saves.resolve(ExenCore.SLOT)), "Offered legacy load");
                    check(ExenCore.checkpoint(saves.toString(), true), "Could not create independent slot");
                }
            } finally {
                ExenCore.stop();
            }
            if (scenario.equals("fresh")) continue;
            check(ExenCore.start(game, saves.toString()), "Second start");
            try {
                check(ExenCore.progressNotice(saves.toFile()) == null, "Imported twice");
                if (slot) check(ExenCore.checkpoint(saves.toString(), false), "Independent load failed");
            } finally {
                ExenCore.stop();
            }
            if (slot) check(Files.readString(old).equals("original state"), "Changed old slot");
            if (matching) check(Arrays.equals(Files.readAllBytes(eeprom), plain), "Changed old EEPROM");
            if (scenario.equals("short")) check(Files.readString(eeprom).equals("short"), "Changed short file");
        }
        System.out.println("Earlier ExEn progress, guidance, isolated slots and cold starts passed");
    }

    public static void main(String[] args) throws Exception {
        String mode = args[0], game = args[1], saves = args[2];
        check(ExenCore.exited() && ExenCore.SLOT.equals("portable/slot.exnstate"), "Core selection");
        manual(!mode.equals("clock"));
        if (mode.equals("progress")) {
            progress(game, Path.of(saves));
            return;
        }
        int[] icon = ExenCore.icon(game);
        check(icon != null && icon.length == 2 + icon[0] * icon[1], "Game icon");
        check(ExenCore.start(game, saves), "Start failed");
        try {
            check(!ExenCore.start(game, saves), "Replaced running game");
            check(ExenCore.geometry() == ((132 << 16) | 176), "Wrong geometry");
            int[] frame = new int[132 * 176];
            switch (mode) {
                case "record": script(saves, frame); break;
                case "replay": replay(saves, frame); break;
                case "clock": wallClock(frame); break;
                default: throw new IllegalArgumentException(mode);
            }
        } finally {
            ExenCore.stop();
        }
        check(ExenCore.exited(), "Unexpected session after stop");
    }
}
