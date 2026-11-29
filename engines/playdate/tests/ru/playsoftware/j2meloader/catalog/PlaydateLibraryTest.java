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

public class PlaydateLibraryTest {
    private static void entry(ZipOutputStream out,String name,String text) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        out.closeEntry();
    }
    @Test public void rewrappingPdxKeepsIdentity() throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Set<String> identities=new HashSet<>();
        for (String prefix:new String[]{"", "Alternate name.pdx/"}) {
            File archive=File.createTempFile("pdx-test",".zip",c.getCacheDir());
            try {
                try (ZipOutputStream out=new ZipOutputStream(new FileOutputStream(archive))) {
                    if (prefix.isEmpty()) entry(out,"main.pdz","program");
                    entry(out,prefix+"pdxinfo","name=Test game\n");
                    if (!prefix.isEmpty()) {
                        entry(out,prefix+"main.pdz","program");
                        entry(out,"__MACOSX/._pdxinfo","resource fork");
                    }
                }
                assertEquals(Collections.singleton(44),HandheldFormat.detect(c,Uri.fromFile(archive),archive.getName()));
                try (ZipFile zip=new ZipFile(archive)) {
                    PlaydatePackage pdx=PlaydatePackage.read(zip);
                    assertNotNull(pdx);
                    identities.add(pdx.identity(zip));
                }
            } finally { Files.deleteIfExists(archive.toPath()); }
        }
        assertEquals(1,identities.size());
    }
    @Test public void installedGameSaveAndCoverSurviveBackup() throws Exception {
        String id=InstrumentationRegistry.getArguments().getString("celesteId");
        assumeNotNull(id);
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File library=StoragePaths.library(context);
        Path scratch=Files.createTempDirectory(context.getCacheDir().toPath(),"pdx-backup");
        String card="playdate/packages/"+id+"/";
        String[] paths={card+"card.properties",card+"game.pdx.zip",card+"cover.png","playdate/data/"+id+"/com.hteumeuleu.celeste/game.json"};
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
