// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.KeyEvent;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.OutputStream;
import java.util.Map;
import org.junit.Test;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.settings.SettingsFragment;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.InterfaceLayout;
import ru.playsoftware.j2meloader.ui.MenuBackdrop;
import static org.junit.Assert.*;

public class ThemePreviewTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();
    private final Context app = runner.getTargetContext();

    private void capture(String name) throws Exception {
        runner.waitForIdleSync();
        SystemClock.sleep(650);
        Bitmap image = runner.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        try (OutputStream out = app.openFileOutput("theme-" + name + ".png", Context.MODE_PRIVATE)) {
            assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally {
            image.recycle();
        }
    }

    private SettingsFragment settings(SettingsActivity activity) {
        return (SettingsFragment) activity.getSupportFragmentManager().findFragmentById(R.id.settings_content);
    }

    @Test public void captureThemesOnRequest() throws Exception {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().containsKey("themeProof"));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
        Map<String, ?> initial = prefs.getAll();
        int mode = AppCompatDelegate.getDefaultNightMode();
        try {
            for (String style : new String[]{"lavender", "porcelain", "midnight", "classic"}) {
                boolean classic = style.equals("classic");
                boolean light = style.equals("porcelain");
                runner.runOnMainSync(() -> {
                    prefs.edit().putString(InterfaceLayout.KEY, classic ? "classic" : "modern")
                            .putString(AppPalette.PREFERENCE, style).remove("pref_accent_hex")
                            .putString("pref_theme", light ? "light" : "dark").commit();
                    AppCompatDelegate.setDefaultNightMode(light ? AppCompatDelegate.MODE_NIGHT_NO :
                            AppCompatDelegate.MODE_NIGHT_YES);
                });
                try (ActivityScenario<ArchiveActivity> archive = ActivityScenario.launch(
                        ArchiveActivity.intent(app, ArchiveActivity.ARCHIVE))) {
                    archive.onActivity(a -> {
                        assertEquals(style, AppPalette.selected(a));
                        assertEquals(classic ? "classic" : "modern", InterfaceLayout.selected(a));
                    });
                    capture(style);
                }
                if (style.equals("lavender")) {
                    try (ActivityScenario<SettingsActivity> page = ActivityScenario.launch(SettingsActivity.class)) {
                        page.onActivity(a -> settings(a).findPreference("appearance").performClick());
                        runner.waitForIdleSync();
                        SystemClock.sleep(400);
                        page.onActivity(a -> settings(a).findPreference(MenuBackdrop.KEY).performClick());
                        capture("patterns");
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
                        runner.waitForIdleSync();
                        page.onActivity(a -> settings(a).findPreference(AppPalette.PREFERENCE).performClick());
                        capture("picker");
                        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
                        runner.waitForIdleSync();
                        assertEquals(style, AppPalette.selected(app));
                        for (String layout : new String[]{"classic", "modern"}) {
                            page.onActivity(a -> {
                                ListPreference choice = settings(a).findPreference(InterfaceLayout.KEY);
                                assertTrue(choice.callChangeListener(layout));
                                choice.setValue(layout);
                            });
                            runner.waitForIdleSync();
                            SystemClock.sleep(450);
                            page.onActivity(a -> {
                                assertEquals(layout, InterfaceLayout.selected(a));
                                assertEquals("modern".equals(layout),
                                        settings(a).findPreference(MenuBackdrop.KEY).isVisible());
                                assertEquals(style, AppPalette.selected(a));
                            });
                        }
                        assertEquals(initial.get(MenuBackdrop.KEY), prefs.getAll().get(MenuBackdrop.KEY));
                    }
                }
            }
        } finally {
            runner.runOnMainSync(() -> {
                SharedPreferences.Editor edit = prefs.edit();
                for (String key : new String[]{InterfaceLayout.KEY, AppPalette.PREFERENCE, "pref_theme",
                        "pref_accent_hex", MenuBackdrop.KEY}) edit.putString(key, (String) initial.get(key));
                edit.commit();
                AppCompatDelegate.setDefaultNightMode(mode);
            });
        }
    }
}
