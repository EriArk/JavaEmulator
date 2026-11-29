package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.graphics.Bitmap;
import androidx.test.core.app.ApplicationProvider;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MakeCodeProjectTest {
    private final Context context=ApplicationProvider.getApplicationContext();
    private static final String CONFIG="{\"name\":\"Board\",\"dependencies\":{\"device\":\"*\"},\"files\":[\"main.ts\"]}";

    @Test public void githubZipSelectsRootProjectAndReadsVendoredLibrary() throws Exception {
        File file=File.createTempFile("arcade-",".zip",context.getCacheDir());
        try {
            String[][] files={{"pxt.json",CONFIG},{"main.ts","game.splash('Ready')"},{"pxt_modules/device/pxt.json",CONFIG}};
            try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(file))) {
                for(String[] f:files){out.putNextEntry(new ZipEntry("repo-main/"+f[0]));out.write(f[1].getBytes(StandardCharsets.UTF_8));out.closeEntry();}
            }
            try(ZipFile zip=new ZipFile(file)) {
                JSONObject project=MakeCodeProject.zipFiles(zip);
                assertEquals("Board",MakeCodeProject.config(project).getString("name"));
                assertEquals(CONFIG,project.getString("pxt_modules/device/pxt.json"));
            }
        } finally {file.delete();}
    }
    @Test public void ordinaryCoverIsNotACartridge() throws Exception {
        Bitmap b=Bitmap.createBitmap(160,120,Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,bytes);b.recycle();
        assertFalse(MakeCodeProject.cartridge(new ByteArrayInputStream(bytes.toByteArray())));
    }
    @Test public void archiveRestoresSourceAndSettings() throws Exception {
        File scratch=Files.createTempDirectory(context.getCacheDir().toPath(),"arcade-backup").toFile();
        try {
            File lib=new File(scratch,"library"), dest=new File(scratch,"restore");
            String id=String.join("",Collections.nCopies(64,"a"));
            HandheldBackup card=new HandheldBackup(lib,"makecode",id,new Properties());
            Path dir=Files.createDirectories(new File(lib,card.card()).toPath());
            Path data=Files.createDirectories(new File(lib,card.data()).toPath());
            byte[] game=new JSONObject().put("pxt.json",CONFIG).put("main.ts","game.splash('Hi')").toString().getBytes(StandardCharsets.UTF_8);
            byte[] save="{\"settings\":\"{score:12}\"}".getBytes(StandardCharsets.UTF_8);
            Files.write(dir.resolve("card.properties"),"title=Board\n".getBytes(StandardCharsets.UTF_8));
            Files.write(dir.resolve("game.mkcd-arcade"),game);Files.write(data.resolve("storage.json"),save);
            AtomicBoolean cancelled=new AtomicBoolean();
            LibraryArchive archive=new LibraryArchive(cancelled);ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            assertEquals(1,archive.write(lib,Collections.emptyList(),bytes));
            File stage=archive.unpack(new ByteArrayInputStream(bytes.toByteArray()),scratch);
            HandheldBackup.list(stage).get(0).restore(dest,cancelled);
            assertArrayEquals(game,Files.readAllBytes(new File(dest,card.card()+"/game.mkcd-arcade").toPath()));
            assertArrayEquals(save,Files.readAllBytes(new File(dest,card.data()+"/storage.json").toPath()));
        } finally {LibraryArchive.remove(scratch);}
    }
}
