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

    @Test public void changingAddressInvalidatesOnlyItsOwnCheckAndIgnoresLateResults() {
        SharedPreferences prefs = app.getSharedPreferences("tester-address-test", Context.MODE_PRIVATE);
        String first = "https://example.org/first";
        String second = "https://example.org/second";
        prefs.edit().clear().putLong("lastCatalogueCheck", 123L).putBoolean("dailyCatalogue", true).apply();
        try {
            assertTrue(ArchiveUpdates.saveTesterAddress(prefs, first));
            assertTrue(ArchiveUpdates.recordTesterCheck(prefs, first));
            assertFalse(ArchiveUpdates.saveTesterAddress(prefs, first));
            assertTrue(prefs.getLong("lastTesterCheck", 0) > 0);
            assertTrue(ArchiveUpdates.saveTesterAddress(prefs, second));
            assertFalse(ArchiveUpdates.recordTesterCheck(prefs, first));
            assertFalse(prefs.contains("lastTesterCheck"));
            assertTrue(ArchiveUpdates.recordTesterCheck(prefs, second));
            assertTrue(ArchiveUpdates.saveTesterAddress(prefs, ""));
            assertFalse(ArchiveUpdates.recordTesterCheck(prefs, second));
            assertFalse(ArchiveUpdates.recordTesterCheck(prefs, ""));
            assertFalse(prefs.contains("lastTesterCheck"));
            assertEquals(123L, prefs.getLong("lastCatalogueCheck", 0));
            assertTrue(prefs.getBoolean("dailyCatalogue", false));
        } finally { prefs.edit().clear().apply(); }
    }

    @Test public void bundledTesterAddressIsOnlyAnInitialDefault() {
        SharedPreferences prefs = app.getSharedPreferences("tester-default-test", Context.MODE_PRIVATE);
        String suggested = "https://example.org/testing";
        prefs.edit().clear().putLong("lastCatalogueCheck", 123L).apply();
        try {
            for (String invalid : new String[]{"", "http://example.org", "https://", "https://a@b.test",
                    "https://example.org/x\nhttps://example.org/y"}) {
                ArchiveUpdates.applyDefaultAddress(prefs, invalid);
                assertFalse(prefs.contains("testerFeedUrl"));
            }
            ArchiveUpdates.applyDefaultAddress(prefs, suggested);
            assertEquals(suggested, prefs.getString("testerFeedUrl", ""));
            assertFalse(prefs.contains("lastTesterCheck"));
            assertFalse(prefs.contains("dailyCatalogue"));
            assertTrue(ArchiveUpdates.recordTesterCheck(prefs, suggested));
            ArchiveUpdates.applyDefaultAddress(prefs, "https://example.org/other");
            assertEquals(suggested, prefs.getString("testerFeedUrl", ""));
            assertTrue(prefs.contains("lastTesterCheck"));
            assertTrue(ArchiveUpdates.saveTesterAddress(prefs, "https://example.org/custom"));
            ArchiveUpdates.applyDefaultAddress(prefs, suggested);
            assertEquals("https://example.org/custom", prefs.getString("testerFeedUrl", ""));
            assertTrue(ArchiveUpdates.saveTesterAddress(prefs, ""));
            ArchiveUpdates.applyDefaultAddress(prefs, suggested);
            assertEquals("", prefs.getString("testerFeedUrl", null));
            assertEquals(123L, prefs.getLong("lastCatalogueCheck", 0));
        } finally { prefs.edit().clear().apply(); }
    }

    @Test public void onlyAnEquippedTesterCanConfigureTheDefault() throws Exception {
        SharedPreferences prefs = app.getSharedPreferences("tester-asset-test", Context.MODE_PRIVATE);
        boolean equipped = java.util.Arrays.asList(app.getAssets().list("")).contains("tester-feed.txt");
        if (!ArchiveUpdates.testerBuild(app)) assertFalse(equipped);
        prefs.edit().clear().apply();
        try {
            ArchiveUpdates.configureTester(app, prefs);
            assertEquals(equipped, ArchiveUpdates.validAddress(prefs.getString("testerFeedUrl", "")));
            assertFalse(prefs.contains("lastTesterCheck"));
            assertFalse(prefs.contains("dailyCatalogue"));
            prefs.edit().putString("testerFeedUrl", "").apply();
            ArchiveUpdates.configureTester(app, prefs);
            assertTrue(prefs.getString("testerFeedUrl", "missing").isEmpty());
        } finally { prefs.edit().clear().apply(); }
    }

    private JSONObject installedOffer() throws Exception {
        boolean tester = app.getPackageName().endsWith(".dingoocheck.debug");
        PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        StringBuilder cert = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(info.signingInfo.getApkContentsSigners()[0].toByteArray()))
            cert.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        String abi = (android.os.Process.is64Bit() ? android.os.Build.SUPPORTED_64_BIT_ABIS : android.os.Build.SUPPORTED_32_BIT_ABIS)[0];
        return new JSONObject().put("package", app.getPackageName()).put("abi", abi)
                .put("version", "1.0 QA").put("versionCode", info.getLongVersionCode()).put("minSdk", 29)
                .put("channel", tester ? "tester" : "public").put("certificate", cert.toString());
    }

    @Test public void matchingSignerPackageAndAbiCannotOverrideTheInstalledChannel() throws Exception {
        JSONObject offer = installedOffer();
        boolean tester = ArchiveUpdates.testerBuild(app);
        long installed = offer.getLong("versionCode");
        offer.put("versionCode", installed + 1);
        assertTrue(ArchiveUpdates.available(app, offer, tester, installed));
        offer.put("channel", tester ? "public" : "tester");
        assertFalse(ArchiveUpdates.matches(app, offer));
        assertFalse(ArchiveUpdates.available(app, offer, !tester, installed));
    }

    @Test public void onlyCompatibleNewBuildNotifiesOnce() throws Exception {
        org.junit.Assume.assumeTrue(UpdateNotification.allowed(app) && active() == null);
        boolean tester = ArchiveUpdates.testerBuild(app);
        PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
        JSONObject offer = installedOffer();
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
