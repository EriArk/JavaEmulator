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

public class PewLibraryTest {
    private static void entry(ZipOutputStream out,String name,String text) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        out.closeEntry();
    }
    @Test public void looseImportsAndCodeFolderAreRoutedToPew() throws Exception {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Path dir = Files.createTempDirectory(c.getCacheDir().toPath(), "pew-format");
        try {
            File script = dir.resolve("game.py").toFile();
            Files.write(script.toPath(), "import random, pew as board".getBytes("UTF-8"));
            assertEquals(Collections.singleton(45), HandheldFormat.detect(c, Uri.fromFile(script),script.getName()));
            Files.write(script.toPath(), "import thumby".getBytes("UTF-8"));
            assertEquals(Collections.singleton(30), HandheldFormat.detect(c, Uri.fromFile(script),script.getName()));
            File bundle = dir.resolve("Puzzle.zip").toFile();
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(bundle))) {
                entry(out,"Puzzle/code.py","from helper import run\nrun()");
                entry(out,"Puzzle/helper.py","from pew import Pix");
                entry(out,"Puzzle/tiles.bin","123");
            }
            assertEquals(Collections.singleton(45), HandheldFormat.detect(c, Uri.fromFile(bundle), bundle.getName()));
            try (ZipFile zip = new ZipFile(bundle)) {
                ThumbyPackage game = ThumbyPackage.read(zip,true,"Puzzle",true);
                assertEquals("Puzzle",game.title);
                assertEquals("code.py",game.main);
                assertEquals(3,game.files.size());
            }
        } finally { LibraryArchive.remove(dir.toFile()); }
    }
    @Test public void guestFilesAndPackageSurviveBackup() throws Exception {
        String id=InstrumentationRegistry.getArguments().getString("pewProbeId");
        assumeNotNull(id);
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File library=StoragePaths.library(context);
        Path scratch=Files.createTempDirectory(context.getCacheDir().toPath(),"pew-backup");
        String card="pewpew/packages/"+id+"/";
        String[] paths={card+"card.properties",card+"game.zip","pewpew/data/"+id+"/filesystem.json"};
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
