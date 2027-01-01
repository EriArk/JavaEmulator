// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

final class ArchiveUpdates {
    private ArchiveUpdates() {}

    enum Check {
        PUBLIC("lastCatalogueCheck"), TESTER("lastTesterCheck"), NEEDS_ADDRESS(null), OTHER_EDITION(null);

        final String timeKey;
        Check(String timeKey) { this.timeKey = timeKey; }

        boolean observes(String key) { return timeKey != null && timeKey.equals(key); }
    }

    static boolean testerBuild(Context context) {
        return context.getPackageName().endsWith(".dingoocheck.debug");
    }

    static boolean validAddress(String address) {
        try {
            URI url = URI.create(address);
            return "https".equals(url.getScheme()) && url.getHost() != null && url.getUserInfo() == null;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    // Delivered only in the separately packaged tester. Manual configuration
    // remains available. Even an explicitly cleared address is a user choice.
    static void configureTester(Context context, SharedPreferences prefs) {
        if (!testerBuild(context) || prefs.contains("testerFeedUrl")) return;
        try (InputStream in = context.getAssets().open("tester-feed.txt")) {
            String address = new String(SignedCatalogue.read(in, 2048), StandardCharsets.UTF_8).trim();
            applyDefaultAddress(prefs, address);
        } catch (IOException absent) {
            // Local test builds have no private asset and ask on first check.
        }
    }

    static synchronized void applyDefaultAddress(SharedPreferences prefs, String address) {
        if (!prefs.contains("testerFeedUrl") && validAddress(address)) saveTesterAddress(prefs, address);
    }

    // The Archive itself always refreshes the public catalogue. Only the App updates
    // page can request the separate tester feed, and only from a tester installation.
    static Check checkFor(boolean updatesPage, boolean testerBuild, boolean testerSelected, String endpoint) {
        if (!updatesPage) return Check.PUBLIC;
        if (testerBuild != testerSelected) return Check.OTHER_EDITION;
        if (!testerBuild) return Check.PUBLIC;
        return endpoint.trim().isEmpty() ? Check.NEEDS_ADDRESS : Check.TESTER;
    }

    // The job and the activity can finish in either order, including after rotation.
    // Keep the signed revision floor, but never show a previous address as checked.
    static synchronized boolean saveTesterAddress(SharedPreferences prefs, String address) {
        if (address.equals(prefs.getString("testerFeedUrl", ""))) return false;
        prefs.edit().putString("testerFeedUrl", address).remove(Check.TESTER.timeKey).apply();
        return true;
    }

    static synchronized void recordPublicCheck(SharedPreferences prefs) {
        prefs.edit().putLong(Check.PUBLIC.timeKey, System.currentTimeMillis()).apply();
    }

    static synchronized boolean recordTesterCheck(SharedPreferences prefs, String address) {
        if (address.isEmpty() || !address.equals(prefs.getString("testerFeedUrl", ""))) return false;
        prefs.edit().putLong(Check.TESTER.timeKey, System.currentTimeMillis()).apply();
        return true;
    }

    static boolean available(Context context, JSONObject update, boolean tester, long installed)
            throws PackageManager.NameNotFoundException {
        return (tester ? "tester" : "public").equals(update.optString("channel"))
                && update.optLong("versionCode") > installed && matches(context, update);
    }

    static boolean matches(Context context, JSONObject update) throws PackageManager.NameNotFoundException {
        if (!(testerBuild(context) ? "tester" : "public").equals(update.optString("channel"))) return false;
        PackageInfo current = context.getPackageManager().getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        String[] abis = Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        return current.packageName.equals(update.optString("package"))
                && signedBy(current, update.optString("certificate"))
                && Build.VERSION.SDK_INT >= update.optInt("minSdk", Integer.MAX_VALUE)
                && java.util.Arrays.asList(abis).contains(update.optString("abi"));
    }

    private static boolean signedBy(PackageInfo info, String expected) {
        if (info.signingInfo == null || info.signingInfo.hasMultipleSigners()) return false;
        android.content.pm.Signature[] signers = info.signingInfo.getApkContentsSigners();
        if (signers == null || signers.length != 1) return false;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray());
            StringBuilder out = new StringBuilder(64);
            for (byte b : hash) out.append(String.format(Locale.ROOT, "%02x", b));
            return expected.equals(out.toString());
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    static Intent installer(Context context, JSONObject update, File file) throws IOException, PackageManager.NameNotFoundException {
        PackageManager pm = context.getPackageManager();
        PackageInfo current = pm.getPackageInfo(context.getPackageName(), 0);
        if (!matches(context, update) || update.optLong("versionCode") <= current.getLongVersionCode())
            throw new IOException("This update is incompatible with the installed edition");
        if (file.length() != update.optLong("size") || !SourceIdentity.sha256(file).equals(update.optString("sha256"))) {
            java.nio.file.Files.deleteIfExists(file.toPath());
            throw new IOException(context.getString(ru.playsoftware.j2meloader.R.string.archive_download_again));
        }
        PackageInfo candidate = pm.getPackageArchiveInfo(file.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (candidate == null || !current.packageName.equals(candidate.packageName)
                || !signedBy(candidate, update.optString("certificate"))
                || candidate.getLongVersionCode() != update.optLong("versionCode")
                || candidate.applicationInfo == null || candidate.applicationInfo.minSdkVersion > Build.VERSION.SDK_INT)
            throw new IOException("Invalid APK package, version or signer");
        Set<String> abis = new HashSet<>();
        try (ZipFile zip = new ZipFile(file)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.startsWith("lib/") && name.endsWith(".so")) {
                    String[] parts = name.split("/");
                    if (parts.length == 3) abis.add(parts[1]);
                }
            }
        }
        if (!abis.contains(update.optString("abi"))) throw new IOException("APK lacks the selected CPU architecture");
        android.net.Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".archiveUpdates", file);
        return new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}
