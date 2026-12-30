/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;
import android.content.Context;
import java.io.*;
import java.nio.file.*;

/** Tiny host check of the GP32 backup and restore entry point in the shared registry. */
public class Reserve {
    public static void main(String[] args) throws Exception {
        Context c = new Context();
        Path scratch = Files.createDirectory(Paths.get(args[0]));
        c.root = scratch.resolve("library").toFile();
        Files.createDirectory(c.getFilesDir().toPath());
        try (Closeable hold = ExternalLibrary.reserveGp32Saves(c)) {
            if (Boolean.getBoolean("legacy")) {
                if (hold != null) throw new AssertionError();
                System.out.println("Legacy registry reservation skipped");
                return;
            }
            if (hold == null) throw new AssertionError();
            try (Closeable busy = ExternalLibrary.reserveGp32Saves(c)) {
                throw new AssertionError();
            } catch (IOException expected) { }
        }
        try (Closeable after = ExternalLibrary.reserveGp32Saves(c)) {
            if (after == null) throw new AssertionError();
        }
        System.out.println("Portable registry reservation, exclusion and release passed");
    }
}
