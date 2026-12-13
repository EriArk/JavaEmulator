// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.*;
import java.util.*;
import static org.junit.Assert.*;
import ru.playsoftware.j2meloader.catalog.GameInformation;

public class GameGenresTest {
    private final Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final GameGenres index = GameGenres.get(c);
    private final AppItem item = new AppItem("genres-test-"+UUID.randomUUID(),"Test racer","Studio","1");
    private final SharedPreferences store = c.getSharedPreferences("game-genres",0);

    @After public void cleanup() {
        String key = GameGenres.key(item);
        store.edit().remove("auto/"+key).remove("manual/"+key).remove("source/"+key).commit();
    }

    @Test public void reviewedEditionsAndHierarchy() throws Exception {
        assertEquals(337,index.names.size());
        assertTrue(index.contains("first-person-shooter","fps"));
        ArchiveCatalogue catalogue = new ArchiveCatalogue(c);
        Set<Integer> shelves = new HashSet<>();
        int count = 0;
        for (JSONObject game : catalogue.games) {
            Set<String> tags = index.tags(game,null);
            assertFalse(tags.isEmpty());
            assertEquals(game.getJSONArray("genres").length(),tags.size());
            shelves.add(game.getInt("platform"));
            if ("netpress.sudoku-j2me".equals(game.getString("id"))) {
                AppItem installed = new AppItem("genres-test-sudoku","renamed","test","0");
                installed.setSourceHash(game.getString("sha256"));
                assertEquals(tags,index.automatic(installed));
                assertTrue(index.matches(tags,Collections.singleton("puzzle")));
                assertFalse(index.matches(tags,Collections.singleton("sokoban")));
            }
            count++;
        }
        assertTrue(count>=45 && shelves.size()>=22);
    }

    @Test public void manualOverrideResetAndBackup() throws Exception {
        assertTrue(index.matches(index.tags(item),Collections.singleton("?")));
        Set<String> choice = new LinkedHashSet<>(Arrays.asList("action","snake","sokoban"));
        index.save(item,choice);
        assertTrue(index.matches(index.tags(item),Collections.singleton("arcade")));
        assertTrue(index.matches(index.tags(item),Collections.singleton("puzzle")));
        assertTrue(index.matches(index.tags(item),new HashSet<>(Arrays.asList("shooters","snake"))));
        item.setFavorite(true);
        List<AppItem> games = Collections.singletonList(item);
        assertEquals(games,LibraryQuery.select(games,AppsListAdapter.CATEGORY_FAVORITES,1,0,"Studio",index,Collections.singleton("snake")));
        assertEquals(games,LibraryQuery.select(games,0,0,0,"box pushing",index,Collections.emptySet()));
        assertTrue(LibraryQuery.select(games,0,2,0,"Test",index,choice).isEmpty());
        index.save(item,Collections.emptySet());
        JSONObject card = new JSONObject("{\"schema\":1,\"status\":\"found\",\"sources\":[\"https://example.org\"],\"genres\":[\"racing\",\"invalid\"],\"genreSource\":\"source\"}");
        index.remember(item,card);
        assertTrue(index.tags(item).isEmpty());
        com.google.gson.JsonObject info = new com.google.gson.JsonObject();
        index.backup(info,item,null);
        cleanup();
        index.restore(info,item,null);
        assertTrue(index.manual(item));
        assertTrue(index.tags(item).isEmpty());
        index.save(item,null);
        assertEquals(Collections.singleton("racing"),index.tags(item));
    }

    @Test public void legacyCardInDifferentLanguage() throws Exception {
        JSONObject query = GameInformation.archiveQuery(c,item).put("language","de");
        String key = GameGenres.reviewKey(query);
        String old = index.reviews.getString(key,null);
        try {
            index.reviews.edit().putString(key,"{\"schema\":1,\"status\":\"found\",\"sources\":[\"https://example.org\"],\"fields\":{\"genre\":\"Schach, FPS\"}}").apply();
            index.migrate(c,Collections.singletonList(item));
            assertEquals(new HashSet<>(Arrays.asList("chess","first-person-shooter")),index.tags(item));
        } finally { index.reviews.edit().putString(key,old).commit(); }
    }

    @Test public void labelsSurviveLocaleChanges() {
        try {
            for (String locale : new String[]{"ru","es","pt-BR","fr","de","ja","zh-CN","en"}) {
                android.content.res.Configuration config = new android.content.res.Configuration(c.getResources().getConfiguration());
                config.setLocale(Locale.forLanguageTag(locale));
                GameGenres translated = GameGenres.get(c.createConfigurationContext(config));
                assertEquals(337,translated.names.size());
                assertTrue(translated.search(Collections.singleton("sudoku"),
                        GameGenres.fold(translated.names.get("puzzle"))));
                assertTrue(translated.contains("role-playing","rpg"));
                index.save(item,Collections.singleton("sudoku"));
                assertEquals(Collections.singleton("sudoku"),translated.tags(item));
            }
        } finally { GameGenres.get(c); }
    }

    @Test public void touchSelectionAndControllerApplyInBothLayouts() throws Exception {
        android.app.Instrumentation ins = InstrumentationRegistry.getInstrumentation();
        android.app.UiAutomation ui = ins.getUiAutomation();
        SharedPreferences preferences = androidx.preference.PreferenceManager.getDefaultSharedPreferences(c);
        String layout = ru.playsoftware.j2meloader.ui.InterfaceLayout.KEY;
        String previous = preferences.getString(layout,null);
        boolean enabled = index.reviews.getBoolean("online",false);
        boolean configured = index.reviews.contains("online");
        try (LibraryPreferencesSnapshot ignored = new LibraryPreferencesSnapshot(c)) {
            index.reviews.edit().putBoolean("online",false).commit();
            for (String mode : new String[]{"modern","classic"}) {
                preferences.edit().putString(layout,mode).commit();
                try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> scenario =
                        androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
                    Set<String> selection = new HashSet<>();
                    java.util.concurrent.CountDownLatch saved = new java.util.concurrent.CountDownLatch(1);
                    String[] unknown = new String[1];
                    scenario.onActivity(a -> {
                        unknown[0] = a.getString(ru.playsoftware.j2meloader.R.string.genre_unknown);
                        GenrePicker.filter(a,selection,saved::countDown,null).performClick();
                    });
                    ins.waitForIdleSync();
                    android.graphics.Rect rect = new android.graphics.Rect();
                    for (int n=0; n<20 && rect.isEmpty(); n++) {
                        Thread.sleep(100);
                        android.view.accessibility.AccessibilityNodeInfo root = ui.getRootInActiveWindow();
                        if (root != null) for (android.view.accessibility.AccessibilityNodeInfo node :
                                root.findAccessibilityNodeInfosByText(unknown[0]))
                            if (unknown[0].contentEquals(node.getText())) node.getBoundsInScreen(rect);
                    }
                    assertFalse(mode,rect.isEmpty());
                    long time = android.os.SystemClock.uptimeMillis();
                    for (int action : new int[]{0,1}) {
                        android.view.MotionEvent e = android.view.MotionEvent.obtain(time,android.os.SystemClock.uptimeMillis(),
                                action,rect.centerX(),rect.centerY(),0);
                        e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                        ins.sendPointerSync(e); e.recycle();
                    }
                    ins.waitForIdleSync();
                    ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_DOWN);
                    ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
                    ins.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
                    assertTrue(mode, saved.await(3,java.util.concurrent.TimeUnit.SECONDS));
                    assertEquals(mode,Collections.singleton("?"),selection);
                    assertFalse(index.reviews.getBoolean("online",true));
                }
            }
        } finally {
            preferences.edit().putString(layout,previous).commit();
            if (configured) index.reviews.edit().putBoolean("online",enabled).commit();
            else index.reviews.edit().remove("online").commit();
        }
    }
}
