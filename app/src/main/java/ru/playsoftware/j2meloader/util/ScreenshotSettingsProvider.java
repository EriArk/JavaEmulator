package ru.playsoftware.j2meloader.util;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.BuildConfig;

/** Owns shortcut preferences in the main process; Java games run in :midlet. */
public final class ScreenshotSettingsProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        android.content.SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(getContext());
        if ("appearance".equals(method)) {
            Bundle result = new Bundle();
            result.putString("accent", preferences.getString("pref_accent_hex", ""));
            result.putString("interfaceLayout", ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(getContext()));
            result.putString("palette", preferences.getString("pref_palette", "classic"));
            result.putInt("nightMode", androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode());
            return result;
        }
        String key = arg == null ? Screenshots.BUTTON_PREFERENCE : arg;
        if (!Screenshots.BUTTON_PREFERENCE.equals(key) && !GameShortcuts.DISPLAY_PREFERENCE.equals(key))
            throw new IllegalArgumentException("Unknown shortcut");
        if ("set".equals(method)) {
            if (extras == null || !extras.containsKey("visible")) throw new IllegalArgumentException("Missing value");
            if (!preferences.edit().putBoolean(key, extras.getBoolean("visible")).commit())
                throw new IllegalStateException("Could not save shortcut preference");
        } else if (!"get".equals(method)) throw new IllegalArgumentException("Unknown operation");
        Bundle result = new Bundle();
        result.putBoolean("visible", preferences.getBoolean(key, !BuildConfig.HANDHELD_MODE));
        return result;
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) { throw new UnsupportedOperationException(); }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
