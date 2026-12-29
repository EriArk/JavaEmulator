// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import android.content.Context;
import android.media.AudioTrack;
import io.github.eriark.abyssme.pmb887x.bridge.BuildConfig;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class PhoneTest {
    private static final PmbLibrary library = new PmbLibrary();
    private static Path root;
    private static Context context;

    private static void require(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private interface Action { void run() throws IOException; }
    private static void reject(Action action, String reason) throws IOException {
        try { action.run(); }
        catch (IOException e) {
            if (e.getMessage().contains(reason)) return;
            throw e;
        }
        throw new AssertionError("Expected refusal " + reason);
    }

    private static String inspect(String name, String extension, String board) throws IOException {
        Properties info = new Properties();
        String id = library.inspect(context, root.resolve(name + "/import").toFile(), name + extension, info);
        require(library.platformId(info) == 61 && info.getProperty("board").equals(board));
        require(library.filename(info).equals("original.bin"));
        return id;
    }

    private static void display(Path original, Path saves, String board) throws Exception {
        Path result = root.resolve("native/result");
        Files.deleteIfExists(result);
        AudioTrack.samples = 0;
        try (PmbSession phone = new PmbSession(context, original.toFile(), board, saves.toFile())) {
            int[] pixels = new int[2];
            require(phone.display.width() == 2 && phone.display.height() == 1);
            require(phone.display.frame(pixels, 2, 1));
            require(pixels[0] == 0xffff0000 && pixels[1] == 0xff00ff00);
            require(!phone.display.frame(pixels, 2, 1) && AudioTrack.samples == 4);
            phone.pause(true);
            phone.pause(false);
            phone.key(0xff51, true);
            phone.key(0xff8d, true);
            phone.key(0xff51, false);
            phone.key(0xff8d, false);
            long until = System.nanoTime() + 2000000000L;
            while (!phone.display.frame(pixels, 2, 1) && System.nanoTime() < until) Thread.sleep(10);
            require(pixels[0] == 0xff0000ff && pixels[1] == 0xffffffff);
            require(!phone.display.frame(pixels, 2, 1) && phone.error == null);
        }
        require(Files.readString(result).equals("OK"));
    }

    private static void portable() throws Exception {
        String cx = "siemens-cx70";
        String id = inspect("raw", ".bin", cx);
        Path installed = root.resolve("raw");
        Path original = Files.move(installed.resolve("import"), installed.resolve("original.bin"));
        Path saves = root.resolve("old,phone");
        Files.createDirectories(saves);
        Files.copy(original, saves.resolve("phone.bin"));
        try (RandomAccessFile old = new RandomAccessFile(saves.resolve("phone.bin").toFile(), "rw")) {
            old.write(42);
        }
        Files.write(saves.resolve("phone.bin.cfi-otp0"), new byte[]{12});
        reject(() -> new PmbSession(context, original.toFile(), cx, saves.toFile()), "pmb8875-r5.brom");
        require(!Files.exists(saves.resolve("portable")));
        require(id.equals(inspect("with-roms", ".zip", cx)));
        library.mergePackage(root.resolve("with-roms").toFile(), installed.toFile());
        require(Files.readAllBytes(installed.resolve("original.bin.cfi-otp0"))[0] == 7);
        require(Files.isRegularFile(installed.resolve("roms/0602.drom")));
        require(!Files.exists(root.resolve("escape")));
        display(original, saves, cx);
        Path flash = saves.resolve("portable/phone.bin");
        require(Files.readAllBytes(flash)[0] == 42);
        require(Files.readAllBytes(saves.resolve("portable/phone.bin.cfi-otp0"))[0] == 12);
        try (RandomAccessFile working = new RandomAccessFile(flash.toFile(), "rw")) { working.write(73); }
        Files.write(saves.resolve("portable/phone.bin.cfi-otp0"), new byte[]{13});
        Files.write(saves.resolve("phone.bin.cfi-efa"), new byte[]{14});
        require(id.equals(inspect("again", ".zip", cx)));
        Path again = root.resolve("again");
        library.mergePackage(again.toFile(), installed.toFile());
        Files.write(again.resolve("roms/0602.prom"), new byte[]{9});
        reject(() -> library.mergePackage(again.toFile(), installed.toFile()), "Different ROMs");
        reject(() -> inspect("short", ".zip", cx), "Wrong file size");
        reject(() -> inspect("partial", ".zip", cx), "Reimport");
        reject(() -> inspect("wrong", ".zip", cx), "Reimport");
        reject(() -> inspect("ambiguous", ".zip", cx), "one phone");
        reject(() -> inspect("duplicate", ".zip", cx), "Duplicate");
        reject(() -> inspect("bad-side", ".zip", cx), "sidecar");
        require(!id.equals(inspect("el71", ".zip", "siemens-el71")));
        Path el71 = Files.move(root.resolve("el71/import"), root.resolve("el71/original.bin"));
        display(el71, root.resolve("new-phone"), "siemens-el71");
        require(!Files.exists(root.resolve("new-phone/phone.bin")));
        Path part = root.resolve("el71/roms/0801.drom");
        Files.delete(part);
        Files.createSymbolicLink(part, root.resolve("e-data"));
        reject(() -> PmbImages.requireRoms(el71.toFile(), "siemens-el71", PmbLibrary.profiles(context)), "0801.drom");
        System.out.println("Portable BIN, ZIP, reimport, CX70 and EL71 sessions and invalid input checks passed");
    }

    private static void restart() throws Exception {
        Path original = root.resolve("raw/original.bin");
        Path saves = root.resolve("old,phone");
        display(original, saves, "siemens-cx70");
        require(Files.readAllBytes(saves.resolve("portable/phone.bin"))[0] == 73);
        require(Files.readAllBytes(saves.resolve("portable/phone.bin.cfi-otp0"))[0] == 13);
        require(!Files.exists(saves.resolve("portable/phone.bin.cfi-efa")));
        require(Files.readAllBytes(saves.resolve("phone.bin"))[0] == 42);
        require(Files.readAllBytes(saves.resolve("phone.bin.cfi-otp0"))[0] == 12);
        require(Files.readAllBytes(original)[0] == 0);
        System.out.println("Fresh JVM preserved portable writes, private saves and original image");
    }

    private static void privatePath() throws Exception {
        inspect("legacy", ".zip", "siemens-cx70");
        require(!Files.exists(root.resolve("legacy/roms")));
        display(root.resolve("raw/original.bin"), root.resolve("old,phone"), "siemens-cx70");
        require(Files.readAllBytes(root.resolve("old,phone/phone.bin"))[0] == 42);
        System.out.println("Private launch contract and previous data path passed with generated stand-ins");
    }

    public static void main(String[] args) throws Exception {
        root = Path.of(args[0]);
        context = new Context(root);
        if (!BuildConfig.PORTABLE) privatePath();
        else if (args[1].equals("restart")) restart();
        else portable();
    }
}
