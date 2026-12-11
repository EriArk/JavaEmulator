// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import ru.playsoftware.j2meloader.BuildConfig;

/** The APK baseline is always available. Only authenticated newer revisions replace a cached feed. */
final class ArchiveFeed {
    private final AtomicFile cache;
    private final byte[] publicKey;
    final JSONObject baseline;
    ArchiveFeed(Context context) throws IOException {
        cache = new AtomicFile(new File(context.getFilesDir(), "archive-catalogue-v1.json"));
        try (InputStream key = context.getAssets().open("archive/catalogue-key.der");
             InputStream envelope = context.getAssets().open("archive/catalogue.signed.json")) {
            publicKey = SignedCatalogue.read(key, 8192);
            baseline = SignedCatalogue.verify(SignedCatalogue.read(envelope, SignedCatalogue.LIMIT), publicKey);
        }
    }

    ArchiveFeed(File file, byte[] trustedKey, byte[] authenticatedBaseline) throws IOException {
        cache = new AtomicFile(file);
        publicKey = trustedKey.clone();
        baseline = SignedCatalogue.verify(authenticatedBaseline, publicKey);
    }

    /** Private distribution has its own revision sequence and cannot replace the public catalogue. */
    static ArchiveFeed tester(Context context) throws IOException {
        byte[] key;
        try (InputStream in = context.getAssets().open("archive/catalogue-key.der")) {
            key = SignedCatalogue.read(in, 8192);
        }
        return new ArchiveFeed(new File(context.getFilesDir(),"archive-tester-updates-v1.json"), key);
    }

    ArchiveFeed(File file, byte[] key) {
        cache = new AtomicFile(file);
        publicKey = key;
        baseline = new JSONObject();
    }

    JSONObject current() {
        synchronized (ArchiveFeed.class) {
            try (InputStream in = cache.openRead()) {
                JSONObject saved = SignedCatalogue.verify(SignedCatalogue.read(in, SignedCatalogue.LIMIT), publicKey);
                if (saved.optLong("version") > baseline.optLong("version")) return saved;
            } catch (FileNotFoundException ignored) {
                // A new installation uses the APK baseline.
            } catch (IOException e) { Log.w("Archive", "Using bundled catalogue", e); }
            return baseline;
        }
    }

    boolean refresh() throws IOException {
        URL url = URI.create(BuildConfig.GAME_ARCHIVE_URL).resolve("/v1/packages/catalogue").toURL();
        return refresh(url);
    }

    boolean refresh(URL url) throws IOException {
        byte[] raw;
        try (InputStream in = download(url)) { raw = SignedCatalogue.read(in, SignedCatalogue.LIMIT); }
        return accept(raw);
    }

    boolean accept(byte[] raw) throws IOException {
        JSONObject next = SignedCatalogue.verify(raw, publicKey);
        if (baseline.length() == 0) {
            org.json.JSONArray offers = next.optJSONArray("updates");
            if (offers == null) throw new IOException("Missing tester update list");
            for (int i = 0; i < offers.length(); i++) {
                JSONObject offer = offers.optJSONObject(i);
                if (offer == null || !"tester".equals(offer.optString("channel")))
                    throw new IOException("Wrong update channel");
            }
        }
        synchronized (ArchiveFeed.class) {
            JSONObject old = current();
            long version = next.optLong("version");
            if (version < old.optLong("version")) throw new IOException("Stale catalogue revision");
            if (version == old.optLong("version")) {
                if (!old.toString().equals(next.toString())) throw new IOException("Conflicting catalogue revision");
                return false;
            }
            FileOutputStream out = cache.startWrite();
            try { out.write(raw); cache.finishWrite(out); }
            catch (IOException e) { cache.failWrite(out); throw e; }
            return true;
        }
    }

    static InputStream download(URL url) throws IOException {
        HttpsURLConnection request = connect(url, 0);
        try {
            if (request.getResponseCode() != 200) throw new IOException("Incomplete catalogue response");
            return new FilterInputStream(request.getInputStream()) {
                @Override public void close() throws IOException { try { super.close(); } finally { request.disconnect(); } }
            };
        } catch (IOException e) { request.disconnect(); throw e; }
    }

    static HttpsURLConnection connect(URL url, long offset) throws IOException {
        for (int redirects = 0; redirects <= 5; redirects++) {
            if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null) throw new IOException("HTTPS required");
            HttpsURLConnection request = (HttpsURLConnection) url.openConnection();
            request.setConnectTimeout(10000);
            request.setReadTimeout(20000);
            request.setInstanceFollowRedirects(false);
            request.setRequestProperty("Accept-Encoding", "identity");
            if (offset > 0) request.setRequestProperty("Range", "bytes=" + offset + "-");
            try {
                int status = request.getResponseCode();
                if (status == HttpURLConnection.HTTP_OK || status == HttpURLConnection.HTTP_PARTIAL) return request;
                String location = request.getHeaderField("Location");
                if (status < 300 || status >= 400 || location == null) throw new IOException("HTTP " + status);
                url = new URL(url, location);
            } catch (IOException e) { request.disconnect(); throw e; }
            request.disconnect();
        }
        throw new IOException("Too many download redirects");
    }
}
