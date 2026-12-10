package ru.playsoftware.j2meloader.applist;

import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.List;
import org.junit.Test;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.ui.MenuLayout;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class LibraryCompatibilityTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();

    @Test public void existingOverlappingCardIdsResolveToTheirOwnStorage() throws Exception {
        assumeTrue(BuildConfig.BB10_PROBE && BuildConfig.WQX_PROBE);
        File root = Files.createTempDirectory(context.getCacheDir().toPath(), "card-identity").toFile();
        Context isolated = new ContextWrapper(context) {
            @Override public File getFilesDir() { return root; }
            @Override public File getExternalFilesDir(String type) { return root; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(root.getName() + name, mode);
            }
        };
        String hash = String.format(java.util.Locale.ROOT, "%064x", 1);
        Method lookup = AppsListFragment.class.getDeclaredMethod("findArtworkTarget",
                Context.class, int.class, int.class, String.class, String.class);
        lookup.setAccessible(true);
        int[] ids = new int[2];
        try {
            for (int shelf : new int[]{81, 77}) {
                boolean bb = shelf == 81;
                String engine = bb ? "bb10" : "wqx";
                File dir = new File(root, engine + "/packages/" + hash);
                assertTrue(dir.mkdirs());
                Files.write(new File(dir, "card.properties").toPath(), "title=test\n".getBytes("UTF-8"));
                assertTrue(new File(dir, bb ? "game.bar" : "game.fls").createNewFile());
            }
            for (int shelf : new int[]{81, 77}) {
                List<AppItem> cards = ExternalLibrary.readPlatform(isolated, shelf);
                assertEquals(1, cards.size());
                ExternalLibrary.Item card = (ExternalLibrary.Item)cards.get(0);
                ids[shelf == 81 ? 0 : 1] = card.getId();
                File directory = card.getArtworkDirectory();
                ExternalLibrary.Item target = (ExternalLibrary.Item)lookup.invoke(new AppsListFragment(), isolated,
                        card.getId(), shelf, card.getPath(), directory.getAbsolutePath());
                assertEquals(directory, target.getArtworkDirectory());
                assertEquals(card.getPath(), target.getPath());
            }
            assertEquals(ids[0], ids[1]);
        } finally {
            ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(root);
            for (String engine : new String[]{"bb10", "wqx"})
                context.deleteSharedPreferences(root.getName() + engine + "-card-ids");
        }
    }

    @Test public void systemFilesFollowsPortraitAndLandscapeMenus() throws Exception {
        assumeTrue(BuildConfig.SYMBIAN_EXPERIMENT);
        ComponentName screen = new ComponentName(context, "io.github.eriark.abyssme.symbian.SymbianActivity");
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_BEHIND,
                context.getPackageManager().getActivityInfo(screen, 0).screenOrientation);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String old = prefs.getString(MenuLayout.ORIENTATION, null);
        try {
            for (String mode : new String[]{"portrait", "landscape"}) {
                assertTrue(prefs.edit().putString(MenuLayout.ORIENTATION, mode).commit());
                try (ActivityScenario<SettingsActivity> settings = ActivityScenario.launch(SettingsActivity.class)) {
                    settings.onActivity(a -> a.startActivity(MenuLayout.systemFilesIntent(a)));
                    boolean portrait = "portrait".equals(mode);
                    long deadline = SystemClock.uptimeMillis() + 8000;
                    int matchingFrames = 0;
                    while (matchingFrames < 3 && SystemClock.uptimeMillis() < deadline) {
                        SystemClock.sleep(250);
                        Bitmap display = instrumentation.getUiAutomation().takeScreenshot();
                        assertNotNull(display);
                        try {
                            matchingFrames = (display.getHeight() > display.getWidth()) == portrait
                                    ? matchingFrames + 1 : 0;
                        } finally { display.recycle(); }
                    }
                    assertEquals(mode, 3, matchingFrames);
                    instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
                }
            }
        } finally { prefs.edit().putString(MenuLayout.ORIENTATION, old).commit(); }
    }
}
