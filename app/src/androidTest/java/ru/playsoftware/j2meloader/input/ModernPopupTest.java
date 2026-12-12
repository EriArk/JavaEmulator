// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.OutputStream;
import java.util.Map;
import org.junit.Test;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.ui.*;
import static org.junit.Assert.*;

public class ModernPopupTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();
    private final Context app = runner.getTargetContext();

    private void capture(String name) throws Exception {
        runner.waitForIdleSync();
        SystemClock.sleep(380);
        Bitmap image = runner.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        try (OutputStream out = app.openFileOutput("popup-" + name + ".png", Context.MODE_PRIVATE)) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally {
            image.recycle();
        }
    }

    private void awaitHost(ActivityScenario<SettingsActivity> page) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        SettingsActivity[] previous = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            runner.waitForIdleSync();
            SettingsActivity[] current = {null};
            page.onActivity(a -> {
                if (a.hasWindowFocus() && !a.isChangingConfigurations()) current[0] = a;
            });
            if (current[0] != null && previous[0] == current[0]) return;
            previous[0] = current[0];
            SystemClock.sleep(350);
        }
        fail("Settings window did not receive focus");
    }

    @Test public void captureSharedPagesOnRequest() throws Exception {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().containsKey("popupProof"));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
        Map<String, ?> initial = prefs.getAll();
        int mode = AppCompatDelegate.getDefaultNightMode();
        try {
            for (String style : new String[]{"lavender", "midnight", "porcelain", "classic"}) {
                boolean classic = style.equals("classic");
                boolean light = style.equals("porcelain");
                String layout = classic ? "classic" : "modern";
                runner.runOnMainSync(() -> {
                    prefs.edit().putString(InterfaceLayout.KEY, layout).putString(AppPalette.PREFERENCE, style)
                            .remove("pref_accent_hex").putString("pref_theme", light ? "light" : "dark").commit();
                    AppCompatDelegate.setDefaultNightMode(light ? AppCompatDelegate.MODE_NIGHT_NO :
                            AppCompatDelegate.MODE_NIGHT_YES);
                });
                try (ActivityScenario<SettingsActivity> page = ActivityScenario.launch(SettingsActivity.class)) {
                    // Changing the display override can recreate the Activity during startup.
                    // Only open a dialog on a host which has settled and received input focus.
                    awaitHost(page);
                    GameMenuDialog[] menu = new GameMenuDialog[1];
                    GameMenuPages[] pages = new GameMenuPages[1];
                    page.onActivity(a -> {
                        assertEquals(layout, ru.playsoftware.j2meloader.util.AppearanceContext.refresh(a)
                                .getString("interfaceLayout"));
                        assertEquals(classic, ModernPopup.forContext(a) == null);
                        GameMenuDialog m = menu[0] = new GameMenuDialog(a, "CloudSort");
                        m.useEdgePanel();
                        m.show();
                        pages[0] = new GameMenuPages(m, new GameMenuPages.Host() {
                            public void controls() {}
                            public void more() {}
                            public void exit() { fail("Unexpected exit"); }
                            public void restart() { fail("Unexpected restart"); }
                            public void keep() {}
                            public void undo() {}
                            public boolean hasPreview() { return false; }
                            public void display() {
                                m.page(m.text(R.string.game_display));
                                m.setBackAction(pages[0]::home);
                                m.choice(m.text(R.string.game_picture_size), m.labels(R.array.game_picture_sizes), 1, i -> {});
                                m.toggle(m.text(R.string.game_smoothing), true, value -> {});
                                m.opacity(90, value -> {});
                                m.previewDecisions(pages[0]::home, pages[0]::home);
                            }
                        }, null);
                        pages[0].home();
                    });
                    LocalizedMenuTest.waitForFrame(runner, menu[0].getWindow().getDecorView());
                    capture(style);
                    page.onActivity(a -> assertTrue("Menu must own input", menu[0].isShowing()
                            && menu[0].getWindow().getDecorView().hasWindowFocus()));
                    if (style.equals("lavender")) {
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_A);
                        capture("display");
                        page.onActivity(a -> assertTrue(menu[0].getCurrentFocus() instanceof android.widget.Spinner));
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
                        runner.waitForIdleSync();
                        page.onActivity(a -> {
                            assertTrue(menu[0].isShowing());
                            pages[0].confirmExit();
                        });
                        capture("exit");
                    }
                    page.onActivity(a -> menu[0].dismiss());
                    if (light) {
                        page.onActivity(a -> MenuPrompt.confirm(a, a.getString(R.string.game_restart_question),
                                a.getString(R.string.game_restart_warning), () -> fail("Unexpected confirmation")));
                        capture("prompt");
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
                        runner.waitForIdleSync();
                        page.onActivity(AccentDialog::show);
                        capture("alert");
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
                    }
                }
            }
        } finally {
            runner.runOnMainSync(() -> {
                SharedPreferences.Editor edit = prefs.edit();
                for (String key : new String[]{InterfaceLayout.KEY, AppPalette.PREFERENCE, "pref_theme",
                        "pref_accent_hex"}) edit.putString(key, (String) initial.get(key));
                edit.commit();
                AppCompatDelegate.setDefaultNightMode(mode);
            });
        }
    }
}
