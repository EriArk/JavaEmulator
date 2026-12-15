// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.service.notification.StatusBarNotification;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.security.MessageDigest;
import static org.junit.Assert.*;

public class UpdateNotificationTest {
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private StatusBarNotification active() {
        for (StatusBarNotification n : app.getSystemService(NotificationManager.class).getActiveNotifications())
            if (n.getId() == UpdateNotification.ID) return n;
        return null;
    }

    @Test public void onlyCompatibleNewBuildNotifiesOnce() throws Exception {
        org.junit.Assume.assumeTrue(UpdateNotification.allowed(app) && active() == null);
        boolean tester = app.getPackageName().endsWith(".dingoocheck.debug");
        PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        StringBuilder cert = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(info.signingInfo.getApkContentsSigners()[0].toByteArray()))
            cert.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        String abi = (android.os.Process.is64Bit() ? android.os.Build.SUPPORTED_64_BIT_ABIS : android.os.Build.SUPPORTED_32_BIT_ABIS)[0];
        JSONObject offer = new JSONObject().put("package", app.getPackageName()).put("abi", abi)
                .put("version", "1.0 QA").put("versionCode", info.getLongVersionCode()).put("minSdk", 29)
                .put("channel", tester ? "tester" : "public").put("certificate", cert.toString());
        JSONObject catalogue = new JSONObject().put("updates", new JSONArray().put(offer));
        SharedPreferences prefs = app.getSharedPreferences("notification-test", Context.MODE_PRIVATE);
        prefs.edit().clear().putBoolean("dailyCatalogue", true).apply();
        try {
            UpdateNotification.check(app, prefs, tester, catalogue);
            assertNull(active());
            offer.put("versionCode", info.getLongVersionCode() + 1);
            for (String field : new String[]{"package", "channel", "abi", "certificate"}) {
                String previous = offer.getString(field);
                offer.put(field, "incompatible");
                assertFalse(ArchiveUpdates.available(app, offer, tester, info.getLongVersionCode()));
                offer.put(field, previous);
            }
            prefs.edit().putBoolean("dailyCatalogue", false).apply();
            UpdateNotification.check(app, prefs, tester, catalogue);
            assertNull(active());
            prefs.edit().putBoolean("dailyCatalogue", true).apply();
            UpdateNotification.check(app, prefs, tester, catalogue);
            for (int i = 0; i < 30 && active() == null; i++) Thread.sleep(100);
            assertNotNull(active());
            assertNotNull(active().getNotification().contentIntent);
            // Optional interactive verification on the maintainer emulator.
            if ("true".equals(InstrumentationRegistry.getArguments().getString("tapUpdateNotification"))) {
                android.app.Instrumentation runner = InstrumentationRegistry.getInstrumentation();
                android.app.Instrumentation.ActivityMonitor monitor =
                        runner.addMonitor(ArchiveActivity.class.getName(), null, false);
                try {
                    android.app.Activity opened = runner.waitForMonitorWithTimeout(monitor, 45000);
                    assertNotNull(opened);
                    assertEquals(ArchiveActivity.UPDATES, opened.getIntent().getStringExtra("page"));
                    runner.waitForIdleSync();
                    runner.runOnMainSync(opened::finish);
                } finally { runner.removeMonitor(monitor); }
            }
            UpdateNotification.cancel(app);
            for (int i = 0; i < 30 && active() != null; i++) Thread.sleep(100);
            UpdateNotification.check(app, prefs, tester, catalogue);
            Thread.sleep(300);
            assertNull(active());
        } finally {
            UpdateNotification.cancel(app);
            prefs.edit().clear().apply();
        }
    }
}
