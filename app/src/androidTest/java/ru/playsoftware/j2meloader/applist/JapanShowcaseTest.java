// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.FileOutputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

public class JapanShowcaseTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();
    private final Context app = runner.getTargetContext();

    // Capture selected route stops without advancing the owner's journal.
    @Test public void japanShowcase() throws Exception {
        org.junit.Assume.assumeTrue(app.getPackageName().endsWith(".dingoocheck.debug")
                && InstrumentationRegistry.getArguments().getString("japanProof") != null);
        SharedPreferences journal = app.getSharedPreferences("museum-tours", Context.MODE_PRIVATE);
        SharedPreferences.Editor restore = journal.edit();
        java.util.Set<String> restoreKeys = new java.util.HashSet<>();
        GuidedTours catalogue = new GuidedTours(app);
        String samples = InstrumentationRegistry.getArguments().getString("samples",
                "07-00,07-01,07-02,07-03,07-04,07-05,07-06");
        try {
            for (String stop : samples.split(",")) {
                String route = "tour-" + stop.substring(0, 2);
                String last = "last-" + route;
                if (!restoreKeys.contains(last)) {
                    restore.putString(last, journal.getString(last, null));
                    restoreKeys.add(last);
                }
                int step = Integer.parseInt(stop.substring(3));
                org.json.JSONArray stops = catalogue.tours.get(route).getJSONArray("stops");
                Intent intent = ArchiveActivity.intent(app, "tour").putExtra("routeId", route)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (step > 0) {
                    assertEquals(stop, stops.getJSONObject(step - 1).getString("id"));
                    if (!journal.contains(stop)) restore.remove(stop);
                    else restore.putBoolean(stop, journal.getBoolean(stop, false));
                    intent.putExtra("stopId", stop);
                }
                ArchiveActivity host = (ArchiveActivity) runner.startActivitySync(intent);
                try {
                    WebView web = gallery(host.getWindow().getDecorView());
                    assertNotNull(web);
                    String ready = "document.body.classList.contains('itinerary') && "
                            + (step == 0 ? "document.querySelectorAll('#stops a').length===" + stops.length()
                            : "document.querySelector('.skyline') && document.querySelectorAll('.showcase a').length==="
                                    + stops.getJSONObject(step - 1).getJSONArray("exhibits").length())
                            + " && [...document.images].every(i=>i.complete && i.naturalWidth>0)"
                            + " && document.documentElement.scrollWidth<=innerWidth+1";
                    ArrayBlockingQueue<String> result = new ArrayBlockingQueue<>(1);
                    long until = SystemClock.uptimeMillis()+8000;
                    boolean done;
                    do {
                        runner.runOnMainSync(() -> web.evaluateJavascript(ready, result::offer));
                        done = "true".equals(result.poll(2,TimeUnit.SECONDS));
                        if (!done) SystemClock.sleep(100);
                    } while (!done && SystemClock.uptimeMillis() < until);
                    assertTrue(stop, done);
                    Bitmap shot = rendered(web);
                    try (FileOutputStream out = app.openFileOutput("tour-" + stop + ".png", Context.MODE_PRIVATE)) {
                        assertTrue(shot.compress(Bitmap.CompressFormat.PNG, 100, out));
                    } finally { shot.recycle(); }
                } finally { runner.runOnMainSync(host::finish); runner.waitForIdleSync(); }
            }
        } finally { assertTrue(restore.commit()); }
    }

    // On a cold process the DOM may be ready while Android still displays
    // the window background. Wait for an actual illustrated frame.
    private Bitmap rendered(WebView web) throws Exception {
        ArrayBlockingQueue<Boolean> drawn = new ArrayBlockingQueue<>(1);
        runner.runOnMainSync(() -> web.postVisualStateCallback(0, new WebView.VisualStateCallback() {
            @Override public void onComplete(long request) { drawn.offer(true); }
        }));
        assertEquals(Boolean.TRUE, drawn.poll(8, TimeUnit.SECONDS));
        long until = SystemClock.uptimeMillis() + 6000;
        do {
            runner.waitForIdleSync();
            SystemClock.sleep(120);
            Bitmap shot = runner.getUiAutomation().takeScreenshot();
            if (shot == null) continue;
            java.util.Set<Integer> colors = new java.util.HashSet<>();
            for (int y = shot.getHeight()/8; y < shot.getHeight()*3/4; y += 7)
                for (int x = shot.getWidth()/8; x < shot.getWidth()*7/8; x += 7)
                    colors.add(shot.getPixel(x, y) & 0xf0f0f0);
            if (colors.size() > 48) return shot;
            shot.recycle();
        } while (SystemClock.uptimeMillis() < until);
        throw new AssertionError("Tour illustration missing from capture");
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
