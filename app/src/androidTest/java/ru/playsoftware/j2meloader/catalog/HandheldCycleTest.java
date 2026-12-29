/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import org.junit.*;
import static org.junit.Assert.*;
import ru.playsoftware.j2meloader.applist.AppItem;
import io.github.eriark.abyssme.storage.StoragePaths;

/** Runs against maintainer-supplied files; never restores into the user's library. */
public class HandheldCycleTest {
    private Context c;
    private File source, work, files;
    private final AtomicBoolean cancel=new AtomicBoolean();
    @Before public void setup() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("handheldCycle")));
        c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        source=StoragePaths.library(c);
        work=Files.createTempDirectory(c.getCacheDir().toPath(),"handheld-cycle").toFile();
        files=new File(c.getExternalFilesDir(null),"cycle-fixtures");
    }
    @After public void cleanup() throws Exception { if(work!=null)LibraryArchive.remove(work); }
    @Test public void indexedAndInstalledDocumentCompareByProviderAndId() {
        String indexed = "content://test.documents/tree/primary%3AROMs/document/primary%3AROMs%2FGame%20(1991).zip";
        String direct = "content://test.documents/document/primary%3AROMs%2FGame%20%281991%29.zip";
        assertEquals(SourceIdentity.libraryKey(indexed), SourceIdentity.libraryKey(direct));
        assertNotEquals(SourceIdentity.libraryKey(indexed), SourceIdentity.libraryKey(direct.replace("1991","1992")));
        assertNotEquals(SourceIdentity.libraryKey(indexed), SourceIdentity.libraryKey(direct.replace("test.documents","other.documents")));
        assertNotEquals(SourceIdentity.libraryKey(indexed), SourceIdentity.libraryKey(direct + "?variant=2"));
    }
    @Test public void zeeboFixtureRoundTripAndRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.BREW_PROBE);
        verifyInstalledArchive(55, "zeebo", "package.bin");
    }

    @Test public void gp2xFixtureRoundTripAndRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.GP2X_PROBE);
        verifyInstalledArchive(56, "gp2x", "card.pkg");
    }

    @Test public void wizFixtureRoundTripAndRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.WIZ_PROBE);
        verifyInstalledArchive(57, "wiz", "card.pkg");
    }

    @Test public void caanooFixtureRoundTripAndRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.CAANOO_PROBE);
        verifyInstalledArchive(58, "caanoo", "card.pkg");
    }

    @Test public void gnexFixtureRoundTripAndRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.GNEX_PROBE);
        verifyInstalledArchive(59, "gnex", "game.sgs");
    }

    @Test public void zaurusSparseDriveRoundTrip() throws Exception {
        File fixture = new File(work,"fixture");
        String card = "zaurus/packages/" + String.join("", Collections.nCopies(64,"a"));
        File machine = new File(fixture,card + "/machine");
        Files.createDirectories(machine.toPath());
        Files.write(new File(machine.getParentFile(),"card.properties").toPath(), "title=Disk check".getBytes("UTF-8"));
        long size = 4095737856L;
        try (RandomAccessFile raw = new RandomAccessFile(new File(machine,"microdrive.img"),"rw")) {
            raw.setLength(size);
            raw.writeInt(0x12345678);
            raw.seek(size-4);
            raw.writeInt(0x456789ab);
        }
        File backup = new File(work,"backup.zip");
        LibraryArchive archive = new LibraryArchive(cancel);
        try (OutputStream out = new FileOutputStream(backup)) {
            assertEquals(1,archive.write(fixture,Collections.emptyList(),out));
        }
        assertTrue(backup.length() < 65536);
        File dest = new File(work,"restored");
        try (InputStream in = new FileInputStream(backup)) {
            File stage = archive.unpack(in,work);
            HandheldBackup.list(stage).get(0).restore(dest,cancel);
        }
        File output = new File(work,"disk");
        ZaurusDiskBackup.decode(new File(dest,card + "/machine/" + ZaurusDiskBackup.PORTABLE),output);
        try (RandomAccessFile raw = new RandomAccessFile(output,"r")) {
            assertEquals(size,raw.length());
            assertEquals(0x12345678,raw.readInt());
            raw.seek(size/2);
            assertEquals(0,raw.readInt());
            raw.seek(size-4);
            assertEquals(0x456789ab,raw.readInt());
        }
    }

    @Test public void desktopFlashImportAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.FLASH_PROBE);
        File dir = new File(files, "adobeflash");
        File fly = new File(dir, "FlyGuy.swf"), runner = new File(dir, "Canabalt.swf");
        Assume.assumeTrue(fly.isFile() && runner.isFile());
        ExternalLibrary.PackageProvider desktop = ExternalLibrary.packageProvider(84);
        ExternalLibrary.PackageProvider lite = ExternalLibrary.packageProvider(13);
        Uri game = Uri.fromFile(fly);
        assertEquals(new HashSet<>(Arrays.asList(13,84)), HandheldFormat.detect(c, game, fly.getName()));
        ExternalLibrary.Item original = desktop.install(c, game);
        assertEquals(84, original.platformId());
        ExternalLibrary.Item moved = lite.install(c, game);
        assertEquals(13, moved.platformId());
        assertEquals(original.getId(), moved.getId());
        assertEquals(original.getPath(), desktop.install(c, game).getPath());
        assertEquals(84, desktop.install(c, Uri.fromFile(runner)).platformId());
        assertEquals(1, desktop.read(c).stream().filter(item -> original.getPath().equals(item.getPath())).count());
        File bundle = new File(work, "several.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
            for (String name : Arrays.asList("assets/level.swf","start.swf")) {
                zip.putNextEntry(new ZipEntry(name));
                Files.copy(fly.toPath(), zip);
            }
        }
        Context scratch = isolated(new File(work, "selected"));
        Uri uri = Uri.fromFile(bundle);
        try { desktop.install(scratch, uri); fail("Expected starting movie selection"); }
        catch (ExternalLibrary.EntrySelection choice) {
            assertEquals(Arrays.asList("assets/level.swf","start.swf"),choice.entries);
        }
        ExternalLibrary.Item chosen = desktop.installEntry(scratch, uri, "start.swf");
        assertEquals(chosen.getId(), desktop.install(scratch, uri).getId());
        Properties info = new Properties();
        try (InputStream in = new FileInputStream(new File(chosen.getArtworkDirectory(),"card.properties"))) { info.load(in); }
        assertEquals("start.swf", info.getProperty("entry"));
        verifyInstalledArchive(84, "flash", "game.swf");
    }

    @Test public void nspireDocumentsFirmwareAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.NSPIRE_PROBE);
        File dir = new File(files, "nspire");
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(89);
        for (String name : Arrays.asList("boot.rom", "flash.img", "system.tcc2"))
            provider.installSystemFile(c, Uri.fromFile(new File(dir, name)), null);
        for (String name : Arrays.asList("2048", "Classical Snake", "Color Tetris", "Minesweeper")) {
            File document = new File(dir, name + ".tns");
            Uri uri = Uri.fromFile(document);
            assertEquals(Collections.singleton(89), HandheldFormat.detect(c, uri, document.getName()));
            ExternalLibrary.Item card = provider.install(c, uri);
            File wrapped = new File(work, "wrapped.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(wrapped))) {
                zip.putNextEntry(new ZipEntry("Documents/" + document.getName()));
                Files.copy(document.toPath(), zip);
            }
            assertEquals(Collections.singleton(89), HandheldFormat.detect(c, Uri.fromFile(wrapped), wrapped.getName()));
            assertEquals(card.getPath(), provider.install(c, Uri.fromFile(wrapped)).getPath());
        }
        assertFalse(NspireDocument.filename("btrom.img.tns"));
        verifyInstalledArchive(89, "nspire", "game.tns");
    }

    @Test public void motoMagxPackageAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.MOTOMAGX_PROBE);
        int shelf = MotoMagxPackage.SHELF;
        File[] games = new File(files, "motomagx").listFiles(f -> MotoMagxPackage.extension(f.getName()));
        assertNotNull(games);
        assertTrue(games.length > 0);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(shelf);
        for (File game : games) {
            Uri uri = Uri.fromFile(game);
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c, uri, game.getName()));
            ExternalLibrary.Item card = provider.install(c, uri);
            assertTrue(new File(card.getArtworkDirectory(), "icon.png").length() > 0);
            File wrapper = new File(work,"game.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(wrapper))) {
                zip.putNextEntry(new ZipEntry("downloads/" + game.getName()));
                Files.copy(game.toPath(), zip);
            }
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c,Uri.fromFile(wrapper),"game.zip"));
            assertEquals(card.getPath(),provider.install(c,Uri.fromFile(wrapper)).getPath());
        }
        verifyInstalledArchive(shelf,"motomagx","game.mgx");
    }

    @Test public void motoEzxPackageAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.MOTOEZX_PROBE);
        int shelf = MotoEzxPackage.SHELF;
        File[] games = new File(files, "motoezx").listFiles(f -> MotoEzxPackage.extension(f.getName()));
        assertNotNull(games);
        assertTrue(games.length > 0);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(shelf);
        for (File game : games) {
            Uri uri = Uri.fromFile(game);
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c, uri, game.getName()));
            ExternalLibrary.Item card = provider.install(c, uri);
            assertTrue(new File(card.getArtworkDirectory(), "icon.png").length() > 0);
            File wrapper = new File(work,"game.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(wrapper))) {
                zip.putNextEntry(new ZipEntry("downloads/" + game.getName()));
                Files.copy(game.toPath(), zip);
            }
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c,Uri.fromFile(wrapper),"game.zip"));
            assertEquals(card.getPath(),provider.install(c,Uri.fromFile(wrapper)).getPath());
        }
        File bundle = new File(files,"motoezx/Jump-and-Blob.zip");
        if (bundle.isFile()) {
            ExternalLibrary.Item withData = provider.install(c,Uri.fromFile(bundle));
            File data = new File(withData.getArtworkDirectory(),"carddata.zip");
            try (ZipFile archive = new ZipFile(data)) {
                assertNotNull(archive.getEntry("games/data/jnb/windy_mountainpath.scn"));
            }
            File mpkg = new File(bundle.getParentFile(),"JumpnBlob.mpkg");
            assertEquals(withData.getPath(),provider.install(c,Uri.fromFile(mpkg)).getPath());
            assertTrue(data.isFile());
        }
        verifyInstalledArchive(shelf,"motoezx","game.mpkg");
    }

    @Test public void casioAddinsAndBackup() throws Exception {
        verifyCasio("casio", 85, ".g1a");
    }
    @Test public void prizmAddinsAndBackup() throws Exception {
        verifyCasio("prizm", 86, ".g3a");
    }
    private void verifyCasio(String engine, int shelf, String extension) throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.CASIO_PROBE);
        File[] games = new File(files, engine).listFiles(f -> f.getName().toLowerCase(Locale.ROOT).endsWith(extension));
        assertNotNull(games);
        assertTrue(games.length > 0);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(shelf);
        for (File game : games) {
            Uri uri = Uri.fromFile(game);
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c, uri, game.getName()));
            ExternalLibrary.Item card = provider.install(c, uri);
            assertNotEquals("Default", card.getTitle());
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(new File(card.getArtworkDirectory(), "icon.png").getPath(), options);
            assertEquals(shelf == 86 ? 92 : 30, options.outWidth);
            assertEquals(shelf == 86 ? 64 : 17, options.outHeight);
            File bundle = new File(work, "addin.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(bundle))) {
                zip.putNextEntry(new ZipEntry("apps/" + game.getName()));
                Files.copy(game.toPath(), zip);
            }
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c, Uri.fromFile(bundle), bundle.getName()));
            assertEquals(card.getPath(), provider.install(c, Uri.fromFile(bundle)).getPath());
        }
        File bundle = new File(files, engine + "/LaserLogic.zip");
        if (bundle.isFile()) {
            ExternalLibrary.Item card = provider.install(c, Uri.fromFile(bundle));
            File data = new File(source, engine + "/data/" + new File(card.getPath()).getName() + "/fls0/LASER.dat");
            assertTrue(data.length() > 0);
            assertEquals(card.getId(), provider.install(c, Uri.fromFile(bundle)).getId());
        }
        verifyInstalledArchive(shelf, engine, "addin" + extension);
    }

    @Test public void tinyArcadeGameAndSdBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.TINYARCADE_PROBE);
        File fixture = new File(files,"tinyarcade/CutieCritters.zip");
        Assume.assumeTrue(fixture.isFile());
        Uri uri = Uri.fromFile(fixture);
        assertEquals(Collections.singleton(83), HandheldFormat.detect(c,uri,fixture.getName()));
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(83);
        String first = provider.install(c,uri).getPath();
        assertEquals(first,provider.install(c,uri).getPath());
        File card = new File(source,"tinyarcade/packages/" + new File(first).getName());
        assertTrue(new File(card,"sd/CutieCritters/CutieCritters.SAV").isFile());
        assertTrue(new File(card,"icon.png").isFile());
        verifyInstalledArchive(83,"tinyarcade","game.bin");
    }

    @Test public void gamebuinoMetaGameAndSdBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.GAMEBUINOMETA_PROBE);
        File fixture = new File(files,"gamebuinometa/Gruniozerca.zip");
        Assume.assumeTrue(fixture.isFile());
        Uri uri = Uri.fromFile(fixture);
        assertEquals(Collections.singleton(82), HandheldFormat.detect(c,uri,fixture.getName()));
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(82);
        String first = provider.install(c,uri).getPath();
        assertEquals(first,provider.install(c,uri).getPath());
        assertEquals(1,provider.read(c).stream().filter(item -> first.equals(item.getPath())).count());
        File card = new File(source,"gamebuinometa/packages/" + new File(first).getName());
        // The author ships gruniozerca.bin, but the SDK opens gruniozerca-meta/SFX.
        assertTrue(new File(card,"sd/gruniozerca-meta/SFX").isDirectory());
        verifyInstalledArchive(82,"gamebuinometa","game.bin");
    }

    @Test public void blackBerry10WebWorksImportAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.BB10_PROBE);
        File game = new File(files, "bb10-check/Yasminoku.bar");
        Assume.assumeTrue(game.isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(81);
        Uri uri = Uri.fromFile(game);
        assertEquals(Collections.singleton(81), HandheldFormat.detect(c, uri, game.getName()));
        String first = provider.install(c, uri).getPath();
        assertEquals(first, provider.install(c, uri).getPath());
        assertEquals(1, provider.read(c).stream().filter(item -> first.equals(item.getPath())).count());
        verifyInstalledArchive(81, "bb10", "game.bar");
    }

    @Test public void explorerApplicationResourcesAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.EXPLORER_PROBE);
        File dir = new File(files,"explorer");
        File game = new File(dir,"PetPad.lf2");
        Assume.assumeTrue(game.isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(80);
        File system = new File(dir,"Firmware-Base.lfp");
        provider.installSystemFile(c,Uri.fromFile(system),null);
        assertFalse(HandheldFormat.detect(c,Uri.fromFile(system),system.getName()).contains(80));
        for (File src : new File[]{game, new File(dir,"PetPad.zip")}) {
            Uri uri = Uri.fromFile(src);
            assertEquals(Collections.singleton(80),HandheldFormat.detect(c,uri,src.getName()));
            provider.install(c,uri);
        }
        assertEquals(1,provider.read(c).stream().filter(g -> "Pet Pad".equals(g.getTitle())).count());
        verifyInstalledArchive(80,"explorer","game.zip");
    }

    @Test public void didjFirmwareGameAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.DIDJ_PROBE);
        File dir=new File(files,"didj");
        File game=new File(dir,"POW.lfp");
        Assume.assumeTrue(game.isFile());
        ExternalLibrary.PackageProvider provider=ExternalLibrary.packageProvider(79);
        for (File f:Objects.requireNonNull(dir.listFiles())) {
            if (!f.getName().startsWith("DIDJ-0x000E")) continue;
            Uri uri=Uri.fromFile(f);
            assertFalse(HandheldFormat.detect(c,uri,f.getName()).contains(79));
            provider.installSystemFile(c,uri,null);
        }
        Uri uri=Uri.fromFile(game);
        assertEquals(Collections.singleton(79),HandheldFormat.detect(c,uri,game.getName()));
        provider.install(c,uri);
        provider.install(c,uri);
        verifyInstalledArchive(79,"didj","game.didj");
    }

    @Test public void zaurusPackagesFirmwareAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.ZAURUS_PROBE);
        File dir = new File(files,"zaurus");
        Assume.assumeTrue(new File(dir,"same.zip").isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(78);
        for (String name : new String[]{"same_0.3.0_arm.ipk","same.zip","ztappy_0.9.1_arm.ipk"}) {
            Uri uri = Uri.fromFile(new File(dir,name));
            assertEquals(Collections.singleton(78),HandheldFormat.detect(c,uri,name));
            provider.install(c,uri);
        }
        for (String name : new String[]{"SYSTC300.DBK","xlfag.tar.gz"})
            provider.installSystemFile(c,Uri.fromFile(new File(dir,name)),null);
        verifyInstalledArchive(78,"zaurus","game.ipk");
    }

    @Test public void wenquxingFlashFirmwareAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.WQX_PROBE);
        File dir = new File(files, "wqx");
        Assume.assumeTrue(new File(dir, "Golden Heroes.fls").isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(77);
        for (String name : new String[]{"Golden Heroes.fls", "Golden Heroes.zip"}) {
            Uri uri = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(77), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        provider.installSystemFile(c, Uri.fromFile(new File(dir, "system.zip")), null);
        File rom = new File(source, "wqx/system/obj_lu.bin");
        assertEquals(SourceIdentity.sha256(new File(dir, "obj_lu.bin")), SourceIdentity.sha256(rom));
        verifyInstalledArchive(77, "wqx", "game.fls");
    }

    @Test public void bbkGameAndFirmwareRoundTrip() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.BBK_PROBE);
        File dir = new File(files, "bbk");
        Assume.assumeTrue(new File(dir, "gomoku.gam").isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(76);
        for (String name : new String[]{"gomoku.gam", "gomoku.zip", "road.gam"}) {
            Uri game = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(76), HandheldFormat.detect(c, game, name));
            provider.install(c, game);
        }
        provider.installSystemFile(c, Uri.fromFile(new File(dir, "firmware.zip")), "a4988");
        assertArrayEquals(Files.readAllBytes(new File(dir, "8.BIN").toPath()),
                Files.readAllBytes(new File(source, "bbk/system/bbkemu/a4988/8.BIN").toPath()));
        assertTrue(new File(source, "bbk/system/bbkemu/a4988/E.BIN").length() == 2097152);
        verifyInstalledArchive(76, "bbk", "game.gam");
    }

    @Test public void lavaProgramsPackagesAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.LAVAX_PROBE);
        File dir = new File(files, "lavax");
        Assume.assumeTrue(new File(dir, "Tetris.lav").isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(75);
        for (String name : new String[]{"Tetris.lav", "Tetris.zip", "Strategy1.pac", "BomberMan.zip"}) {
            Uri uri = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(75), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        File packages = new File(source, "lavax/packages");
        String tetris = SourceIdentity.sha256(new File(dir, "Tetris.lav"));
        assertEquals(tetris, SourceIdentity.sha256(new File(packages, tetris + "/content/game.lav")));
        String bomber = SourceIdentity.sha256(new File(dir, "BomberMan.zip"));
        assertTrue(new File(packages, bomber + "/content/LavaData/bombr.dat").length() > 0);
        byte[] noProgram = new byte[18];
        System.arraycopy(new byte[]{80, 65, 67, 32}, 0, noProgram, 0, 4);
        assertFalse(LavaPackage.playable(new ByteArrayInputStream(noProgram), "data.pac"));
        verifyInstalledArchive(75, "lavax", null);
    }

    @Test public void letcoolGameAndInstrumentImport() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.SPMP8000_PROBE);
        File dir = new File(files, "spmp8000");
        File game = new File(dir, "GoBang.bin");
        Assume.assumeTrue(game.isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(74);
        for (String name : new String[]{"GoBang.bin", "GoBang.zip"}) {
            Uri uri = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(74), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        String id = SourceIdentity.sha256(game);
        File card = new File(source, "spmp8000/packages/" + id);
        assertEquals(id, SourceIdentity.sha256(new File(card, "content/game.bin")));
        assertTrue(new File(card, "icon.png").length() > 0);
        File tones = new File(dir, "tonelib.bin");
        assertFalse(HandheldFormat.detect(c, Uri.fromFile(tones), tones.getName()).contains(74));
        provider.installSystemFile(c, Uri.fromFile(tones), null);
        assertEquals(SourceIdentity.sha256(tones), SourceIdentity.sha256(new File(source, "spmp8000/system/spmp8000/tonelib.bin")));
        verifyInstalledArchive(74, "spmp8000", "content/game.bin");
    }

    private int exenArtworkPid() {
        android.app.ActivityManager am = c.getSystemService(android.app.ActivityManager.class);
        for (android.app.ActivityManager.RunningAppProcessInfo proc : am.getRunningAppProcesses()) {
            if ((c.getPackageName() + ":exen_artwork").equals(proc.processName)) return proc.pid;
        }
        return 0;
    }

    @Test public void exenArtworkWorkerCanRestartWithoutLosingACard() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.EXEN_PROBE);
        ExternalLibrary.PackageProvider library = ExternalLibrary.packageProvider(73);
        // Ordinary empty resource directory, unique to this test installation.
        java.nio.ByteBuffer bytes = java.nio.ByteBuffer.allocate(80).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        bytes.putInt(0x4558454e).put(20, (byte)'A').putInt(56, 60);
        bytes.putLong(64, UUID.randomUUID().getLeastSignificantBits());
        File fixture = new File(work, "art-worker.exn");
        Files.write(fixture.toPath(), bytes.array());
        Uri uri = Uri.fromFile(fixture);
        String id = SourceIdentity.sha256(fixture);
        File card = new File(source, "exen/packages/" + id);
        File marker = new File(card, "package-art-v2");

        Context unavailable = new android.content.ContextWrapper(c) {
            @Override public String getPackageName() { return "missing.exen.provider"; }
        };
        assertFalse(card.exists());
        try {
            library.install(unavailable, uri);
            assertTrue(marker.isFile());
            assertEquals(id, SourceIdentity.sha256(new File(card, "game.exn")));
            assertTrue(marker.setLastModified(1000000L));
            long firstAttempt = marker.lastModified();
            library.read(c);
            assertEquals(firstAttempt, marker.lastModified());

            String authority = c.getPackageName() + ".exen.artwork";
            int pid;
            try (android.content.ContentProviderClient client =
                         c.getContentResolver().acquireUnstableContentProviderClient(authority)) {
                assertNotNull(client);
                client.call("extract", id, null);
                pid = exenArtworkPid();
                assertTrue(pid > 0 && pid != android.os.Process.myPid());
                android.os.Process.killProcess(pid);
                boolean disconnected = false;
                for (int i = 0; i < 30 && !disconnected; i++) {
                    try { client.call("extract", id, null); android.os.SystemClock.sleep(20); }
                    catch (android.os.DeadObjectException expected) { disconnected = true; }
                }
                assertTrue(disconnected);
            }
            library.install(c, uri);
            assertFalse(marker.exists());
            library.read(c);
            int replacementPid = exenArtworkPid();
            assertTrue(replacementPid > 0 && replacementPid != pid);
            assertTrue(marker.isFile());
            assertEquals(id, SourceIdentity.sha256(new File(card, "game.exn")));
        } finally {
            LibraryArchive.remove(card);
        }
    }

    @Test public void exenImportAndRestore() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.EXEN_PROBE);
        File dir = new File(files, "exen");
        File game = new File(dir, "cobra.exn");
        Assume.assumeTrue(game.isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(73);
        provider.installSystemFile(c, Uri.fromFile(new File(dir, "system.zip")), null);
        File firmware = new File(source, "exen/system/gensimu.exe");
        assertEquals("4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189", SourceIdentity.sha256(firmware));
        for (String name : new String[]{"cobra.exn", "cobra.zip"}) {
            Uri uri = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(73), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        File card = new File(source, "exen/packages/" + SourceIdentity.sha256(game));
        assertEquals(SourceIdentity.sha256(game), SourceIdentity.sha256(new File(card, "game.exn")));
        provider.read(c);
        assertTrue(new File(card, "icon.png").length() > 0);
        File invalid = new File(work, "invalid.exn");
        Files.write(invalid.toPath(), new byte[]{78,69,88,69});
        assertFalse(HandheldFormat.detect(c,Uri.fromFile(invalid),invalid.getName()).contains(73));
        verifyInstalledArchive(73, "exen", "game.exn");
    }

    @Test public void coolbarImportAndRestore() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.COOLBAR_PROBE);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(72);
        File dir = new File(files, "coolbar");
        File game = new File(dir, "Doodle Jump.cbe");
        Assume.assumeTrue(game.isFile());
        for (String name : new String[]{"Whac-a-Mole.cbe", "Doodle Jump.cbe", "Fruit Master.cbe", "Diamond 3.cbe"}) {
            Uri uri = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(72), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        int count = provider.read(c).size();
        File archive = new File(dir, "doodle.zip");
        assertEquals(Collections.singleton(72), HandheldFormat.detect(c, Uri.fromFile(archive), archive.getName()));
        provider.install(c, Uri.fromFile(archive));
        assertEquals(count, provider.read(c).size());
        File bundle = new File(dir, "doodle-resources.zip");
        File isolatedLibrary = new File(work, "bundle-library");
        provider.install(isolated(isolatedLibrary), Uri.fromFile(bundle));
        File packed = new File(isolatedLibrary, "coolbar/packages/" + SourceIdentity.sha256(bundle) + "/content/handset");
        assertEquals(SourceIdentity.sha256(game), SourceIdentity.sha256(new File(packed, game.getName())));
        assertTrue(new File(packed, "assets/test.cbd").isFile());
        File invalid = new File(work, "wrong.cbe");
        Files.write(invalid.toPath(), new byte[256]);
        assertFalse(HandheldFormat.detect(c, Uri.fromFile(invalid), invalid.getName()).contains(72));
        verifyInstalledArchive(72, "coolbar", "game.cbe");
    }

    @Test public void mythroadImportAndRestore() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.MYTHROAD_PROBE);
        File dir = new File(files, "mythroad");
        Assume.assumeTrue(new File(dir, "whiteNoAI240.mrp").isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(71);
        for (String name : new String[]{"whiteNoAI240.mrp", "gamedemo_mtk_240.mrp"}) {
            Uri uri = Uri.fromFile(new File(dir, name));
            assertEquals(Collections.singleton(71), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        int count = provider.read(c).size();
        Uri zip = Uri.fromFile(new File(dir, "reversi.zip"));
        assertEquals(Collections.singleton(71), HandheldFormat.detect(c, zip, "reversi.zip"));
        provider.install(c, zip);
        assertEquals(count, provider.read(c).size());
        File plugin = new File(dir, "advbar.mrp");
        provider.installSystemFile(c, Uri.fromFile(plugin), null);
        assertEquals(SourceIdentity.sha256(plugin), SourceIdentity.sha256(new File(source, "mythroad/system/plugins/advbar.mrp")));
        File bundle = new File(dir, "optwar.zip");
        assertEquals(Collections.singleton(71), HandheldFormat.detect(c, Uri.fromFile(bundle), "optwar.zip"));
        provider.install(c, Uri.fromFile(bundle));
        File companions = new File(source, "mythroad/packages/" + SourceIdentity.sha256(bundle) + "/companions/plugins");
        assertTrue(new File(companions, "advbar.mrp").isFile());
        verifyInstalledArchive(71, "mythroad", "game.mrp");
    }

    @Test public void snowFishImportAndRestore() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.SNOWFISH_PROBE);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(70);
        File dir = new File(files, "snowfish");
        File archive = new File(dir, "tiaoyuetuya.zip");
        Assume.assumeTrue(archive.isFile());
        Uri zip = Uri.fromFile(archive);
        assertEquals(Collections.singleton(70), HandheldFormat.detect(c, zip, archive.getName()));
        provider.install(c, zip);
        int count = provider.read(c).size();
        File app = new File(dir, "tiaoyuetuya_qvga_snowfishv2.app");
        assertEquals(Collections.singleton(70), HandheldFormat.detect(c, Uri.fromFile(app), app.getName()));
        provider.install(c, Uri.fromFile(app));
        assertEquals(count, provider.read(c).size());
        verifyInstalledArchive(70, "snowfish", "game.app");

        File bundled = new File(work, "companions.zip");
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(new FileOutputStream(bundled))) {
            out.putNextEntry(new java.util.zip.ZipEntry("nested/game.res"));
            out.write(1);
            out.closeEntry();
            out.putNextEntry(new java.util.zip.ZipEntry("nested/game.app"));
            Files.copy(app.toPath(), out);
            out.closeEntry();
        }
        File separateLibrary = new File(work, "companions-library");
        provider.install(isolated(separateLibrary), Uri.fromFile(bundled));
        String identity = SourceIdentity.sha256(bundled);
        File preserved = new File(separateLibrary, "snowfish/packages/" + identity + "/game.zip");
        assertEquals(identity, SourceIdentity.sha256(preserved));
    }

    @Test public void picoSystemImportAndRestore() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.PICOSYSTEM_PROBE);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(69);
        File inputs = new File(files, "picosystem");
        provider.installSystemFile(c, Uri.fromFile(new File(inputs, "bootrom.bin")), null);
        for (String name : new String[]{"invader.uf2", "match3.uf2", "pikart.uf2"}) {
            Uri uri = Uri.fromFile(new File(inputs, name));
            assertEquals(Collections.singleton(69), HandheldFormat.detect(c, uri, name));
            provider.install(c, uri);
        }
        File zip = new File(inputs, "invader.zip");
        assertEquals(Collections.singleton(69), HandheldFormat.detect(c, Uri.fromFile(zip), zip.getName()));
        int before = provider.read(c).size();
        provider.install(c, Uri.fromFile(zip));
        assertEquals(before, provider.read(c).size());
        verifyInstalledArchive(69, "picosystem", "game.uf2");
    }

    @Test public void hiptopImportAndRestore() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.HIPTOP_PROBE);
        File pack = new File(files, "hiptop-system.zip");
        Assume.assumeTrue(pack.isFile());
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(68);
        provider.installSystemFile(c, Uri.fromFile(pack), null);
        for (String sample : new String[]{"football.bndl", "predictoball.bndl", "train.jar"}) {
            File game = new File(files, sample);
            assertTrue(game.isFile());
            assertEquals(Collections.singleton(68), HandheldFormat.detect(c, Uri.fromFile(game), sample));
            assertEquals(68, provider.install(c,Uri.fromFile(game)).platformId());
        }
        File wrapper = new File(work,"wrapped.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(wrapper))) {
            zip.putNextEntry(new ZipEntry("SDK/football.bndl"));
            Files.copy(new File(files,"football.bndl").toPath(),zip);
        }
        assertEquals(Collections.singleton(68),HandheldFormat.detect(c,Uri.fromFile(wrapper),"wrapped.zip"));
        int installed = provider.read(c).size();
        assertEquals(68,provider.install(c,Uri.fromFile(wrapper)).platformId());
        assertEquals(installed,provider.read(c).size());
        // Keep the stable original source associated with the game after the duplicate check.
        provider.install(c,Uri.fromFile(new File(files,"football.bndl")));
        File legacy = new File(work,"midlet.jar");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(legacy))) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            zip.write("MIDlet-Name: Example\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        assertTrue(HandheldFormat.detect(c,Uri.fromFile(legacy),"midlet.jar").isEmpty());
        File football = new File(source, "hiptop/packages/715235ad3352cc7da916520f2cb8aa6aa8c135df759616a06b8d877e5eba9a3c");
        android.graphics.Bitmap splash = android.graphics.BitmapFactory.decodeFile(new File(football,"cover.png").getPath());
        assertNotNull(splash);
        try {
            // The yellow handset in the original splash uses the SDK's BGR565 palette.
            int pixel = splash.getPixel(20,86);
            assertEquals(255,android.graphics.Color.red(pixel));
            assertTrue(android.graphics.Color.green(pixel) >= 240);
            assertEquals(0,android.graphics.Color.blue(pixel));
        } finally { splash.recycle(); }
        verifyInstalledArchive(68, "hiptop", "game.pkg");
    }

    @Test public void blackBerryRoundTripAndRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.BLACKBERRY_PROBE);
        verifyInstalledArchive(60, "blackberry", "game.cod");
    }

    @Test public void webOsGameBackups() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.WEBOS_PDK_PROBE);
        verifyInstalledArchive(18, "webos", "game.ipk");
    }

    @Test public void badaNativeAndMarmaladeRouting() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.BADA_PROBE);
        File fixture = new File(files, "bada-native");
        Assume.assumeTrue(new File(fixture, "native.zip").isFile());
        Assume.assumeTrue(new File(fixture, "slam.oap").isFile());
        Context target = isolated(work);
        Uri nativeGame = Uri.fromFile(new File(fixture, "native.zip"));
        assertEquals(Collections.singleton(67), HandheldFormat.detect(c, nativeGame, "game.zip"));
        assertEquals(Collections.singleton(67), HandheldFormat.detect(c, nativeGame, "game.OAP"));
        verifyBadaImport(target, nativeGame, ru.playsoftware.j2meloader.BuildConfig.BADA_OSP, "Native OSP");
        File unrelated = new File(work, "unrelated.oap");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(unrelated));
             ZipFile real = new ZipFile(new File(fixture, "native.zip"))) {
            zip.putNextEntry(new ZipEntry("wave/Info/manifest.xml"));
            zip.write("<Manifest/>".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            zip.putNextEntry(new ZipEntry("wave/Bin/Simulator.exe"));
            zip.write(new byte[]{'M', 'Z'});
            zip.putNextEntry(new ZipEntry("another/Bin/Device.exe"));
            String executable = BadaPackage.inspect(real).nativeExecutable;
            try (DataInputStream elf = new DataInputStream(real.getInputStream(real.getEntry(executable)))) {
                byte[] header = new byte[52];
                elf.readFully(header);
                zip.write(header);
            }
        }
        assertTrue(HandheldFormat.detect(c, Uri.fromFile(unrelated), unrelated.getName()).isEmpty());
        Uri marmalade = Uri.fromFile(new File(fixture, "slam.oap"));
        assertTrue(HandheldFormat.candidate("SLAM.OAP"));
        assertEquals(Collections.singleton(67), HandheldFormat.detect(c, marmalade, "slam.oap"));
        verifyBadaImport(target, marmalade, ru.playsoftware.j2meloader.BuildConfig.BADA_MARMALADE, "Marmalade");
    }

    private void verifyBadaImport(Context target, Uri game, boolean enabled, String variant) throws IOException {
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(67);
        int before = provider.read(target).size();
        if (!enabled) {
            try {
                provider.install(target, game);
                fail("Installed a game without the " + variant + " player");
            } catch (IOException expected) {
                assertTrue(expected.toString(), expected.getMessage().contains(variant.equals("Native OSP") ? "OSP" : variant));
            }
            assertEquals(before, provider.read(target).size());
            return;
        }
        ExternalLibrary.Item card = provider.install(target, game);
        assertEquals(67, card.platformId());
        assertEquals(variant, card.getVersion());
        assertTrue(card.getPath().matches("bada/[a-f0-9]{64}"));
        File home = new File(work, "bada/data/" + card.getArtworkDirectory().getName());
        Files.createDirectories(home.toPath());
        Path save = new File(home, "slot.bin").toPath();
        byte[] marker = {12, 34, 56};
        Files.write(save, marker, StandardOpenOption.CREATE_NEW);
        ExternalLibrary.Item again = provider.install(target, game);
        assertEquals(card.getPath(), again.getPath());
        assertEquals(card.getId(), again.getId());
        assertEquals(variant, again.getVersion());
        assertEquals(before + 1, provider.read(target).size());
        assertArrayEquals(marker, Files.readAllBytes(save));
    }

    @Test public void badaGameBackups() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.BADA_PROBE);
        verifyInstalledArchive(67, "bada", "game.zip");
    }

    @Test public void wp7XnaGameBackups() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.WP7_PROBE);
        verifyInstalledArchive(66, "wp7", "game.xap");
    }

    @Test public void sailfishGameBackups() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.SAILFISH_PROBE);
        verifyInstalledArchive(SailfishRpm.SHELF, "sailfish", "card.pkg");
    }

    @Test public void linuxHandsetBackups() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.LINUX_PHONE_PROBE);
        verifyInstalledArchive(LinuxPhoneDeb.MAEMO, "maemo", "card.pkg");
        verifyInstalledArchive(LinuxPhoneDeb.HARMATTAN, "meego", "card.pkg");
    }

    @Test public void communicatorBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.NOKIAGEOS_PROBE);
        verifyInstalledArchive(62, "nokiageos", "game.pkg");
        assertTrue(ExternalLibrary.read(c).stream().filter(item -> item instanceof ExternalLibrary.Item)
                .anyMatch(item -> ((ExternalLibrary.Item)item).platformId() == 62));
    }

    @Test public void communicatorStandaloneGeodeImport() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.NOKIAGEOS_PROBE);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(62);
        Context sandbox = isolated(new File(work, "raw-geode-library"));
        for (HandheldBackup card : HandheldBackup.list(source)) {
            if (!card.engine.equals("nokiageos")) continue;
            File extras = new File(source, card.card() + "/payload/WORLD/EXTRAPPS");
            File[] files = extras.listFiles((dir, name) -> name.endsWith(".GEO"));
            if (files == null) continue;
            for (File geode : files) {
                String title;
                try (InputStream in = new FileInputStream(geode)) {
                    title = GeosPackage.title(in);
                }
                if (title == null) continue;
                Uri uri = Uri.fromFile(geode);
                assertTrue(HandheldFormat.detect(c, uri, geode.getName()).contains(62));
                assertEquals(title, provider.install(sandbox, uri).getTitle());
                provider.install(sandbox, uri);
                assertEquals(1, provider.read(sandbox).size());
                return;
            }
        }
        Assume.assumeTrue("Install a Communicator game with an application geode first", false);
    }

    @Test public void siemensFirmwareBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.PMB887X_PROBE);
        verifyInstalledArchive(SiemensFlash.SHELF, "pmb887x", "original.bin");
        assertTrue("Firmware must also appear in the main library", ExternalLibrary.read(c).stream()
                .filter(item -> item instanceof ExternalLibrary.Item)
                .anyMatch(item -> ((ExternalLibrary.Item)item).platformId() == SiemensFlash.SHELF));
    }

    @Test public void zuneHomebrewAndBackup() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.ZUNE_PROBE);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(90);
        for (String name : Arrays.asList("XNA Pong", "Etch-A-Sketch")) {
            File game = new File(files, "zune/" + name + ".ccgame");
            assertTrue(game.toString(), game.isFile());
            Uri uri = Uri.fromFile(game);
            assertEquals(Collections.singleton(90), HandheldFormat.detect(c, uri, game.getName()));
            AppItem installed = provider.install(c, uri);
            File zipped = new File(work, "wrapped.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(zipped))) {
                zip.putNextEntry(new ZipEntry("Homebrew/" + game.getName()));
                Files.copy(game.toPath(), zip);
            }
            assertEquals(Collections.singleton(90), HandheldFormat.detect(c, Uri.fromFile(zipped), zipped.getName()));
            assertEquals(installed.getId(), provider.install(c, Uri.fromFile(zipped)).getId());
        }
        File damaged = new File(work, "damaged.ccgame");
        Files.write(damaged.toPath(), new byte[40]);
        try {
            provider.install(c, Uri.fromFile(damaged));
            org.junit.Assert.fail("Accepted an invalid XNA cabinet");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("cabinet"));
        }
        verifyInstalledArchive(90, "zune", "game.ccgame");
    }

    private void verifyInstalledArchive(int shelf, String engine, String filename) throws Exception {
        List<AppItem> games = ExternalLibrary.packageProvider(shelf).read(c);
        Assume.assumeFalse("Install a " + engine + " game ZIP first", games.isEmpty());
        File fixture = new File(work, engine + "-fixture");
        List<String> paths = new ArrayList<>();
        if (new File(source, engine + "/system").isDirectory()) paths.add(engine + "/system");
        for (HandheldBackup game : HandheldBackup.list(source)) {
            if (!game.engine.equals(engine)) continue;
            paths.addAll(Arrays.asList(game.card(), game.data(), game.config()));
            if (shelf == 84) {
                File dir = new File(source, game.card());
                File installed = new File(dir, new File(dir, "game.zip").isFile() ? "game.zip" : "game.swf");
                assertTrue(HandheldFormat.detect(c, Uri.fromFile(installed), installed.getName()).contains(84));
                continue;
            }
            if (shelf == 75) {
                Properties metadata = new Properties();
                File directory = new File(source, game.card());
                try (InputStream in = new FileInputStream(new File(directory, "card.properties"))) { metadata.load(in); }
                String entry = metadata.getProperty("entry", "game." + metadata.getProperty("format").toLowerCase(Locale.ROOT));
                File executable = new File(new File(directory, "content"), entry);
                assertEquals(Collections.singleton(75), HandheldFormat.detect(c, Uri.fromFile(executable), executable.getName()));
                continue;
            }
            File installed = new File(source, game.card() + "/" + filename);
            if (shelf == 74) {
                assertEquals(Collections.singleton(74), HandheldFormat.detect(c, Uri.fromFile(installed), installed.getName()));
                continue;
            }
            if (shelf == 72) {
                if (!installed.isFile()) {
                    File content = new File(installed.getParentFile(), "content");
                    try (java.util.stream.Stream<java.nio.file.Path> files = Files.walk(content.toPath())) {
                        installed = files.filter(path -> path.toString().toLowerCase(Locale.ROOT).endsWith(".cbe"))
                                .findFirst().get().toFile();
                    }
                }
                assertEquals(Collections.singleton(72), HandheldFormat.detect(c, Uri.fromFile(installed), installed.getName()));
                continue;
            }
            if (shelf == 70) {
                if (!installed.isFile()) installed = new File(source, game.card() + "/game.zip");
                assertEquals(Collections.singleton(70), HandheldFormat.detect(c, Uri.fromFile(installed), installed.getName()));
                continue;
            }
            if (shelf == 62) {
                try (InputStream in = new FileInputStream(installed)) {
                    if (GeosPackage.title(in) != null) { assertEquals(62, HandheldFormat.platform("game.geo")); continue; }
                }
            }
            String hiptopName = null;
            if (shelf == 68) try (InputStream input = new FileInputStream(installed)) {
                hiptopName = input.read() == 'B' ? "game.bndl" : "game.jar";
            }
            Set<Integer> detected = HandheldFormat.detect(c, Uri.fromFile(installed), hiptopName != null ? hiptopName : shelf == SailfishRpm.SHELF ? "game.rpm" : (shelf == LinuxPhoneDeb.MAEMO || shelf == LinuxPhoneDeb.HARMATTAN) ? "game.deb" : (shelf == 89 || shelf == 76 || shelf == 77 || shelf == 82 || shelf == 83 || shelf == 85 || shelf == 86 || shelf == MotoEzxPackage.SHELF || shelf == MotoMagxPackage.SHELF || filename.endsWith(".bar") || filename.endsWith(".exn") || filename.endsWith(".mrp") || filename.endsWith(".uf2") || filename.endsWith(".xap") || filename.endsWith(".ccgame") || filename.endsWith(".ipk") || filename.endsWith(".cod") || filename.endsWith(".sgs") || shelf == SiemensFlash.SHELF) ? filename : "game.zip");
            assertTrue(detected.toString(), detected.contains(shelf));
        }
        for (String path : paths)
            ProvidedBackupRoundTrip.copy(new File(source, path), new File(fixture, path));
        File output = new File(work, "game.abyssme");
        LibraryArchive archive = new LibraryArchive(cancel);
        try (OutputStream out = new FileOutputStream(output)) {
            assertEquals(games.size(), archive.write(fixture, Collections.emptyList(), out));
        }
        File dest = new File(work, engine + "-restored");
        try (InputStream in = new FileInputStream(output)) {
            File stage = archive.unpack(in, work);
            LibraryImporter importer = new LibraryImporter(isolated(dest), dest, null, cancel);
            LibraryImporter.Preview preview = importer.scanBackup(stage);
            assertEquals(games.size(), preview.entries.size());
            for (LibraryImporter.Entry item : preview.entries) importer.importEntry(item);
        }
        for (String path : paths) verify(new File(fixture, path), new File(dest, path));
        assertEquals(games.size(), ExternalLibrary.packageProvider(shelf).read(isolated(dest)).size());
    }

    @Test public void populatedLibraryRoundTrip() throws Exception {
        File zip=new File(work,"backup.zip"),dest=new File(work,"restored");
        List<HandheldBackup> cards=HandheldBackup.list(source);
        assertTrue(cards.size()>5);
        HandheldBackup.migratePieceBase(c,source);
        LibraryArchive archive=new LibraryArchive(cancel);
        try(OutputStream out=new FileOutputStream(zip)){assertEquals(cards.size(),archive.write(source,Collections.emptyList(),out));}
        File stage;
        try(InputStream in=new FileInputStream(zip)){stage=archive.unpack(in,work);}
        LibraryImporter importer=new LibraryImporter(c,dest,null,cancel);
        LibraryImporter.Preview preview=importer.scanBackup(stage);
        assertEquals(cards.size(),preview.entries.size());
        for(LibraryImporter.Entry e:preview.entries) importer.importEntry(e);
        Set<Integer> platforms=new HashSet<>();
        Set<Integer> cardIds = new HashSet<>();
        Context isolated=isolated(dest);
        Set<Integer> expected = expectedPlatforms();
        for (int id : expected) {
            if (id == 7 || (id == 84 && expected.contains(13))) continue; // These shelves share providers.
            for (AppItem item : ExternalLibrary.packageProvider(id).read(isolated)) {
                platforms.add(((ExternalLibrary.Item)item).platformId());
                assertTrue("Duplicate library ID for " + item.getTitle(), cardIds.add(item.getId()));
            }
        }
        assertEquals(expectedPlatforms(), platforms);
        for(HandheldBackup card:cards) {
            for(String rel:new String[]{card.card(),card.data(),card.engine+"/system"}) verify(new File(source,rel),new File(dest,rel));
            if(new File(source,card.config()+"/config.json").exists())assertTrue(new File(dest,card.config()+"/config.json").isFile());
        }
        File newer=new File(dest,"gp32/system/gp32166m.bin"); Files.write(newer.toPath(),new byte[]{7});
        for(LibraryImporter.Entry e:preview.entries) importer.importEntry(e);
        assertArrayEquals(new byte[]{7},Files.readAllBytes(newer.toPath()));
    }
    @Test public void carrierFirmwareAndAmbiguousArchiveRouting() throws Exception {
        Set<Integer> detected = new HashSet<>();
        for (HandheldBackup card : HandheldBackup.list(source)) {
            File dir = new File(source, card.card());
            for (File file : dir.listFiles()) {
                String name = file.getName();
                if (!file.isFile() || !HandheldFormat.candidate(name)) continue;
                Set<Integer> matches = HandheldFormat.detect(c, Uri.fromFile(file), name);
                if (card.engine.equals("kaios") || card.engine.equals("firefox")) {
                    int edition = card.engine.equals("kaios") ? B2gManifest.KAIOS : B2gManifest.FIREFOX;
                    assertTrue(matches.contains(edition));
                    detected.add(edition);
                } else if (card.engine.equals("arduboy") || card.engine.equals("gamebuino")) {
                    int edition = card.engine.equals("arduboy") ? 25 : 26;
                    assertTrue(matches.contains(edition));
                    detected.add(edition);
                } else if (card.engine.equals("flash")) {
                    Properties props = new Properties();
                    try (InputStream in = new FileInputStream(new File(dir, "card.properties"))) { props.load(in); }
                    int shelf = "adobeflash".equals(props.getProperty("controlLayout")) ? 84 : 13;
                    assertTrue(matches.contains(shelf)); detected.add(shelf);
                } else detected.addAll(matches);
            }
        }
        assertEquals(expectedPlatforms(), detected);
        File mixed = new File(work, "mixed.zip");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(mixed))) {
            for (String name : Arrays.asList("documentation.cpp", "Game.pex", "Game.smc", "Other.jar")) {
                zip.putNextEntry(new ZipEntry(name));
                zip.closeEntry();
            }
        }
        assertEquals(new HashSet<>(Arrays.asList(0, 8, 9)), HandheldFormat.detect(c, Uri.fromFile(mixed), mixed.getName()));
    }

    @Test public void pocketPcRoutesArmCeSeparatelyFromDesktopAndDos() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.POCKETPC_PROBE);
        java.nio.ByteBuffer pe=java.nio.ByteBuffer.allocate(512).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        pe.putShort(0,(short)0x5a4d).putShort(4,(short)1).putInt(60,128);
        pe.putInt(128,0x4550).putShort(132,(short)0x1c0).putShort(152,(short)0x10b).putShort(220,(short)9);
        File exe=new File(work,"game.exe");
        Files.write(exe.toPath(),pe.array());
        assertEquals(Collections.singleton(22),HandheldFormat.detect(c,Uri.fromFile(exe),exe.getName()));
        assertEquals(22,HandheldFormat.indexedPlatform("pending_22_abcd"));
        if (ru.playsoftware.j2meloader.BuildConfig.GIZMONDO_PROBE) {
            File card = new File(work, "wrapped.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(card))) {
                zip.putNextEntry(new ZipEntry("card/game.exe"));
                zip.write(pe.array());
                zip.closeEntry();
                zip.putNextEntry(new ZipEntry("card/GZGA200036/GZGA200036"));
                zip.closeEntry();
            }
            assertEquals(Collections.singleton(23), HandheldFormat.detect(c,Uri.fromFile(card),card.getName()));
            assertEquals(23, HandheldFormat.indexedPlatform("pending_23_abcd"));
            assertEquals(24, HandheldFormat.indexedPlatform("pending_24_abcd"));
        }
        pe.putShort(132,(short)0x14c).putShort(220,(short)2);
        Files.write(exe.toPath(),pe.array());
        assertTrue(HandheldFormat.detect(c,Uri.fromFile(exe),exe.getName()).isEmpty());
        File cab=new File(work,"game.cab");
        Files.write(cab.toPath(),new byte[]{0,1});
        assertTrue(HandheldFormat.detect(c,Uri.fromFile(cab),cab.getName()).isEmpty());
    }

    @Test public void mreZipUsesSameInstalledIdentityAsLooseGame() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.MRE_PROBE);
        File game = new File(c.getExternalFilesDir(null), "mre-check/FlappyBird.vxp");
        checkZipIdentity(game, 17);
    }

    @Test public void arduboyFxKeepsFlashAndIdentityAcrossZipImports() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.ARDUBOY_PROBE);
        File fx = new File(work, "Dazzle.arduboy");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(fx))) {
            for (String[] entry : new String[][]{
                    {"info.json", "{\"title\":\"FX fixture\",\"binaries\":[{\"filename\":\"game.hex\",\"flashdata\":\"data.bin\"}]}"},
                    {"game.hex", ":0100000001FE\n:00000001FF\n"}, {"data.bin", "flash fixture"}}) {
                out.putNextEntry(new ZipEntry(entry[0]));
                out.write(entry[1].getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                out.closeEntry();
            }
        }
        checkZipIdentity(fx, 25);
        File renamed = new File(work, "Dazzle.zip");
        Files.copy(fx.toPath(), renamed.toPath());
        Context target = isolated(new File(work, "renamed"));
        ExternalLibrary.Item card = ExternalLibrary.packageProvider(25).install(target, Uri.fromFile(renamed));
        assertEquals("FX fixture", card.getTitle());
        assertEquals("Arduboy FX", card.getVersion());
        assertEquals("arduboy/" + SourceIdentity.sha256(fx), card.getPath());
        assertEquals(Collections.singleton(25), HandheldFormat.detect(c, Uri.fromFile(renamed), renamed.getName()));
    }

    @Test public void classicHexSharesChooserAndKeepsPackageArt() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.GAMEBUINO_PROBE &&
                ru.playsoftware.j2meloader.BuildConfig.ARDUBOY_PROBE);
        File hex = new File(work, "test.hex");
        Files.write(hex.toPath(), ":0100000001FE\n:00000001FF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        Set<Integer> both = new HashSet<>(Arrays.asList(25, 26));
        assertEquals(both, HandheldFormat.detect(c, Uri.fromFile(hex), hex.getName()));
        File zip = new File(work, "classic.zip");
        byte[] inf = new byte[81];
        System.arraycopy("gbinf".getBytes("US-ASCII"), 0, inf, 0, 5);
        inf[6] = 1;
        System.arraycopy("Pocket".getBytes("US-ASCII"), 0, inf, 7, 6);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("test.hex")); Files.copy(hex.toPath(), out);
            out.putNextEntry(new ZipEntry("test.inf")); out.write(inf);
            out.putNextEntry(new ZipEntry("disk.img")); out.write(new byte[512]);
            out.putNextEntry(new ZipEntry("info.json")); out.write("{}".getBytes("US-ASCII"));
        }
        assertEquals(both, HandheldFormat.detect(c, Uri.fromFile(zip), zip.getName()));
        File dest = new File(work, "classic");
        Context isolated = isolated(dest);
        ExternalLibrary.Item item = ExternalLibrary.packageProvider(26).install(isolated, Uri.fromFile(zip));
        assertEquals("Pocket", item.getTitle());
        String id = SourceIdentity.sha256(hex);
        assertEquals("gamebuino/" + id, item.getPath());
        File dir = new File(dest, "gamebuino/packages/" + id);
        assertTrue(new File(dir, "icon.png").length() > 0);
        assertEquals(512, new File(dir, "initial-sd.img").length());
        assertEquals(item.getPath(), ExternalLibrary.packageProvider(26).install(isolated, Uri.fromFile(hex)).getPath());
    }

    @Test public void thumbyRawAndNestedPackagesShareIdentityAndFlatHelpersArePreserved() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.THUMBY_PROBE);
        Context sandbox = isolated(new File(work, "thumby-library"));
        File raw = new File(work, "Puzzle.py");
        byte[] program = "import thumby\n".getBytes("UTF-8");
        Files.write(raw.toPath(), program);
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(30);
        String identity = provider.install(sandbox, Uri.fromFile(raw)).getPath();
        File game = new File(work, "game.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(game))) {
            out.putNextEntry(new ZipEntry("archive/Games/Puzzle/Puzzle.py"));
            out.write(program);
        }
        assertEquals(Collections.singleton(30), HandheldFormat.detect(c, Uri.fromFile(game), game.getName()));
        assertEquals(identity, provider.install(sandbox, Uri.fromFile(game)).getPath());
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(game))) {
            out.putNextEntry(new ZipEntry("Puzzle.py"));
            out.write("import helper\nimport thumby\n".getBytes("UTF-8"));
            out.putNextEntry(new ZipEntry("helper.py"));
            out.write("value = 1".getBytes("UTF-8"));
        }
        try (ZipFile zip = new ZipFile(game)) {
            ThumbyPackage parsed = ThumbyPackage.read(zip);
            assertEquals("Puzzle.py", parsed.main);
            assertEquals(2, parsed.files.size());
        }
        assertNotEquals(identity, provider.install(sandbox, Uri.fromFile(game)).getPath());
    }

    @Test public void nativeBoardFirmwareImportsAndKeepsItsIdentity() throws Exception {
        File dir = new File(files, "nativeboards");
        File esp = new File(dir, "ESPboy_Formula1.bin"), color = new File(dir, "ThumbyColor_Formula1.uf2");
        Assume.assumeTrue(esp.isFile() && color.isFile());
        Context sandbox = isolated(new File(work, "boards"));
        for (File game : Arrays.asList(esp, color)) {
            int shelf = game.equals(esp) ? 32 : 31;
            Uri uri = Uri.fromFile(game);
            assertEquals(Collections.singleton(shelf), HandheldFormat.detect(c, uri, game.getName()));
            ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(shelf);
            String id = SourceIdentity.sha256(game);
            String card = provider.install(sandbox, uri).getPath();
            assertTrue(card.endsWith("/" + id));
            assertEquals(card, provider.install(sandbox, uri).getPath());
        }
        byte[] bad = Files.readAllBytes(esp.toPath());
        Arrays.fill(bad, 12, 16, (byte) 0xff);
        assertThrows(IOException.class, () -> BoardFirmware.checkEsp(bad));
        byte[] uf2 = Files.readAllBytes(color.toPath());
        assertThrows(IOException.class, () -> BoardFirmware.checkColor(new ByteArrayInputStream(uf2, 0, uf2.length - 512)));
        uf2[512 + 28] = 0x56;
        assertThrows(IOException.class, () -> BoardFirmware.checkColor(new ByteArrayInputStream(uf2)));
        // Optional maintainer device run installs these exact fixtures through the actual providers.
        if ("true".equals(InstrumentationRegistry.getArguments().getString("installBoardFixtures"))) {
            ExternalLibrary.PackageProvider board = ExternalLibrary.packageProvider(32);
            board.installSystemFile(c, Uri.fromFile(new File(dir, "silicon.rom")), null);
            board.install(c, Uri.fromFile(esp));
            ExternalLibrary.packageProvider(31).install(c, Uri.fromFile(color));
        }
    }

    @Test public void espboyPackedAndRawGamesShareAProgramAndPreserveIcon() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.ESPBOY_PROBE);
        Context sandbox = isolated(new File(work, "espboy-library"));
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(32);
        File raw = new File(work, "Demo.bin"), archive = new File(work, "Demo.zip");
        Files.write(raw.toPath(), new byte[]{1, 2, 1, 2, 1, 2});
        String card = provider.install(sandbox, Uri.fromFile(raw)).getPath();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
            out.putNextEntry(new ZipEntry("Games/Demo.lge"));
            out.write(new byte[]{'l','g','e',3,(byte)197});
            out.write(new byte[192]);
            out.write(new byte[]{0,2,1,2,(byte)136,2});
        }
        assertEquals(Collections.singleton(32), HandheldFormat.detect(c, Uri.fromFile(archive), archive.getName()));
        assertEquals(card, provider.install(sandbox, Uri.fromFile(archive)).getPath());
        File[] cards=new File(StoragePaths.library(sandbox),"espboy/packages").listFiles();
        assertNotNull(cards);
        assertEquals(1,cards.length);
        assertTrue(new File(cards[0],"icon.png").length()>0);
        File installed=new File(cards[0],"program.bin");
        assertEquals(Collections.singleton(32), HandheldFormat.detect(c, Uri.fromFile(installed), installed.getName()));
        assertEquals(card,provider.install(sandbox,Uri.fromFile(installed)).getPath());
    }

    @Test public void colorImportKeepsGameFolderAndRoutesEngineHelpers() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.THUMBY_COLOR_PROBE);
        Context sandbox = isolated(new File(work, "color-library"));
        File raw = new File(work, "Puzzle.py");
        byte[] program = "import math, engine_io\n".getBytes("UTF-8");
        Files.write(raw.toPath(), program);
        assertEquals(Collections.singleton(31), HandheldFormat.detect(c, Uri.fromFile(raw), raw.getName()));
        File archive = new File(work, "Puzzle.zip");
        ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(31);
        String identity = null;
        for (String prefix : Arrays.asList("", "Arcade/Puzzle/")) {
            try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(archive))) {
                out.putNextEntry(new ZipEntry(prefix + "main.py"));
                out.write("import helper\n".getBytes("UTF-8"));
                out.putNextEntry(new ZipEntry(prefix + "helper.py"));
                out.write(program);
            }
            assertEquals(Collections.singleton(31), HandheldFormat.detect(c, Uri.fromFile(archive), archive.getName()));
            String installed = provider.install(sandbox, Uri.fromFile(archive)).getPath();
            if (identity != null) assertEquals(identity, installed);
            identity = installed;
        }
    }

    @Test public void epochRecognizesRenamedFirmwareAndCartridges() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.GAMEKING_PROBE);
        File library = new File(work, "epoch-library");
        Context sandbox = isolated(library);
        byte[] firmware = new byte[4096];
        byte[] vector = {0, 0x48, 0x24, (byte) 0xcf, 0x54, 0x0c, 0x40};
        System.arraycopy(vector, 0, firmware, 0, vector.length);
        File bios = new File(work, "renamed.rom");
        Files.write(bios.toPath(), firmware);
        assertEquals(Collections.singleton(29), HandheldFormat.detect(c, Uri.fromFile(bios), bios.getName()));
        ExternalLibrary.packageProvider(29).install(sandbox, Uri.fromFile(bios));
        File system = new File(library, "epoch/system/gamepock/egpcboot.bin");
        assertArrayEquals(firmware, Files.readAllBytes(system.toPath()));

        byte[] cartridge = new byte[8192];
        cartridge[0] = 0x55;
        cartridge[1] = 18;
        cartridge[2] = 0x40;
        File raw = new File(work, "cart.bin");
        Files.write(raw.toPath(), cartridge);
        File zip = new File(work, "cart.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("nested/cart.bin"));
            out.write(cartridge);
        }
        assertEquals(Collections.singleton(29), HandheldFormat.detect(c, Uri.fromFile(zip), zip.getName()));
        ExternalLibrary.Item item = ExternalLibrary.packageProvider(29).install(sandbox, Uri.fromFile(zip));
        assertEquals(item.getPath(), ExternalLibrary.packageProvider(29).install(sandbox, Uri.fromFile(raw)).getPath());
        assertArrayEquals(firmware, Files.readAllBytes(system.toPath()));
    }

    @Test public void hartungRoutesCartridgesAndInstallsFirmwareSeparately() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.GAMEKING_PROBE);
        File library = new File(work, "game-master");
        Context sandbox = isolated(library);
        byte[] rom = new byte[8192];
        rom[0] = (byte) 0xaa;
        File game = new File(work, "Demo.bin");
        Files.write(game.toPath(), rom);
        assertEquals(Collections.singleton(28), HandheldFormat.detect(c, Uri.fromFile(game), game.getName()));
        ExternalLibrary.Item cart = ExternalLibrary.packageProvider(28).install(sandbox, Uri.fromFile(game));
        File renamed = new File(work, "Demo.rom");
        Files.copy(game.toPath(), renamed.toPath());
        assertEquals(Collections.singleton(28), HandheldFormat.detect(c, Uri.fromFile(renamed), renamed.getName()));
        assertEquals(cart.getPath(), ExternalLibrary.packageProvider(28).install(sandbox, Uri.fromFile(renamed)).getPath());
        File zip = new File(work, "Firmware.zip");
        byte[] bios = new byte[4096];
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("ROM/d78c11agf_e19.u1"));
            out.write(bios);
        }
        assertEquals(Collections.singleton(28), HandheldFormat.detect(c, Uri.fromFile(zip), zip.getName()));
        ExternalLibrary.Item firmware = ExternalLibrary.packageProvider(28).install(sandbox, Uri.fromFile(zip));
        assertNotEquals(cart.getPath(), firmware.getPath());
        assertArrayEquals(bios, Files.readAllBytes(new File(library, "hartung/system/gmaster/d78c11agf_e19.u1").toPath()));
        assertEquals(cart.getPath(), ExternalLibrary.packageProvider(28).install(sandbox, Uri.fromFile(game)).getPath());
    }

    @Test public void pokittoAddsSdCompanionsOnReimportAndRecognizesTheProgram() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.POKITTO_PROBE);
        File game = new File(work, "Town.bin");
        byte[] bytes = new byte[32];
        java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(0x10008000).putInt(17);
        Files.write(game.toPath(), bytes);
        assertEquals(Collections.singleton(27), HandheldFormat.detect(c, Uri.fromFile(game), game.getName()));
        File destination = new File(work, "pokitto");
        Context sandbox = isolated(destination);
        ExternalLibrary.Item loose = ExternalLibrary.packageProvider(27).install(sandbox, Uri.fromFile(game));
        File bundle = new File(work, "Town.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(bundle))) {
            out.putNextEntry(new ZipEntry("Town/Town.bin")); out.write(bytes);
            out.putNextEntry(new ZipEntry("Town/music/track.bin")); out.write(new byte[]{1, 2, 3});
        }
        assertEquals(Collections.singleton(27), HandheldFormat.detect(c, Uri.fromFile(bundle), bundle.getName()));
        ExternalLibrary.Item complete = ExternalLibrary.packageProvider(27).install(sandbox, Uri.fromFile(bundle));
        assertEquals(loose.getPath(), complete.getPath());
        File pkg = new File(destination, "pokitto/packages/" + SourceIdentity.sha256(game));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(new File(pkg, "sd-files/music/track.bin").toPath()));
        assertEquals(64, new File(pkg, "sd-version").length());
    }

    @Test public void webOsZipUsesSameInstalledIdentityAsLooseGame() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.WEBOS_PROBE);
        checkZipIdentity(new File(c.getExternalFilesDir(null), "webos-check/2048.ipk"), 18);
    }

    private void checkZipIdentity(File game, int platform) throws Exception {
        Assume.assumeTrue(game.isFile());
        File zip = new File(work, "collection.zip");
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(new FileOutputStream(zip))) {
            out.putNextEntry(new java.util.zip.ZipEntry("Games/" + game.getName()));
            Files.copy(game.toPath(), out);
            out.closeEntry();
        }
        assertEquals(Collections.singleton(platform), HandheldFormat.detect(c, Uri.fromFile(zip), zip.getName()));
        Context target = isolated(new File(work, "library"));
        AppItem loose = ExternalLibrary.packageProvider(platform).install(target, Uri.fromFile(game));
        AppItem zipped = ExternalLibrary.packageProvider(platform).install(target, Uri.fromFile(zip));
        assertEquals(loose.getPath(), zipped.getPath());
        assertEquals(1, ExternalLibrary.packageProvider(platform).read(target).size());
        assertEquals(platform, HandheldFormat.indexedPlatform("pending_" + platform + "_abcd"));
    }

    @Test public void packagedPhoneGameRequiresLocalEntryAndPlatformManifest() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.B2G_PROBE);
        assertTrue(phoneManifest("manifest.webmanifest", "{'name':'Generic','start_url':'/index.html'}").isEmpty());
        assertTrue(phoneManifest("manifest.webapp", "{'name':'Remote','launch_path':'https://example.org/'}").isEmpty());
        assertTrue(phoneManifest("manifest.webapp", "{'name':'Missing','launch_path':'/missing.html'}").isEmpty());
        assertEquals(new HashSet<>(Arrays.asList(19, 20)), phoneManifest("manifest.webapp",
                "{'name':'Phone','launch_path':'/index.html?play=1#board'}"));
        assertEquals(Collections.singleton(20), phoneManifest("manifest.webmanifest",
                "{'name':'Phone','start_url':'/','b2g_features':{'version':'1.0'}}"));
        assertEquals(20, HandheldFormat.indexedPlatform("pending_20_abcd"));
    }

    private Set<Integer> phoneManifest(String manifest, String json) throws IOException {
        File file = new File(work, "phone.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            out.putNextEntry(new ZipEntry("game/" + manifest));
            out.write(json.replace((char)39, (char)34).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
            out.putNextEntry(new ZipEntry("game/index.html"));
            out.closeEntry();
        }
        return HandheldFormat.detect(c, Uri.fromFile(file), file.getName());
    }

    private Set<Integer> expectedPlatforms() throws IOException {
        Set<Integer> ids = new HashSet<>(Arrays.asList(5, 6, 7, 8, 9));
        if (ru.playsoftware.j2meloader.BuildConfig.SUPERVISION_PROBE &&
                new File(source, "supervision/packages").isDirectory()) ids.add(10);
        if (ru.playsoftware.j2meloader.BuildConfig.MEGADUCK_PROBE &&
                new File(source, "megaduck/packages").isDirectory()) ids.add(11);
        if (ru.playsoftware.j2meloader.BuildConfig.CYBIKO_PROBE &&
                new File(source, "cybiko/packages").isDirectory()) ids.add(12);
        if (ru.playsoftware.j2meloader.BuildConfig.FLASH_PROBE)
            for (AppItem item : ExternalLibrary.packageProvider(13).read(c)) ids.add(((ExternalLibrary.Item)item).platformId());
        if (ru.playsoftware.j2meloader.BuildConfig.GAMATE_PROBE && new File(source,"gamate/packages").isDirectory()) ids.add(14);
        if (ru.playsoftware.j2meloader.BuildConfig.GAMEKING_PROBE && new File(source,"gameking/packages").isDirectory()) ids.add(15);
        if (ru.playsoftware.j2meloader.BuildConfig.PALM_PROBE && new File(source,"palm/packages").isDirectory()) ids.add(16);
        if (ru.playsoftware.j2meloader.BuildConfig.MRE_PROBE && new File(source,"mre/packages").isDirectory()) ids.add(17);
        if (ru.playsoftware.j2meloader.BuildConfig.WEBOS_PROBE && new File(source,"webos/packages").isDirectory()) ids.add(18);
        if (ru.playsoftware.j2meloader.BuildConfig.B2G_PROBE) {
            if (new File(source,"firefox/packages").isDirectory()) ids.add(19);
            if (new File(source,"kaios/packages").isDirectory()) ids.add(20);
        }
        if (ru.playsoftware.j2meloader.BuildConfig.GIZMONDO_PROBE && new File(source,"gizmondo/packages").isDirectory()) ids.add(23);
        if (ru.playsoftware.j2meloader.BuildConfig.POCKETPC_PROBE && new File(source,"pocketpc/packages").isDirectory()) ids.add(22);
        if (ru.playsoftware.j2meloader.BuildConfig.PORTFOLIO_PROBE && new File(source,"portfolio/packages").isDirectory()) ids.add(21);
        if (ru.playsoftware.j2meloader.BuildConfig.ARDUBOY_PROBE && new File(source,"arduboy/packages").isDirectory()) ids.add(25);
        if (ru.playsoftware.j2meloader.BuildConfig.GAMEBUINO_PROBE && new File(source,"gamebuino/packages").isDirectory()) ids.add(26);
        if (ru.playsoftware.j2meloader.BuildConfig.POKITTO_PROBE && new File(source,"pokitto/packages").isDirectory()) ids.add(27);
        if (ru.playsoftware.j2meloader.BuildConfig.THUMBY_PROBE && new File(source,"thumby/packages").isDirectory()) ids.add(30);
        if (ru.playsoftware.j2meloader.BuildConfig.ESPBOY_PROBE && new File(source,"espboy/packages").isDirectory()) ids.add(32);
        if (ru.playsoftware.j2meloader.BuildConfig.THUMBY_COLOR_PROBE && new File(source,"thumby_color/packages").isDirectory()) ids.add(31);
        if (ru.playsoftware.j2meloader.BuildConfig.GAMEKING_PROBE && new File(source,"hartung/packages").isDirectory()) ids.add(28);
        if (ru.playsoftware.j2meloader.BuildConfig.GAMEKING_PROBE && new File(source,"epoch/packages").isDirectory()) ids.add(29);
        if (ru.playsoftware.j2meloader.BuildConfig.IPHONE_PROBE && new File(source,"iphone/packages").isDirectory()) ids.add(24);
        if (ru.playsoftware.j2meloader.BuildConfig.PMB887X_PROBE && new File(source,"pmb887x/packages").isDirectory()) ids.add(SiemensFlash.SHELF);
        if (ru.playsoftware.j2meloader.BuildConfig.BLACKBERRY_PROBE && new File(source,"blackberry/packages").isDirectory()) ids.add(60);
        return ids;
    }

    private static void verify(File a,File b) throws Exception {
        if(!a.exists())return;
        if(a.isDirectory()){if(a.list().length>0)assertTrue(b.toString(),b.isDirectory());for(File f:a.listFiles())verify(f,new File(b,f.getName()));}
        else if ("config.json".equals(a.getName()) && a.getParentFile().getParentFile().getName().equals("configs")) {
            // Restore resolves portable profiles and serializes them into the destination library.
            com.google.gson.JsonObject expected = readSettings(a);
            com.google.gson.JsonObject restored = readSettings(b);
            for (String key : Arrays.asList("ShowFps", "VirtualKeyboardType", "KeyMappingProfiles",
                    "ActiveKeyMappingProfile", "ScreenScaleType", "ScreenScaleRatio", "ScreenRotation"))
                assertEquals(a + " " + key, expected.get(key), restored.get(key));
        } else assertEquals(a.toString(),SourceIdentity.sha256(a),SourceIdentity.sha256(b));
    }
    private static com.google.gson.JsonObject readSettings(File file) throws IOException {
        try (Reader reader = new InputStreamReader(new FileInputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
            return com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private Context isolated(File dest) {
        return new android.content.ContextWrapper(c) {
            @Override public File getFilesDir(){return dest;}
            @Override public File getExternalFilesDir(String type){return dest;}
            @Override public android.content.SharedPreferences getSharedPreferences(String name,int mode) {
                return c.getSharedPreferences("handheld-cycle-"+name,mode);
            }
        };
    }
    @Test public void installSystemFilesBeforeFirstCybikoOrPortfolioGame() throws Exception {
        Assume.assumeTrue(ru.playsoftware.j2meloader.BuildConfig.CYBIKO_PROBE
                && ru.playsoftware.j2meloader.BuildConfig.PORTFOLIO_PROBE);
        Context target = isolated(work);
        ExternalLibrary.PackageProvider cybiko = ExternalLibrary.packageProvider(12);
        ExternalLibrary.PackageProvider portfolio = ExternalLibrary.packageProvider(21);
        for (String model : Arrays.asList("classic", "xtreme")) {
            for (String name : Arrays.asList("boot.bin", "system.bin")) {
                String relative = "cybiko/system/" + model + "/" + name;
                File original = new File(source, relative);
                Assume.assumeTrue(original.isFile());
                cybiko.installSystemFile(target, Uri.fromFile(original), model);
                assertEquals(SourceIdentity.sha256(original), SourceIdentity.sha256(new File(work, relative)));
            }
        }
        for (String name : Arrays.asList("c101782-007.u4", "c101781-007.u3", "c101783-001a-01.u3", "hd61830.bin")) {
            String relative = "portfolio/system/" + name;
            File original = new File(source, relative);
            Assume.assumeTrue(original.isFile());
            portfolio.installSystemFile(target, Uri.fromFile(original), null);
            assertEquals(SourceIdentity.sha256(original), SourceIdentity.sha256(new File(work, relative)));
        }
        assertTrue(cybiko.read(target).isEmpty());
        assertTrue(portfolio.read(target).isEmpty());
        File[] packages = new File(source, "portfolio/packages").listFiles(File::isDirectory);
        Assume.assumeTrue(packages != null && packages.length >= 2);
        for (int i = 0; i < 2; i++)
            portfolio.install(target, Uri.fromFile(new File(packages[i], "game.zip")));
        assertEquals(2, portfolio.read(target).size());
    }

    @Test public void actualUpdaterAndPackagedGames() throws Exception {
        Context target=isolated(work);
        File updater=new File(files,"update120.exe");
        assertEquals(Collections.singleton(8),HandheldFormat.detect(c,Uri.fromFile(updater),updater.getName()));
        ExternalLibrary.Item system=ExternalLibrary.packageProvider(8).install(target,Uri.fromFile(updater));
        String hash=system.getPath().substring(6);
        assertEquals("ddc99cec66679f23a335e65c45c99ff8a621fe4f7c85db5bf378c391c0d58cc2",hash);
        assertEquals(hash,SourceIdentity.sha256(new File(work,"piece/packages/"+hash+"/image.pfi")));
        assertEquals("PEX",ExternalLibrary.packageProvider(8).install(target,Uri.fromFile(new File(files,"pko.zip"))).getVersion());
        for(int id:new int[]{6,7}){
            File bundle=new File(files,"game"+id+".zip");
            assertEquals(Collections.singleton(id),HandheldFormat.detect(c,Uri.fromFile(bundle),"game.zip"));
            ExternalLibrary.Item card=ExternalLibrary.packageProvider(id).install(target,Uri.fromFile(bundle));
            assertEquals(id,card.platformId());
            String key=card.getPath().substring(7);
            File dir=new File(work,"dingoo/packages/"+key+"/content/Dist");
            assertTrue(new File(dir,"assets/levels/level.dat").isFile());
            assertTrue(new File(dir,"empty").isDirectory());
            assertTrue(new File(dir,id==6?"Digger.app":"Seven.c3s").isFile());
            assertEquals(card.getPath(),ExternalLibrary.packageProvider(id).install(target,Uri.fromFile(bundle)).getPath());
            card.removePackage();assertFalse(dir.exists());
        }
    }
}
