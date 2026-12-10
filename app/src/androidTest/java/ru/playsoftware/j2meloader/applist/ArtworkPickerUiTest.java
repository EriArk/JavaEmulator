package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.ImageView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.config.Config;
import static org.junit.Assert.*;

/** Opt-in test with an installed card whose original artwork is automatic. */
public class ArtworkPickerUiTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final int CYAN = 0xff11ccd1, RED = 0xffc73048, GREEN = 0xff18ca63;

    private void action(ActivityScenario<MainActivity> screen, String method, Class<?>[] types, Object... args) {
        screen.onActivity(a -> {
            AppsListFragment f = (AppsListFragment)a.getSupportFragmentManager().findFragmentById(R.id.container);
            try {
                Method m = AppsListFragment.class.getDeclaredMethod(method, types);
                m.setAccessible(true);
                m.invoke(f, args);
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        });
    }

    private AppItem visible(ActivityScenario<MainActivity> screen, String title, boolean icon, Integer color) {
        AtomicReference<AppItem> found = new AtomicReference<>();
        long until = SystemClock.uptimeMillis() + 15000;
        do {
            screen.onActivity(a -> {
                RecyclerView list = a.findViewById(R.id.apps_recycler);
                if (list == null || list.hasPendingAdapterUpdates()) return;
                AppsListAdapter adapter = (AppsListAdapter)list.getAdapter();
                if (adapter == null) return;
                for (int i = 0; i < adapter.getItemCount(); i++) {
                    AppItem item = adapter.getItem(i);
                    if (!title.equals(item.getTitle())) continue;
                    RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(i);
                    if (row == null) { list.scrollToPosition(i); return; }
                    ImageView view = row.itemView.findViewById(icon ? R.id.icon : R.id.cover);
                    if (!view.isShown() || !(view.getDrawable() instanceof BitmapDrawable)) return;
                    Bitmap bitmap = ((BitmapDrawable)view.getDrawable()).getBitmap();
                    if (color == null || color == bitmap.getPixel(bitmap.getWidth()/2, bitmap.getHeight()/2)) found.set(item);
                    return;
                }
            });
            if (found.get() != null) return found.get();
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < until);
        throw new AssertionError("Timed out waiting for " + title + " artwork " + color);
    }

    private void pick(ActivityScenario<MainActivity> screen, AppItem item, boolean icon, File image, boolean recreate) {
        action(screen, "selectArtworkTarget", new Class[]{AppItem.class, boolean.class}, item, icon);
        if (recreate) screen.recreate();
        action(screen, "onArtworkPicked", new Class[]{Uri.class}, image == null ? null : Uri.fromFile(image));
    }

    private File png(File root, String name, int color) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        File image = new File(root, name);
        try (OutputStream out = new FileOutputStream(image)) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out)); }
        finally { bitmap.recycle(); }
        return image;
    }

    private void runMophun(ActivityScenario<MainActivity> screen, AppItem item) throws Exception {
        String className = "ru.playsoftware.j2meloader.mophun.MophunGameActivity";
        android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        android.app.Instrumentation.ActivityMonitor monitor = inst.addMonitor(className,null,false);
        android.app.Activity game = null;
        try {
            screen.onActivity(a -> a.startActivity(new android.content.Intent().setClassName(context,className)
                    .putExtra("id",item.getPath()).putExtra("title",item.getTitle()).putExtra("externalLaunch",true)));
            game = monitor.waitForActivityWithTimeout(10000);
            assertNotNull("Mophun game activity",game);
            java.lang.reflect.Field sessionField = game.getClass().getDeclaredField("session");
            sessionField.setAccessible(true);
            final android.app.Activity running = game;
            java.util.concurrent.atomic.AtomicBoolean playing = new java.util.concurrent.atomic.AtomicBoolean();
            long end = SystemClock.uptimeMillis()+12000;
            do {
                inst.runOnMainSync(() -> {
                    try {
                        Object session = sessionField.get(running);
                        if (session == null) return;
                        Object frame = session.getClass().getMethod("screen").invoke(session);
                        if (frame != null) playing.set(((Number)frame.getClass().getField("flips").get(frame)).longValue() >= 20);
                    } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                });
                if (playing.get()) return;
                SystemClock.sleep(150);
            } while (SystemClock.uptimeMillis()<end);
            fail("Mophun did not present 20 frames");
        } finally {
            inst.removeMonitor(monitor);
            if (game != null) inst.runOnMainSync(game::finish);
            inst.waitForIdleSync();
        }
    }

    @Test public void renderedArtworkFollowsPickerRecreationReplacementAndSingleAssetReset() throws Exception {
        String title = InstrumentationRegistry.getArguments().getString("artworkTitle");
        Assume.assumeNotNull(title);
        int shelf = Integer.parseInt(InstrumentationRegistry.getArguments().getString("artworkShelf"));
        File temp = Files.createTempDirectory(context.getCacheDir().toPath(),"picker-images").toFile();
        try (LibraryPreferencesSnapshot prefs = new LibraryPreferencesSnapshot(context)) {
            new LibraryNavigation(PreferenceManager.getDefaultSharedPreferences(context)).save(shelf,0,0,0,title,null);
            try (ActivityScenario<MainActivity> screen = ActivityScenario.launch(MainActivity.class)) {
                AppItem item = visible(screen,title,false,null);
                File dir = item instanceof ExternalLibrary.Item ? ((ExternalLibrary.Item)item).getArtworkDirectory() : new File(item.getPathExt());
                File icon = new File(dir,GameArtwork.USER_ICON), cover = new File(dir,GameArtwork.USER_COVER);
                assertFalse("Fixture already has a user icon",icon.exists());
                assertFalse("Fixture already has a user cover",cover.exists());
                try {
                    File cyan = png(temp,"cyan.png",CYAN), red = png(temp,"red.png",RED);
                    File green = png(temp,"green.png",GREEN), invalid = new File(temp,"empty.png");
                    assertTrue(invalid.createNewFile());
                    pick(screen,item,false,cyan,true);
                    visible(screen,title,false,CYAN);
                    pick(screen,item,false,red,false);
                    visible(screen,title,false,RED);
                    pick(screen,item,false,null,false);
                    pick(screen,item,false,invalid,false);
                    pick(screen,item,true,green,false);
                    screen.onActivity(a -> a.findViewById(R.id.view_mode_grid).performClick());
                    visible(screen,title,true,GREEN);
                    screen.onActivity(a -> a.findViewById(R.id.view_mode_list).performClick());
                    visible(screen,title,true,GREEN);
                    if (shelf == 2) runMophun(screen,item);
                    screen.recreate();
                    visible(screen,title,true,GREEN);
                    assertArrayEquals(Files.readAllBytes(red.toPath()),Files.readAllBytes(cover.toPath()));
                    action(screen,"refreshArtwork",new Class[]{AppItem.class,String.class},item,GameArtwork.USER_COVER);
                    long end = SystemClock.uptimeMillis()+8000;
                    while (cover.exists() && SystemClock.uptimeMillis()<end) SystemClock.sleep(50);
                    assertFalse(cover.exists());
                    assertArrayEquals(Files.readAllBytes(green.toPath()),Files.readAllBytes(icon.toPath()));
                    action(screen,"refreshArtwork",new Class[]{AppItem.class,String.class},item,GameArtwork.USER_ICON);
                    end = SystemClock.uptimeMillis()+8000;
                    while (icon.exists() && SystemClock.uptimeMillis()<end) SystemClock.sleep(50);
                    assertFalse(icon.exists());
                    assertFalse("Reset promoted an automatic cover",cover.exists());
                } finally {
                    Files.deleteIfExists(icon.toPath());
                    Files.deleteIfExists(cover.toPath());
                    if (!(item instanceof ExternalLibrary.Item)) {
                        GameArtwork.applyPaths(item, dir);
                        try (AppDatabase db = AppDatabase.open(context, Config.getEmulatorDir())) {
                            db.appItemDao().updateArtwork(item.getId(),item.getPath(),item.getImagePath(),item.getCoverPath());
                        }
                    }
                }
            }
        } finally { ru.playsoftware.j2meloader.util.FileUtils.deleteDirectory(temp); }
    }
}
