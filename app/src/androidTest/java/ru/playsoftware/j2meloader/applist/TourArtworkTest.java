// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

public class TourArtworkTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();
    private final Context app = runner.getTargetContext();

    @Test public void everyTourHasAUniquePrintAndAnApprovedGuide() throws Exception {
        GuidedTours tours = new GuidedTours(app);
        assertEquals(36, tours.coverLayout.length());
        HashSet<Integer> prints = new HashSet<>(), poses = new HashSet<>();
        for (String id : tours.tours.keySet()) {
            JSONObject slot = tours.coverLayout.getJSONObject(id);
            int cover = tours.cover(app, id);
            assertTrue(cover != 0 && prints.add(cover));
            checkBounds(cover, 960, 640);
            String name = slot.getString("pose");
            assertNotEquals("point_" + slot.getString("edge"), name);
            int pose = app.getResources().getIdentifier("museum_guide_" + name, "drawable", app.getPackageName());
            assertNotEquals(0, pose);
            if (poses.add(pose)) checkBounds(pose, 512, 512);
        }
        assertEquals(36, prints.size());
        assertEquals(6, poses.size());

        HashSet<String> featured = new HashSet<>();
        for (int seed = 0; seed < 256; seed++) {
            List<JSONObject> slides = tours.featured(seed);
            assertEquals(6, slides.size());
            assertEquals("tour-07", slides.get(0).getString("id"));
            assertEquals(6, new HashSet<>(slides).size());
            for (int i = 0; i < slides.size(); i++) {
                String id = slides.get(i).getString("id");
                featured.add(id);
                for (int step = 1; step <= 2; step++) {
                    String next = slides.get((i + step) % slides.size()).getString("id");
                    assertNotEquals(tours.coverLayout.getJSONObject(id).getString("pose"),
                            tours.coverLayout.getJSONObject(next).getString("pose"));
                }
            }
        }
        assertEquals(tours.tours.keySet(), featured);
    }

    private void checkBounds(int id, int w, int h) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(app.getResources(), id, options);
        assertEquals(w, options.outWidth);
        assertEquals(h, options.outHeight);
    }

    // Explicit, private-device capture pass. Restore the existing choice even on failure.
    @Test public void compareGuideVisibility() throws Exception {
        org.junit.Assume.assumeTrue(app.getPackageName().endsWith(".dingoocheck.debug")
                && InstrumentationRegistry.getArguments().getString("tourProof") != null);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
        String key = "pref_museum_guide";
        boolean had = prefs.contains(key), value = prefs.getBoolean(key, true);
        try {
            for (boolean on : new boolean[]{true, false}) {
                prefs.edit().putBoolean(key, on).commit();
                for (String section : new String[]{"museum", "tours"}) {
                    ArchiveActivity host = (ArchiveActivity) runner.startActivitySync(
                            ArchiveActivity.intent(app, section).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    try {
                        WebView web = gallery(host.getWindow().getDecorView());
                        assertNotNull(web);
                        String ready = "document.querySelectorAll('.tour-print').length===6 && "
                                + "document.querySelectorAll('.tour-guide').length===" + (on ? 6 : 0)
                                + " && [...document.querySelectorAll('.tour-print img')].every(i=>i.complete && i.naturalWidth>0)"
                                + " && document.documentElement.scrollWidth<=innerWidth+1";
                        ArrayBlockingQueue<String> result = new ArrayBlockingQueue<>(1);
                        long until = SystemClock.uptimeMillis()+8000;
                        do {
                            runner.runOnMainSync(() -> web.evaluateJavascript(ready, result::offer));
                            if ("true".equals(result.poll(2,TimeUnit.SECONDS))) break;
                            SystemClock.sleep(100);
                        } while (SystemClock.uptimeMillis() < until);
                        assertTrue(section, SystemClock.uptimeMillis() < until);
                        SystemClock.sleep(400);
                        Bitmap shot = runner.getUiAutomation().takeScreenshot();
                        try (FileOutputStream out = app.openFileOutput("proof-" + section +
                                (on ? "-on" : "-off") + ".png", Context.MODE_PRIVATE)) {
                            assertTrue(shot.compress(Bitmap.CompressFormat.PNG, 100, out));
                        } finally { shot.recycle(); }
                    } finally { runner.runOnMainSync(host::finish); runner.waitForIdleSync(); }
                }
            }
        } finally {
            if (had) prefs.edit().putBoolean(key,value).commit();
            else prefs.edit().remove(key).commit();
        }
    }

    private static WebView gallery(View v) {
        if (v instanceof WebView) return (WebView)v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0; i<group.getChildCount(); i++) {
                WebView found = gallery(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }
}
