/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.net.Uri;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import static org.junit.Assert.*;

public class TizenWidgetTest {
    private static void entry(ZipOutputStream zip,String name,String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
    private static void widget(File file,String profile) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            entry(zip,"config.xml","<widget xmlns='http://www.w3.org/ns/widgets' xmlns:t='http://tizen.org/ns/widgets' width='320' height='480'>"
                    + "<name>Portable test</name><content src='./pages/play.html?level=1#start'/>" + profile + "</widget>");
            entry(zip,"pages/play.html","<!doctype html><title>Portable test</title>");
        }
    }
    @Test public void importAndRestoreWidgetWithNestedStartPageAndSave() throws Exception {
        org.junit.Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.TIZEN_PROBE);
        Context c = ApplicationProvider.getApplicationContext();
        File root = Files.createTempDirectory(c.getCacheDir().toPath(),"tizen-test").toFile();
        try {
            File archive = new File(root,"example.zip");
            widget(archive,"<t:application id='portable.test' package='portable'/><t:profile name='mobile'/>");
            try (ZipFile zip = new ZipFile(archive)) {
                TizenWidget w = TizenWidget.read(zip);
                assertNotNull(w);
                assertEquals("Portable test", w.title);
                assertEquals("mobile", w.profile);
                assertEquals(320, w.width);
                assertEquals("/pages/play.html?level=1#start",w.entryPoint(zip));
            }
            assertEquals(Collections.singleton(TizenWidget.SHELF),HandheldFormat.detect(c,Uri.fromFile(archive),archive.getName()));
            String id = SourceIdentity.sha256(archive);
            HandheldBackup backup = new HandheldBackup(root,"tizen",id,new Properties());
            File card = new File(root,backup.card()), data = new File(root,backup.data());
            assertTrue(card.mkdirs()); assertTrue(data.mkdirs());
            Files.copy(archive.toPath(),new File(card,"game.wgt").toPath());
            Files.write(new File(card,"card.properties").toPath(),"format=wgt".getBytes(StandardCharsets.UTF_8));
            byte[] save = "{\"score\":\"16\"}".getBytes(StandardCharsets.UTF_8);
            Files.write(new File(data,"storage.json").toPath(),save);
            File dest = new File(root,"restored");
            HandheldBackup.list(root).get(0).restore(dest,new AtomicBoolean());
            assertArrayEquals(save, Files.readAllBytes(new File(dest,backup.data()+"/storage.json").toPath()));
            assertEquals(id, SourceIdentity.sha256(new File(dest,backup.card()+"/game.wgt")));
            widget(archive,"");
            try (ZipFile zip = new ZipFile(archive)) { assertNull(TizenWidget.read(zip)); }
        } finally { LibraryArchive.remove(root); }
    }
}
