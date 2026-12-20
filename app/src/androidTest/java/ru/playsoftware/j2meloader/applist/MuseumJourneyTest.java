// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

import ru.playsoftware.j2meloader.ui.InterfaceLayout;
import ru.playsoftware.j2meloader.util.AppLanguage;
import static org.junit.Assert.*;

/** Opt-in UI proof on an isolated test profile. Never advances a visitor's journal. */
public class MuseumJourneyTest {
    private final Instrumentation inst = InstrumentationRegistry.getInstrumentation();
    private final Context app = inst.getTargetContext();
    private String language;

    @Test public void tourArticleReferencesAndGame() throws Exception {
        language = InstrumentationRegistry.getArguments().getString("museumProof");
        org.junit.Assume.assumeTrue(language != null && app.getPackageName().endsWith(".dingoocheck.debug")
                && android.os.Build.HARDWARE.startsWith("ranchu"));
        assertTrue(AppLanguage.supported(language));
        String previous = AppLanguage.selected(app);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
        String old = prefs.getString(InterfaceLayout.KEY, null);
        SharedPreferences visited = app.getSharedPreferences("museum-tours", Context.MODE_PRIVATE);
        SharedPreferences exhibits = app.getSharedPreferences("museum-journal", Context.MODE_PRIVATE);
        SharedPreferences.Editor undo = visited.edit().putString("last-tour-07", visited.getString("last-tour-07", null));
        SharedPreferences.Editor journal = exhibits.edit();
        for (String id : new String[]{"07-01","07-02","07-03"}) {
            if (visited.contains(id)) undo.putBoolean(id,visited.getBoolean(id, false));
            else undo.remove(id);
        }
        for (String id : new String[]{"doja", "playdate"}) {
            if (exhibits.contains(id)) journal.putLong(id,exhibits.getLong(id,0));
            else journal.remove(id);
        }
        try {
            prefs.edit().putString(InterfaceLayout.KEY, "modern").commit();
            inst.runOnMainSync(() -> AppLanguage.select(app,language));
            inst.waitForIdleSync();
            inst.startActivitySync(ArchiveActivity.intent(app,"tour").putExtra("routeId","tour-07")
                    .putExtra("stopId","07-01").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            WebView tour = page("07-01");
            tap(tour,"next");
            tour = page("07-02");
            assertEquals("07-02", visited.getString("last-tour-07", null));
            shot("stop",tour);
            tap(tour,"device-doja");
            Activity detail = resumed("doja");
            WebView web = gallery(detail.getWindow().getDecorView());
            assertNotNull(web);
            waitFor(web, "document.querySelectorAll('#reading section').length >= 2 && "
                    + "document.getElementById('deviceImage').naturalWidth > 0");
            JSONObject doc = new JSONObject(ArchiveCatalogue.text(app,"platform-history/doja.json"));
            assertEquals(JSONObject.quote(doc.getJSONObject("copy").getJSONObject(language).getString("article")),
                    js(web,"document.getElementById('intro').textContent"));
            assertEquals(String.valueOf(doc.getJSONArray("sections").length()),
                    js(web,"document.querySelectorAll('#reading .citation').length"));
            shot("label",web);
            for (int i=0; i<40; i++) {
                if ("\"refs-0\"".equals(js(web,"document.activeElement.id"))) break;
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
                SystemClock.sleep(90);
            }
            assertEquals("\"refs-0\"",js(web,"document.activeElement.id"));
            String y = js(web,"scrollY");
            shot("chapter",web);
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_A);
            windowFocus(detail,false);
            shot("evidence",null);
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
            windowFocus(detail,true);
            assertEquals(y,js(web,"scrollY"));
            inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
            tour = page("07-02");
            assertEquals("07-02", visited.getString("last-tour-07",null));
            tap(tour,"next");
            page("07-03");
            assertEquals("07-03",visited.getString("last-tour-07",null));
            Activity last = resumed("07-03");
            inst.runOnMainSync(last::finish);
            Activity edition = inst.startActivitySync(ArchiveActivity.intent(app,"games")
                    .putExtra("edition","netpress.sudoku-j2me").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            WebView game = gallery(edition.getWindow().getDecorView());
            assertNotNull(game);
            waitFor(game,"document.getElementById('description').textContent.length>0 && "
                    + "document.getElementById('source').offsetWidth>0");
            shot("game",game);
            inst.runOnMainSync(edition::finish);
            Activity note = inst.startActivitySync(new Intent(app, PlatformHistoryActivity.class)
                    .putExtra("shelf",ArchiveCatalogue.shelf("playdate"))
                    .putExtra("fullExhibit",true).putExtra("focusNote",true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            WebView history = gallery(note.getWindow().getDecorView());
            assertNotNull(history);
            waitFor(history,"document.getElementById('note-refs')?.offsetWidth > 0 && "
                    + "document.getElementById('sources').getBoundingClientRect().top > "
                    + "document.getElementById('note-refs').getBoundingClientRect().bottom");
            js(history,"document.getElementById('note-refs').scrollIntoView({block:'center'})");
            shot("note",history);
            for (String id : new String[]{"note-refs", "sources"}) {
                tap(history,id);
                windowFocus(note,false);
                shot(id,null);
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
                windowFocus(note,true);
            }
            inst.runOnMainSync(note::finish);
        } finally {
            assertTrue(undo.commit());
            assertTrue(journal.commit());
            prefs.edit().putString(InterfaceLayout.KEY, old).commit();
            inst.runOnMainSync(() -> AppLanguage.select(app,previous));
        }
    }

    private void windowFocus(Activity host, boolean wantFocus) {
        for (int i = 0; i < 80; i++) {
            inst.waitForIdleSync();
            if (host.hasWindowFocus() == wantFocus) return;
            SystemClock.sleep(100);
        }
        fail("Window focus did not change to " + wantFocus);
    }

    private Activity resumed(String id) {
        Activity[] current = new Activity[1];
        for (int i=0;i<80;i++) {
            inst.runOnMainSync(() -> {
                for (Activity a : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                    if (!a.isFinishing() && (id.equals(a.getIntent().getStringExtra("stopId")) ||
                            ("doja".equals(id) && a instanceof PlatformHistoryActivity))) current[0] = a;
            });
            if (current[0] != null) return current[0];
            SystemClock.sleep(100);
        }
        throw new AssertionError("Did not reach " + id);
    }

    private WebView page(String id) throws Exception {
        Activity host = resumed(id);
        windowFocus(host,true);
        WebView web = gallery(host.getWindow().getDecorView());
        assertNotNull(web);
        waitFor(web,"document.querySelector('.showcase img')?.naturalWidth > 0 && document.querySelector('.copy h2')");
        return web;
    }

    private String js(WebView web,String expression) throws Exception {
        ArrayBlockingQueue<String> result = new ArrayBlockingQueue<>(1);
        inst.runOnMainSync(() -> web.evaluateJavascript(expression,result::offer));
        return result.poll(3, TimeUnit.SECONDS);
    }

    private void waitFor(WebView web,String expression) throws Exception {
        for (int i=0;i<80;i++) {
            if ("true".equals(js(web,"Boolean("+expression+")"))) return;
            SystemClock.sleep(100);
        }
        fail(expression);
    }

    private void tap(WebView web,String id) throws Exception {
        js(web,"document.getElementById('"+id+"').scrollIntoView({block:'center'})");
        SystemClock.sleep(300);
        JSONArray rect = new JSONArray(js(web,"(function(){const r=document.getElementById('"+id+"').getBoundingClientRect();"
                + "return [(r.left+r.right)*devicePixelRatio/2,(r.top+r.bottom)*devicePixelRatio/2]})()"));
        int[] pos = new int[2];
        inst.runOnMainSync(() -> web.getLocationOnScreen(pos));
        long time=SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}) {
            MotionEvent touch = MotionEvent.obtain(time,SystemClock.uptimeMillis(),action,
                    pos[0]+rect.getInt(0),pos[1]+rect.getInt(1),0);
            inst.sendPointerSync(touch);
            touch.recycle();
            SystemClock.sleep(75);
        }
    }

    private void shot(String label,WebView web) throws Exception {
        if (web != null) {
            waitFor(web,"document.documentElement.scrollWidth<=innerWidth+1");
            ArrayBlockingQueue<Boolean> done = new ArrayBlockingQueue<>(1);
            inst.runOnMainSync(() -> web.postVisualStateCallback(42,new WebView.VisualStateCallback(){
                @Override public void onComplete(long requestId) { done.offer(true); }
            }));
            assertEquals(Boolean.TRUE,done.poll(6,TimeUnit.SECONDS));
        }
        inst.waitForIdleSync();
        SystemClock.sleep(500);
        Bitmap pixels = inst.getUiAutomation().takeScreenshot();
        assertNotNull(pixels);
        File path = new File(app.getCacheDir(),"museum-"+language+"-"+label+".png");
        try (FileOutputStream output = new FileOutputStream(path)) {
            assertTrue(pixels.compress(Bitmap.CompressFormat.PNG,100,output));
        } finally { pixels.recycle(); }
    }

    private static WebView gallery(View view) {
        if (view instanceof WebView) return (WebView)view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i=0;i<group.getChildCount();i++) {
                WebView result = gallery(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }
}
