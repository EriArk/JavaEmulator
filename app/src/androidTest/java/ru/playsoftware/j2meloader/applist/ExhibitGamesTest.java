// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

/** Navigate a real bundled exhibit without downloading or launching anything. */
public class ExhibitGamesTest {
    private static WebView gallery(View view) {
        if (view instanceof WebView) return (WebView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i=0;i<group.getChildCount();i++) {
                WebView child = gallery(group.getChildAt(i));
                if (child != null) return child;
            }
        }
        return null;
    }

    private static void await(Instrumentation i, WebView page, String expression) throws Exception {
        ArrayBlockingQueue<String> result = new ArrayBlockingQueue<>(1);
        long until = SystemClock.uptimeMillis()+8000;
        do {
            i.runOnMainSync(() -> page.evaluateJavascript(expression, result::offer));
            if ("true".equals(result.poll(2,TimeUnit.SECONDS))) return;
            SystemClock.sleep(75);
        } while (SystemClock.uptimeMillis()<until);
        fail(expression);
    }

    @Test public void javaGamesTabKeepsSeparateFocusAcrossLanguages() throws Exception {
        Instrumentation i = InstrumentationRegistry.getInstrumentation();
        android.content.Context app = i.getTargetContext();
        org.junit.Assume.assumeTrue("modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(app)));
        PlatformHistoryActivity host = (PlatformHistoryActivity)i.startActivitySync(
                new Intent(app,PlatformHistoryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("shelf",1).putExtra("fullExhibit",true));
        try {
            WebView[] view = new WebView[1];
            i.runOnMainSync(() -> view[0] = gallery(host.getWindow().getDecorView()));
            WebView page = view[0];
            assertNotNull(page);
            await(i,page,"!!document.getElementById('games')");
            i.runOnMainSync(() -> page.evaluateJavascript("byId('games').click()",null));
            await(i,page,"!byId('gamesPane').hidden && [...document.querySelectorAll('.gameRow strong')]"
                    + ".some(e=>e.textContent.includes('Sudoku'))");
            await(i,page,"(museumKey('up'),museumKey('right'),document.activeElement.id.startsWith('action-item-'))");
            for (String tag : new String[]{"en","ru","de","es","fr","pt-BR","ja","zh-CN"}) {
                android.content.res.Configuration config = new android.content.res.Configuration(app.getResources().getConfiguration());
                config.setLocale(java.util.Locale.forLanguageTag(tag));
                android.content.Context localized = app.createConfigurationContext(config);
                for (int label : new int[]{ru.playsoftware.j2meloader.R.string.inline_get,
                        ru.playsoftware.j2meloader.R.string.archive_engine_unavailable}) {
                    String title = org.json.JSONObject.quote(localized.getString(label));
                    await(i,page,"(()=>{const a=document.activeElement;a.textContent="+title+";"
                            + "return a.scrollWidth<=a.clientWidth+1 && document.body.scrollWidth<=innerWidth+1})()");
                }
            }
            await(i,page,"(museumKey('left'),document.activeElement.id.startsWith('item-'))");
        } finally { i.runOnMainSync(host::finish); }
    }
}
