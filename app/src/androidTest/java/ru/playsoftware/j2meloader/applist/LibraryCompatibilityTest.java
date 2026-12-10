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
        assumeTrue(BuildConfig.BB10_PROBE && BuildConfig.WQX_PROBE && BuildConfig.NEWTON_PROBE && BuildConfig.SPMP8000_PROBE);
        File root = Files.createTempDirectory(context.getCacheDir().toPath(), "card-identity").toFile();
        Context isolated = new ContextWrapper(context) {
            @Override public File getFilesDir() { return root; }
            @Override public File getExternalFilesDir(String type) { return root; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(root.getName() + name, mode);
            }
        };
        Method lookup = AppsListFragment.class.getDeclaredMethod("findArtworkTarget",
                Context.class, int.class, int.class, String.class, String.class);
        lookup.setAccessible(true);
        int[] shelves = {81, 77, 48, 74};
        String[] engines = {"bb10", "wqx", "newton", "spmp8000"};
        String[] filenames = {"game.bar", "game.fls", "game.pkg", "content/game.bin"};
        File volume = new File(root, "registered-volume");
        io.github.eriark.abyssme.storage.StoragePaths.write(
                io.github.eriark.abyssme.storage.StoragePaths.pointer(isolated),
                new org.json.JSONObject().put("root", volume.getPath()));
        File library = new File(volume, "library");
        try {
            for (int i = 0; i < shelves.length; i++) {
                for (int ordinal = 1; ordinal <= 2; ordinal++) {
                    String hash = String.format(java.util.Locale.ROOT,"%064x",ordinal);
                    File dir = new File(library, engines[i] + "/packages/" + hash);
                    File payload = new File(dir, filenames[i]);
                    assertTrue(payload.getParentFile().mkdirs());
                    Files.write(new File(dir,"card.properties").toPath(),"title=test\n".getBytes("UTF-8"));
                    assertTrue(payload.createNewFile());
                    int previous = (i < 2 ? -469000000 : -910000000) + ordinal - 1;
                    isolated.getSharedPreferences(engines[i]+"-card-ids",0).edit().putInt(hash,previous).commit();
                }
            }
            AppsListFragment fragment = new AppsListFragment();
            java.util.Set<Long> stableIds = new java.util.HashSet<>();
            java.util.concurrent.atomic.AtomicReference<AppsListAdapter> adapterRef = new java.util.concurrent.atomic.AtomicReference<>();
            instrumentation.runOnMainSync(() -> adapterRef.set(new AppsListAdapter(null)));
            AppsListAdapter adapter = adapterRef.get();
            java.lang.reflect.Field filtered = AppsListAdapter.class.getDeclaredField("filteredList");
            filtered.setAccessible(true);
            for (int shelf : shelves) {
                List<AppItem> cards = ExternalLibrary.readPlatform(isolated, shelf);
                assertEquals(2, cards.size());
                filtered.set(adapter,cards);
                for (int i=0; i<cards.size(); i++) {
                    assertTrue("RecyclerView stable ID collision",stableIds.add(adapter.getItemId(i)));
                    ExternalLibrary.Item card = (ExternalLibrary.Item)cards.get(i);
                    File directory = card.getArtworkDirectory();
                    Object[] args = {isolated, card.getId(), shelf, card.getPath(), directory.getAbsolutePath()};
                    ExternalLibrary.Item target = (ExternalLibrary.Item)lookup.invoke(fragment,args);
                    assertEquals(directory,target.getArtworkDirectory());
                    // Another registered library may have the very same installed package and numeric ID.
                    File other = new File(root,"other-volume");
                    File otherLibrary = new File(other,"library");
                    assertTrue(other.mkdir() && library.renameTo(otherLibrary));
                    File pointer = io.github.eriark.abyssme.storage.StoragePaths.pointer(isolated);
                    try {
                        io.github.eriark.abyssme.storage.StoragePaths.write(pointer,new org.json.JSONObject().put("root",other.getPath()));
                        assertEquals(2, ExternalLibrary.readPlatform(isolated,shelf).size());
                        lookup.invoke(fragment,args);
                        fail("Resolved picker from an inactive library");
                    } catch (java.lang.reflect.InvocationTargetException expected) {
                        assertTrue(expected.getCause() instanceof java.io.IOException);
                    } finally {
                        assertTrue(otherLibrary.renameTo(library) && other.delete());
                        io.github.eriark.abyssme.storage.StoragePaths.write(pointer,new org.json.JSONObject().put("root",volume.getPath()));
                    }
                    File offline = new File(root,"unmounted");
                    assertTrue(volume.renameTo(offline));
                    try {
                        lookup.invoke(fragment,args);
                        fail("Resolved artwork on an unavailable volume");
                    } catch (java.lang.reflect.InvocationTargetException expected) {
                        assertTrue(expected.getCause() instanceof java.io.IOException);
                    } finally { assertTrue(offline.renameTo(volume)); }
                }
            }
        } finally {
            ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(root);
            for (String engine : engines) context.deleteSharedPreferences(root.getName()+engine+"-card-ids");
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
