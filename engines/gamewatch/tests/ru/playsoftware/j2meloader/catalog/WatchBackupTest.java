/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

/** Supply watchId for an MGW score or ballId / tigerId / rzoneId for a saved hardware round. Only scratch data is restored. */
public class WatchBackupTest {
    @Test public void roundTripInstalledGameAndRecord() throws Exception {
        android.os.Bundle args = InstrumentationRegistry.getArguments();
        String engine = "gamewatch";
        String id = args.getString("watchId");
        String game = "game.mgw";
        if (args.containsKey("ballId")) {
            id = args.getString("ballId");
            game = BallSet.ARCHIVE;
        } else if (args.containsKey("tigerId")) {
            engine = "tigerlcd";
            id = args.getString("tigerId");
            game = "tbatmana.zip";
        } else if (args.containsKey("gamecomId")) {
            engine = "gamecom";
            id = args.getString("gamecomId");
            game = "game.bin";
        } else if (args.containsKey("rzoneId")) {
            engine = "rzone";
            id = args.getString("rzoneId");
            game = "rztoshden.zip";
        }
        assumeNotNull(id);
        boolean simulator = game.equals("game.mgw");
        assertTrue(id.matches("[0-9a-f]{64}"));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File library = StoragePaths.library(context);
        Path scratch = Files.createTempDirectory(context.getCacheDir().toPath(), "watch-backup");
        try {
            File source = scratch.resolve("source").toFile();
            String card = engine + "/packages/" + id + "/";
            String save = engine + "/data/" + id + (simulator ? "/registry.sav" : "/slot.gamekingstate");
            java.util.List<String> paths = new java.util.ArrayList<>(java.util.Arrays.asList(
                    card + "card.properties", card + game, card + (simulator || engine.equals("gamecom") ? "cover.png" : "preview.png"), save));
            if (engine.equals("gamecom")) {
                paths.add("gamecom/system/gamecom/internal.bin");
                paths.add("gamecom/system/gamecom/external.bin");
            }
            if (engine.equals("tigerlcd")) paths.add("tigerlcd/system/artwork/tbatmana.zip");
            for (String path : paths) {
                Path target = new File(source, path).toPath();
                Files.createDirectories(target.getParent());
                Files.copy(new File(library, path).toPath(), target);
            }
            AtomicBoolean cancelled = new AtomicBoolean();
            LibraryArchive archive = new LibraryArchive(cancelled);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            assertEquals(1, archive.write(source, Collections.emptyList(), bytes));
            File staged = archive.unpack(new ByteArrayInputStream(bytes.toByteArray()), scratch.toFile());
            File destination = scratch.resolve("restored").toFile();
            HandheldBackup.list(staged).get(0).restore(destination, cancelled);
            for (String path : paths) {
                assertArrayEquals(path, Files.readAllBytes(new File(source, path).toPath()),
                        Files.readAllBytes(new File(destination, path).toPath()));
            }
        } finally {
            LibraryArchive.remove(scratch.toFile());
        }
    }
}
