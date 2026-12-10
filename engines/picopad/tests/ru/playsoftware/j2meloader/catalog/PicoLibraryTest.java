/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

public class PicoLibraryTest {
    private static void entry(ZipOutputStream out,String name,String text) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        out.closeEntry();
    }
    @Test public void looseImportsAndCodeFolderAreRoutedToPico() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Path dir = Files.createTempDirectory(c.getCacheDir().toPath(), "pico-format");
        try {
            File script = dir.resolve("game.py").toFile();
            Files.write(script.toPath(), "import random, picogame as board".getBytes("UTF-8"));
            assertEquals(Collections.singleton(46), HandheldFormat.detect(c, Uri.fromFile(script),script.getName()));
            Files.write(script.toPath(), "import thumby".getBytes("UTF-8"));
            assertEquals(Collections.singleton(30), HandheldFormat.detect(c, Uri.fromFile(script),script.getName()));
            File bundle = dir.resolve("Puzzle.zip").toFile();
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(bundle))) {
                entry(out,"Puzzle/code.py","from helper import run\nrun()");
                entry(out,"Puzzle/helper.py","from picogame_game import setup");
                entry(out,"Puzzle/tiles.bin","123");
            }
            assertEquals(Collections.singleton(46), HandheldFormat.detect(c, Uri.fromFile(bundle), bundle.getName()));
            try (ZipFile zip = new ZipFile(bundle)) {
                ThumbyPackage game = ThumbyPackage.read(zip,true,"Puzzle",true);
                assertEquals("Puzzle",game.title);
                assertEquals("code.py",game.main);
                assertEquals(3,game.files.size());
            }
        } finally { LibraryArchive.remove(dir.toFile()); }
    }
    @Test public void circuitPythonFormatsPreserveAssetsAndSuggestPortableStage() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Path dir = Files.createTempDirectory(c.getCacheDir().toPath(), "pico-circuit");
        String stage = "import stage, ugame";
        Set<Integer> suggestions = new LinkedHashSet<>();
        try {
            Path script = dir.resolve("code.py");
            Files.write(script, stage.getBytes("UTF-8"));
            assertTrue(HandheldFormat.detect(c, Uri.fromFile(script.toFile()), "code.py", suggestions).isEmpty());
            assertEquals(Collections.singleton(46), suggestions);
            Files.write(script, (stage + "\nimport pew").getBytes("UTF-8"));
            assertEquals(Collections.singleton(45), HandheldFormat.detect(c, Uri.fromFile(script.toFile()), "code.py"));
            Files.write(script, "import displayio, board\npin = board.SW_UP".getBytes("UTF-8"));
            assertEquals(Collections.singleton(46), HandheldFormat.detect(c, Uri.fromFile(script.toFile()), "code.py"));
            File zipFile = dir.resolve("Dino.zip").toFile();
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zipFile))) {
                entry(out, "Dino/code.py", stage);
                entry(out, "Dino/lib/helper.py", "import picogame");
                entry(out, "Dino/tiles.bmp", "BM");
                entry(out, "Dino/jump.wav", "RIFF");
            }
            suggestions.clear();
            assertTrue(HandheldFormat.detect(c, Uri.fromFile(zipFile), zipFile.getName(), suggestions).isEmpty());
            assertEquals(Collections.singleton(46), suggestions);
            try (ZipFile zip = new ZipFile(zipFile)) {
                ThumbyPackage game = ThumbyPackage.read(zip, true, "Dino", true);
                assertEquals("code.py", game.main);
                assertTrue(game.files.keySet().containsAll(Arrays.asList("lib/helper.py", "tiles.bmp", "jump.wav")));
            }
            assertNotEquals(46, HandheldFormat.platform("picopad.uf2"));
        } finally { LibraryArchive.remove(dir.toFile()); }
    }
    @Test public void guestFilesAndPackageSurviveBackup() throws Exception {
        String id=InstrumentationRegistry.getArguments().getString("picoProbeId");
        assumeNotNull(id);
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File library=StoragePaths.library(context);
        Path scratch=Files.createTempDirectory(context.getCacheDir().toPath(),"pico-backup");
        String card="picopad/packages/"+id+"/";
        String[] paths={card+"card.properties",card+"game.zip","picopad/data/"+id+"/filesystem.json"};
        try {
            File source=scratch.resolve("source").toFile();
            for (String path:paths) {
                Path target=new File(source,path).toPath();
                Files.createDirectories(target.getParent()); Files.copy(new File(library,path).toPath(),target);
            }
            AtomicBoolean cancelled=new AtomicBoolean();
            LibraryArchive archive=new LibraryArchive(cancelled);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            assertEquals(1,archive.write(source,Collections.emptyList(),bytes));
            File staged=archive.unpack(new ByteArrayInputStream(bytes.toByteArray()),scratch.toFile());
            File dest=scratch.resolve("restored").toFile();
            HandheldBackup.list(staged).get(0).restore(dest,cancelled);
            for (String path:paths) assertEquals(path,SourceIdentity.sha256(new File(source,path)),SourceIdentity.sha256(new File(dest,path)));
        } finally { LibraryArchive.remove(scratch.toFile()); }
    }
}
