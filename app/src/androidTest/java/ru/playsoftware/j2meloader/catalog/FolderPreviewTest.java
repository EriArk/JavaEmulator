// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import androidx.test.platform.app.InstrumentationRegistry;

import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import ru.playsoftware.j2meloader.catalog.FolderPreview.Kind;
import ru.playsoftware.j2meloader.catalog.FolderPreview.Reason;
import ru.playsoftware.j2meloader.catalog.FolderPreviewReader.Info;

import static org.junit.Assert.*;

/** Generated, non-executable packages. No game, network, database or installed app folder. */
public class FolderPreviewTest {
    static final String FIELDS = "MIDlet-Name: Cedar\r\nMIDlet-Vendor: Fixture\r\nMIDlet-Version: 1.2\r\n";
    private Context context;
    private File root;
    private FolderPreviewReader reader;

    @Before public void setup() throws IOException {
        Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = Files.createTempDirectory(target.getCacheDir().toPath(), "preview-test-").toFile();
        context = new ContextWrapper(target) {
            @Override public File getCacheDir() { return root; }
        };
        reader = new FolderPreviewReader(context, root);
    }

    @After public void cleanup() throws IOException {
        Thread.interrupted();
        LibraryArchive.remove(root);
    }

    static byte[] png(int width, int height) throws IOException {
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            image.eraseColor(0xff118833);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, bytes));
            return bytes.toByteArray();
        } finally {
            image.recycle();
        }
    }

    static byte[] zip(Object... pairs) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (int i = 0; i < pairs.length; i += 2) {
                zip.putNextEntry(new ZipEntry((String) pairs[i]));
                zip.write((byte[]) pairs[i + 1]);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    static byte[] jar(String extra, byte[] icon) throws IOException {
        return zip("images/green.png", icon, "META-INF/MANIFEST.MF",
                ("Manifest-Version: 1.0\r\n" + FIELDS + extra).getBytes(StandardCharsets.UTF_8));
    }

    static byte[] jad(String target, int size, String extra) {
        return (FIELDS + "MIDlet-Jar-URL: " + target + "\r\nMIDlet-Jar-Size: " + size + "\r\n" + extra)
                .getBytes(StandardCharsets.UTF_8);
    }

    private Info inspect(Uri uri, Kind kind) throws IOException {
        try (FolderPreviewReader.Source source = reader.open(uri, kind)) {
            return reader.inspect(source, kind, null);
        }
    }

    private Uri write(String name, byte[] data) throws IOException {
        File file = new File(root, name);
        Files.write(file.toPath(), data);
        return Uri.fromFile(file);
    }

    @Test public void foldedManifestUsesFirstMidletIconAndKeepsAspectAcrossReaders() throws Exception {
        byte[] source = jar("MIDlet-1: Cedar, /images/gre\r\n en.png, Main\r\n\r\n"
                + "Name: Main.class\r\nMIDlet-Name: Wrong\r\n", png(384, 192));
        Uri uri = write("game.jar", source);
        Info first = inspect(uri, Kind.JAR);
        assertEquals(Reason.NONE, first.reason);
        assertEquals("Cedar", first.metadata.title);
        assertEquals("Fixture", first.metadata.author);
        assertEquals("1.2", first.metadata.version);
        assertTrue(first.imagePath.startsWith(".folder-previews/"));
        File image = new File(root, first.imagePath);
        Bitmap icon = BitmapFactory.decodeFile(image.getPath());
        assertNotNull(icon);
        try {
            assertEquals(192, icon.getWidth());
            assertEquals(96, icon.getHeight());
            assertEquals(0xff118833, icon.getPixel(0, 0));
        } finally {
            icon.recycle();
        }
        reader = new FolderPreviewReader(context, root);
        Info next = inspect(uri, Kind.JAR);
        assertEquals(first.imagePath, next.imagePath);
        assertEquals(1, image.getParentFile().list().length);
        assertArrayEquals(source, Files.readAllBytes(new File(uri.getPath()).toPath()));
    }

    @Test public void invalidPrimaryIconCanFallBackToMidletOne() throws Exception {
        String fields = FIELDS + "MIDlet-Icon: /broken.png\nMIDlet-1: Cedar, good.png, Main\n";
        Uri uri = write("game.jar", zip("META-INF/MANIFEST.MF", fields.getBytes(StandardCharsets.UTF_8),
                "broken.png", new byte[]{1, 2, 3}, "good.png", png(16, 16)));
        Info info = inspect(uri, Kind.JAR);
        assertEquals(Reason.NONE, info.reason);
        assertNotNull(info.imagePath);
    }

    @Test public void badMissingAndExcessiveArtworkNeverBlockThePackage() throws Exception {
        for (byte[] art : new byte[][] { new byte[]{0, 1}, new byte[524289], png(1025, 2) }) {
            Uri uri = write("game.jar", jar("MIDlet-Icon: /images/green.png\n", art));
            Info info = inspect(uri, Kind.JAR);
            assertEquals(Reason.NONE, info.reason);
            assertNull(info.imagePath);
        }
        for (String path : new String[]{"missing.png", "../images/green.png", ""}) {
            Info info = inspect(write("game.jar", jar("MIDlet-Icon: " + path, png(8, 8))), Kind.JAR);
            assertEquals(Reason.NONE, info.reason);
            assertNull(info.imagePath);
        }
        assertFalse(new File(root, FolderPreviewCache.PREFIX).exists());
    }

    @Test public void cacheCollisionCannotReplaceExistingBytes() throws Exception {
        Uri uri = write("game.jar", jar("MIDlet-Icon: images/green.png", png(32, 32)));
        Info first = inspect(uri, Kind.JAR);
        File existing = new File(root, first.imagePath);
        byte[] custom = { 5, 4, 3, 2, 1 };
        Files.write(existing.toPath(), custom);
        Info second = inspect(uri, Kind.JAR);
        assertEquals(Reason.NONE, second.reason);
        assertNull(second.imagePath);
        assertArrayEquals(custom, Files.readAllBytes(existing.toPath()));
    }

    @Test public void singleZipUsesOnlyGameAndMultipleOrUnsafeEntriesNeedReview() throws Exception {
        byte[] game = jar("MIDlet-Icon: /images/green.png", png(32, 32));
        byte[] other = { 1 };
        Uri uri = write("one.zip", zip("dir/one.JAR", game, "note.txt", other));
        Info one = inspect(uri, Kind.ZIP);
        assertEquals(Reason.NONE, one.reason);
        assertEquals("dir/one.JAR", one.archiveEntry);
        assertEquals("Cedar", one.metadata.title);
        assertNotNull(one.imagePath);
        for (String otherGame : new String[]{"two.jar", "two.MPN", "two.kjx"}) {
            Info many = inspect(write("many.zip", zip("one.jar", game, otherGame, other)), Kind.ZIP);
            assertEquals(Reason.AMBIGUOUS, many.reason);
            assertNull(many.archiveEntry);
            assertNull(many.metadata);
            assertNull(many.imagePath);
        }
        assertEquals(Reason.CORRUPT, inspect(write("bad.zip", zip("../x.jar", game)), Kind.ZIP).reason);
        assertEquals(Reason.CORRUPT, inspect(write("bad.zip", zip("x.jar", other)), Kind.ZIP).reason);
        assertEquals(Reason.UNSUPPORTED, inspect(write("docs.zip", zip("note", other)), Kind.ZIP).reason);
        assertEquals(Reason.MISSING_JAR, inspect(write("lost.zip", zip("x.jad", other)), Kind.ZIP).reason);
    }

    @Test public void sevenZipIsListedBeforeLookingInsideTheJar() throws Exception {
        byte[] game = jar("MIDlet-Icon: images/green.png", png(24, 24));
        for (boolean multiple : new boolean[]{false, true}) {
            File file = new File(root, multiple ? "multiple.7z" : "single.7z");
            try (SevenZOutputFile archive = new SevenZOutputFile(file)) {
                archive.setContentCompression(SevenZMethod.COPY);
                for (String name : new String[]{"nested/game.jar", multiple ? "another.jar" : "note.txt"}) {
                    SevenZArchiveEntry entry = new SevenZArchiveEntry();
                    entry.setName(name);
                    archive.putArchiveEntry(entry);
                    archive.write(game);
                    archive.closeArchiveEntry();
                }
            }
            Info info = inspect(Uri.fromFile(file), Kind.SEVEN_Z);
            assertEquals(multiple ? Reason.AMBIGUOUS : Reason.NONE, info.reason);
            if (multiple) assertNull(info.imagePath);
            else {
                assertEquals("nested/game.jar", info.archiveEntry);
                assertEquals("Cedar", info.metadata.title);
                assertNotNull(info.imagePath);
            }
        }
    }

    @Test public void zipUsesOnlyTheMatchingSiblingDescriptorForArtwork() throws Exception {
        byte[] game = jar("", png(32, 32));
        byte[] descriptor = jad("game.jar", game.length, "MIDlet-Icon: /IMAGES/GREEN.PNG");
        Info paired = inspect(write("a.zip", zip("kit/Game.JAD", descriptor, "kit/Game.jar", game)), Kind.ZIP);
        assertEquals(Reason.NONE, paired.reason);
        assertNotNull(paired.imagePath);
        Info separate = inspect(write("b.zip", zip("x/Game.jad", descriptor, "y/Game.jar", game)), Kind.ZIP);
        assertEquals(Reason.NONE, separate.reason);
        assertNull(separate.imagePath);
    }

    @Test public void interruptedProbeDiscardsOnlyItsTemporaryFile() throws Exception {
        byte[] game = jar("", new byte[0]);
        Uri uri = write("game.jar", game);
        Thread.currentThread().interrupt();
        try {
            inspect(uri, Kind.JAR);
            fail();
        } catch (InterruptedIOException expected) {
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        assertArrayEquals(new String[]{"game.jar"}, root.list());
        assertArrayEquals(game, Files.readAllBytes(new File(uri.getPath()).toPath()));
    }

    @Test public void kjxEnvelopeUsesEmbeddedDescriptorAndJar() throws Exception {
        byte[] game = jar("", png(16, 16));
        byte[] descriptor = jad("a.jar", game.length, "MIDlet-Icon: images/green.png");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeBytes("KJX");
            out.writeByte(1);
            out.writeByte(0);
            out.writeShort(descriptor.length);
            out.writeByte(0);
            out.write(descriptor);
            out.write(game);
        }
        Info info = inspect(write("a.kjx", bytes.toByteArray()), Kind.KJX);
        assertEquals(Reason.NONE, info.reason);
        assertEquals("Cedar", info.metadata.title);
        assertNotNull(info.imagePath);
    }

    @Test public void missingBrokenAndOversizePackagesDoNotMasqueradeAsValid() throws Exception {
        assertEquals(Reason.UNREADABLE, inspect(Uri.fromFile(new File(root, "absent.jar")), Kind.JAR).reason);
        assertEquals(Reason.CORRUPT, inspect(write("bad.jar", new byte[]{4}), Kind.JAR).reason);
        assertEquals(Reason.CORRUPT, inspect(write("empty.jar", zip()), Kind.JAR).reason);
        assertEquals(Reason.LIMIT, reader.readJad(write("big.jad", new byte[65537])).reason);
        Uri large = write("big.jar", zip("META-INF/MANIFEST.MF", new byte[65537]));
        assertEquals(Reason.LIMIT, inspect(large, Kind.JAR).reason);
    }
}
