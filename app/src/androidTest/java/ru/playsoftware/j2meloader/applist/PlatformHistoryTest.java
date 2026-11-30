// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Activity;
import android.app.Instrumentation;
import android.view.View;
import android.os.SystemClock;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Scanner;
import org.json.JSONObject;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import static org.junit.Assert.*;

public class PlatformHistoryTest {
    @Test public void availableTilesOpenTheirBundledDeviceHistory() throws Exception {
        Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            for (int shelf = 1; shelf < LibraryQuery.PLATFORMS.length; shelf++) {
                if (!LibraryNavigation.available(shelf)) continue;
                final int id = shelf;
                resumed(inst, MainActivity.class);
                home.onActivity(activity -> {
                    PlatformGridView grid = activity.findViewById(R.id.platform_grid);
                    grid.setGames(Collections.emptyList());
                    grid.setShowEmpty(true);
                    View tile = grid.findViewWithTag(id);
                    assertNotNull(LibraryQuery.PLATFORMS[id], tile);
                    if (id == 75) { // LavaX awaits historical provenance before publication.
                        assertNull(PlatformHistoryActivity.cardId(id));
                        assertFalse(tile.isLongClickable());
                    } else assertTrue(LibraryQuery.PLATFORMS[id], tile.performLongClick());
                });
                if (id == 75) continue;
                Activity card = resumed(inst, PlatformHistoryActivity.class);
                assertNotNull(LibraryQuery.PLATFORMS[id], card);
                try {
                    assertEquals(id, card.getIntent().getIntExtra("shelf", 0));
                    String asset = "platform-history/" + PlatformHistoryActivity.cardId(id) + ".json";
                    try (InputStream stream = card.getAssets().open(asset);
                         Scanner reader = new Scanner(stream, "UTF-8").useDelimiter("\\A")) {
                        JSONObject entry = new JSONObject(reader.next());
                        assertEquals(8, entry.getJSONObject("copy").length());
                        String file = new java.io.File(entry.getString("image")).getName().replace(".webp", "");
                        String sticker;
                        switch (file) {
                            case "jsky": case "doja": sticker = file; break;
                            case "pmb": sticker = "sticker_pmb887x"; break;
                            case "n9000": sticker = "sticker_nokiageos"; break;
                            default: sticker = file.startsWith("sticker_") ? file : "sticker_" + file.replace('-', '_');
                        }
                        assertEquals(sticker, card.getResources().getResourceEntryName(card.getIntent().getIntExtra("art", 0)));
                        inst.runOnMainSync(() -> {
                            ArrayList<View> found = new ArrayList<>();
                            card.getWindow().getDecorView().findViewsWithText(found, entry.optString("device"), View.FIND_VIEWS_WITH_TEXT);
                            assertFalse(entry.optString("id"), found.isEmpty());
                        });
                    }
                } finally { inst.runOnMainSync(card::finish); }
                inst.waitForIdleSync();
            }
        }
    }

    private static Activity resumed(Instrumentation inst, Class<? extends Activity> type) {
        Activity[] current = new Activity[1];
        long deadline = SystemClock.uptimeMillis() + 8000;
        do {
            inst.runOnMainSync(() -> {
                for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                    if (type.isInstance(activity) && !activity.isFinishing()) current[0] = activity;
            });
            if (current[0] != null) return current[0];
            SystemClock.sleep(40);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Activity did not resume: " + type.getSimpleName());
    }
}
