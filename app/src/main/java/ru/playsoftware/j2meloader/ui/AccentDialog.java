// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.app.Activity;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.R;

public final class AccentDialog {
    private AccentDialog() {}

    public static void show(Activity activity) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        boolean modern = ModernPopup.forContext(activity) != null;
        int initial = modern ? AppPalette.modernAccent(activity) : AppPalette.color(activity, R.color.accent);
        int reset = AppPalette.defaultAccent(activity, modern) & 0xffffff;
        ColorChooser.show(activity, activity.getString(R.string.appearance_accent), initial, reset, color -> {
            if (color == reset) prefs.edit().remove("pref_accent_hex").apply();
            else prefs.edit().putString("pref_accent_hex", String.format(java.util.Locale.ROOT, "#%06X", color)).apply();
            activity.recreate();
        });
    }
}
