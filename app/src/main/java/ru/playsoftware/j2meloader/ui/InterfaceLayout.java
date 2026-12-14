// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import androidx.preference.PreferenceManager;

public final class InterfaceLayout {
    public static final String KEY = "pref_interface_layout";
    private InterfaceLayout() {}

    public static String selected(Context context) {
        // Engine processes receive the main process choice with the palette.
        String engine = ru.playsoftware.j2meloader.util.AppearanceContext.engineLayout();
        if (engine != null) return engine;
        return PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, "classic");
    }

    public static void initialize(Context context, SharedPreferences prefs) {
        if (prefs.contains(KEY)) return;
        boolean fresh = false;
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            fresh = info.firstInstallTime == info.lastUpdateTime;
        } catch (PackageManager.NameNotFoundException ignored) { }
        SharedPreferences.Editor editor = prefs.edit().putString(KEY, fresh ? "modern" : "classic");
        // Leave legacy defaults and restored appearance choices intact.
        if (fresh && !prefs.contains(AppPalette.PREFERENCE) && !prefs.contains(MenuBackdrop.KEY)
                && !prefs.contains(MenuBackdrop.INTENSITY) && !prefs.contains("pref_accent_hex")) {
            editor.putString(AppPalette.PREFERENCE, "amoled")
                    .putString(MenuBackdrop.KEY, "rain")
                    .putInt(MenuBackdrop.INTENSITY, 18);
        }
        editor.apply();
    }
}
