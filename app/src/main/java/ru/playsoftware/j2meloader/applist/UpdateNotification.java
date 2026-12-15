// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;

/** Only the scheduled check posts. Opening the notification never starts a download. */
final class UpdateNotification {
    static final String CHANNEL = "app_updates";
    static final int ID = 0x415055;
    private static final String LAST = "lastNotifiedBuild";
    private UpdateNotification() {}

    static boolean allowed(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled()
                && (channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE)
                && (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED);
    }

    static void cancel(Context context) {
        context.getSystemService(NotificationManager.class).cancel(ID);
    }

    static void check(Context context, SharedPreferences prefs, boolean tester, JSONObject catalogue) {
        if (!"fdroid".equals(BuildConfig.FLAVOR) || !prefs.getBoolean("dailyCatalogue", false)
                || tester != prefs.getBoolean("testerUpdates", context.getPackageName().endsWith(".dingoocheck.debug")))
            return;
        try {
            long installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
            JSONArray offers = catalogue.optJSONArray("updates");
            JSONObject latest = null;
            for (int i = 0; offers != null && i < offers.length(); i++) {
                JSONObject offer = offers.optJSONObject(i);
                if (offer != null && ArchiveUpdates.available(context, offer, tester, installed)
                        && (latest == null || offer.optLong("versionCode") > latest.optLong("versionCode")))
                    latest = offer;
            }
            if (latest == null) {
                cancel(context);
                return;
            }
            long code = latest.optLong("versionCode");
            if (code <= prefs.getLong(LAST, 0) || !allowed(context)) return;
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, context.getString(R.string.archive_updates),
                    NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(context, ID,
                    ArchiveActivity.intent(context, ArchiveActivity.UPDATES),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_modern_update)
                    .setContentTitle(context.getString(R.string.archive_update_available, latest.optString("version")))
                    .setContentText(context.getString(R.string.archive_update_review))
                    .setContentIntent(open).setAutoCancel(true).build();
            manager.notify(ID, notification);
            prefs.edit().putLong(LAST, code).apply();
        } catch (PackageManager.NameNotFoundException | SecurityException e) {
            Log.w("Archive", "Could not show app update notification", e);
        }
    }
}
