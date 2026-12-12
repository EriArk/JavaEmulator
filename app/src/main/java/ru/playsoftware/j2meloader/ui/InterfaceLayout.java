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
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String value = prefs.getString(KEY, null);
        if (value != null) return value;
        String initial = "classic";
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (info.firstInstallTime == info.lastUpdateTime) initial = "modern";
        } catch (PackageManager.NameNotFoundException ignored) { }
        prefs.edit().putString(KEY, initial).apply();
        return initial;
    }
}
