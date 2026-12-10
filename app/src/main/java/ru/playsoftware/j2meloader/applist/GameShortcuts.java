// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;
import android.util.Base64;

import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;

/** Pinned intents carry a catalogue lookup key. Only a freshly resolved installed card can launch. */
public final class GameShortcuts {
    public static final String EXTRA = "gameShortcut";
    private static final Pattern ID = Pattern.compile("game-([ed])([1-9][0-9]{0,3})-[A-Za-z0-9_-]{43}");
    private GameShortcuts() {}

    public static boolean requested(Context c, Intent i) {
        return i != null && (c.getPackageName() + ".PLAY_PINNED").equals(i.getAction());
    }

    static String id(Context c, AppItem item, int shelf) {
        boolean external = item instanceof ExternalLibrary.Item;
        String edition = "";
        if (!external) {
            edition = item.getSourceHash();
            if (edition == null || edition.isEmpty()) edition = "row:" + item.getId();
        }
        String scope = (external ? "e" : "d") + shelf;
        String identity = c.getPackageName() + "\0" + scope + "\0" + item.getPath() + "\0" + edition;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return "game-" + scope + "-" + Base64.encodeToString(digest, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    static int shelf(String key) {
        if (key == null) return 0;
        Matcher m = ID.matcher(key);
        return m.matches() ? Integer.parseInt(m.group(2)) : 0;
    }

    static boolean launchable(Context c, AppItem item, int shelf) {
        if (!LibraryNavigation.available(shelf) || !LibraryQuery.countsAsGame(shelf, item)) return false;
        if (item instanceof ExternalLibrary.Item) return true;
        File dir = new File(item.getPathExt());
        return "ready".equals(item.getPreparationState()) && dir.isDirectory()
                && (!AdditionalGames.isManaged(dir) || AdditionalGames.get(c) != null);
    }

    static AppItem find(Context c, String key, List<AppItem> cards) {
        int shelf = shelf(key);
        if (shelf == 0 || !LibraryNavigation.available(shelf)) return null;
        for (AppItem item : cards) {
            if (key.equals(id(c, item, shelf)) && LibraryQuery.platform(item) == shelf && launchable(c, item, shelf))
                return item;
        }
        return null;
    }

    static ShortcutInfoCompat info(Context c, AppItem item) {
        String id = id(c, item, LibraryQuery.platform(item));
        Intent play = new Intent(c, MainActivity.class).setAction(c.getPackageName() + ".PLAY_PINNED")
                .putExtra(EXTRA, id);
        IconCompat icon = IconCompat.createWithResource(c, R.mipmap.ic_launcher);
        String path = item.getImagePathExt();
        if (path != null) {
            int size = Math.max(1, c.getSystemService(ActivityManager.class).getLauncherLargeIconSize());
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, opts);
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 2 * size) opts.inSampleSize *= 2;
            opts.inJustDecodeBounds = false;
            Bitmap bitmap = BitmapFactory.decodeFile(path, opts);
            if (bitmap != null) icon = IconCompat.createWithBitmap(ThumbnailUtils.extractThumbnail(bitmap, size, size));
        }
        return new ShortcutInfoCompat.Builder(c, id).setIntent(play).setShortLabel(item.getTitle()).setIcon(icon).build();
    }

    static void refresh(Context c, AppItem item) {
        String key = id(c, item, LibraryQuery.platform(item));
        for (ShortcutInfo pin : c.getSystemService(ShortcutManager.class).getPinnedShortcuts()) {
            if (key.equals(pin.getId())) {
                ShortcutManagerCompat.updateShortcuts(c, Collections.singletonList(info(c, item)));
                return;
            }
        }
    }

    static void deleted(Context c, String key) {
        c.getSystemService(ShortcutManager.class).disableShortcuts(Collections.singletonList(key),
                c.getString(R.string.err_missing_app, ""));
    }

    static void restore(Context c, List<AppItem> items) {
        ShortcutManager manager = c.getSystemService(ShortcutManager.class);
        for (ShortcutInfo pin : manager.getPinnedShortcuts()) {
            if (pin.isEnabled() || shelf(pin.getId()) == 0) continue;
            AppItem item = find(c, pin.getId(), items);
            if (item != null) {
                manager.enableShortcuts(Collections.singletonList(pin.getId()));
                ShortcutManagerCompat.updateShortcuts(c, Collections.singletonList(info(c, item)));
            }
        }
    }
}
