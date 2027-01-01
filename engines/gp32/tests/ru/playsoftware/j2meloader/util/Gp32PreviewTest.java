// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.DataOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class Gp32PreviewTest {
    private static final String ID = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String KEY = "gp32-" + ID;
    private static final int R = 0xffff0000, G = 0xff00ff00, B = 0xff0000ff, Y = 0xffffff00;
    private static final int[][] CORNERS = {{R, G, B, Y}, {B, R, Y, G}, {Y, B, G, R}, {G, Y, R, B}};
    private final Context target = InstrumentationRegistry.getInstrumentation().getTargetContext();
    @Rule public final TemporaryFolder work = new TemporaryFolder(target.getCacheDir());

    private final class Host extends ContextWrapper implements Gp32Preview.Source {
        int degrees;
        Host() { super(target); }
        @Override public File getCacheDir() { return work.getRoot(); }
        @Override public File getFilesDir() { return work.getRoot(); }
        @Override public File getExternalFilesDir(String type) { return work.getRoot(); }
        @Override public int previewRotation() { return degrees; }
    }

    private static int[] lcd() {
        int[] pixels = new int[320 * 240];
        for (int y = 0; y < 240; y++) for (int x = 0; x < 320; x++)
            pixels[y * 320 + x] = CORNERS[0][(y < 120 ? 0 : 2) + (x < 160 ? 0 : 1)];
        return pixels;
    }

    private static Bitmap raw() {
        return Bitmap.createBitmap(lcd(), 320, 240, Bitmap.Config.ARGB_8888);
    }

    private static void check(Bitmap image, int turns) {
        assertNotNull(image);
        int w = turns % 2 == 0 ? 320 : 240;
        int h = turns % 2 == 0 ? 240 : 320;
        assertEquals(w, image.getWidth());
        assertEquals(h, image.getHeight());
        // Test the high bit of each channel away from edges to tolerate JPEG rounding.
        for (int i = 0; i < 4; i++) {
            int pixel = image.getPixel(i % 2 == 0 ? 16 : w - 17, i < 2 ? 16 : h - 17);
            assertEquals("turns " + turns + ", corner " + i, CORNERS[turns][i] & 0x808080, pixel & 0x808080);
        }
    }

    private Path config() throws Exception {
        return Files.createDirectories(work.getRoot().toPath().resolve("configs/" + KEY)).resolve("config.json");
    }

    private Path oldPicture(String key) throws Exception {
        Path file = work.getRoot().toPath().resolve("recent-frame");
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeUTF(key);
            assertTrue(raw().compress(Bitmap.CompressFormat.JPEG, 87, out));
        }
        return file;
    }

    @Test public void recentPictureKeepsCaptureAngleAcrossReopen() throws Exception {
        Host game = new Host();
        Bitmap lcd = raw();
        Files.write(config(), "{\"ScreenRotation\":270}".getBytes(StandardCharsets.UTF_8));
        int saves = 0;
        for (int turns : new int[]{3, 0, 1, 2}) {
            game.degrees = 90 * turns;
            RecentSession session = new RecentSession();
            session.active(game, KEY, true, () -> lcd);
            SystemClock.sleep(260);
            session.active(game, KEY, false, () -> lcd);
            check(RecentSession.frame(new Host(), KEY), turns);
            check(RecentSession.frame(game, KEY), turns);
            assertNull(RecentSession.frame(game, "gp32-" + ID.replace('0', '1')));
            assertTrue(RecentSession.elapsed(game, KEY) >= 250L * ++saves);
            check(lcd, 0);
        }
    }

    @Test public void rc13CacheUsesSavedPictureRotationWithoutWriting() throws Exception {
        Host game = new Host();
        Path cache = oldPicture(KEY);
        byte[] before = Files.readAllBytes(cache);
        check(RecentSession.frame(game, KEY), 0);
        assertFalse(new File(work.getRoot(), "configs").exists());
        Path settings = config();
        for (int turns : new int[]{3, 0, 1, 2}) {
            String json = "{\"Orientation\":2,\"ScreenRotation\":" + (90 * turns) + ",\"other\":{\"ScreenRotation\":90}}";
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            Files.write(settings, bytes);
            check(RecentSession.frame(game, KEY), turns);
            assertArrayEquals(bytes, Files.readAllBytes(settings));
        }
        for (String invalid : new String[]{"{}", "{\"ScreenRotation\":270", "{\"ScreenRotation\":45}",
                "{\"ScreenRotation\":null}", "{\"ScreenRotation\":\"bad\"}"}) {
            Files.write(settings, invalid.getBytes(StandardCharsets.UTF_8));
            check(RecentSession.frame(game, KEY), 0);
        }
        assertArrayEquals(before, Files.readAllBytes(cache));
    }

    @Test public void otherKeysAndNonNativeImagesStayUnchanged() throws Exception {
        Host game = new Host();
        Files.write(config(), "{\"ScreenRotation\":270}".getBytes(StandardCharsets.UTF_8));
        for (String key : new String[]{"gp32-../" + KEY, "gp32-test", "gp2x-" + ID}) {
            oldPicture(key);
            assertNull(RecentSession.frame(game, KEY));
            check(RecentSession.frame(game, key), 0);
        }
        Bitmap portrait = Gp32Preview.rotate(raw(), -90);
        check(portrait, 3);
        assertSame(portrait, Gp32Preview.legacy(game, portrait, KEY));
        assertSame(portrait, Gp32Preview.rotate(portrait, 360));
        assertNull(Gp32Preview.legacy(game, null, KEY));
    }

    @Test public void shelfUsesTheFirstNonblankFrameForEveryRotation() throws Exception {
        File dir = work.newFolder("gp32", "packages", ID);
        File preview = new File(dir, "preview.png");
        assertTrue(new File(dir, "card.properties").createNewFile());
        Files.write(preview.toPath(), new byte[]{1, 2, 3});
        List<Runnable> jobs = new ArrayList<>();
        Gp32Preview capture = new Gp32Preview(dir, 2, jobs::add);
        int[] source = lcd();
        capture.offer(source, 270);
        int[] blank = new int[source.length];
        for (int i = 0; i < 60; i++) capture.offer(blank, 270);
        assertTrue(jobs.isEmpty());
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(preview.toPath()));
        for (int turns : new int[]{3, 1, 2, 0}) {
            capture.offer(source, turns * 90);
            java.util.Arrays.fill(source, R);
            capture.offer(source, turns * 90);
            assertEquals(1, jobs.size());
            jobs.remove(0).run();
            check(BitmapFactory.decodeFile(preview.getPath()), turns);
        }
    }

    @Test public void explicitAndImportedArtworkWin() throws Exception {
        File dir = work.newFolder("gp32", "packages", ID);
        File preview = new File(dir, "preview.png");
        assertTrue(new File(dir, "card.properties").createNewFile());
        for (String name : new String[]{"cover.png", "icon.png", "user-cover.png", "user-icon.png"}) {
            Path art = Files.write(new File(dir, name).toPath(), new byte[]{7, 4});
            new Gp32Preview(dir, 1, Runnable::run).offer(lcd(), 270);
            assertFalse(preview.exists());
            assertArrayEquals(new byte[]{7, 4}, Files.readAllBytes(art));
            Files.delete(art);
        }
    }
}
