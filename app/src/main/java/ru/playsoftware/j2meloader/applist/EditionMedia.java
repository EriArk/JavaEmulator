// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.URI;
import java.util.Base64;
import org.json.*;

/** Signed thumbnails travel with metadata. Full PNGs are fetched only on the edition page. */
final class EditionMedia {
    private EditionMedia() {}

    static void validate(JSONObject game) throws IOException, JSONException {
        if (game.has("thumbnail")) {
            String encoded = game.getString("thumbnail");
            if (encoded.length() > 16384) throw new IOException("Oversized thumbnail");
            byte[] bytes = Base64.getDecoder().decode(encoded);
            checkPng(bytes, 192);
        }
        if (!game.has("frames")) return;
        JSONArray frames = game.getJSONArray("frames");
        if (frames.length() < 2 || frames.length() > 8) throw new IOException("Invalid gallery length");
        for (int i = 0; i < frames.length(); i++) {
            JSONObject frame = frames.getJSONObject(i);
            URI url = URI.create(frame.getString("url"));
            if (!"https".equals(url.getScheme()) || url.getHost() == null || url.getUserInfo() != null
                    || !frame.getString("sha256").matches("[0-9a-f]{64}")
                    || frame.getLong("size") < 1 || frame.getLong("size") > 1048576)
                throw new IOException("Invalid gallery frame");
        }
    }

    private static void checkPng(byte[] bytes, int max) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (!"image/png".equals(bounds.outMimeType) || bounds.outWidth <= 0 || bounds.outHeight <= 0
                || bounds.outWidth > max || bounds.outHeight > max) throw new IOException("Invalid gallery PNG");
    }

    static Bitmap thumbnail(JSONObject game) {
        if (game == null || !game.has("thumbnail")) return null;
        byte[] png = Base64.getDecoder().decode(game.optString("thumbnail"));
        return BitmapFactory.decodeByteArray(png, 0, png.length);
    }

    static byte[] fetch(Context context, JSONObject frame) throws IOException {
        String digest = frame.optString("sha256");
        File directory = new File(context.getCacheDir(), "archive-frames");
        File file = ArchiveTransfer.fetch(directory, digest + ".png", frame, (done, total) -> {
            android.net.ConnectivityManager network = context.getSystemService(android.net.ConnectivityManager.class);
            boolean wifiOnly = context.getSharedPreferences(ArchiveActivity.class.getName(), Context.MODE_PRIVATE)
                    .getBoolean("unmetered", true);
            return network.getActiveNetwork() != null && (!wifiOnly || !network.isActiveNetworkMetered());
        });
        try (InputStream input = new FileInputStream(file)) {
            byte[] bytes = SignedCatalogue.read(input, 1048576);
            checkPng(bytes, 2048);
            return bytes;
        }
    }
}
