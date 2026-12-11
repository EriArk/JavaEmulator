// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Keep the last verified text in use while a replacement is waiting to download. */
final class MuseumNote {
    static final String FILE = "note.json";
    static final int LIMIT = 256 * 1024;
    private MuseumNote() {}

    private static SharedPreferences active(Context context) {
        return context.getSharedPreferences("museum-notes", Context.MODE_PRIVATE);
    }

    private static File file(Context context, String hash) {
        return new File(context.getFilesDir(), "archive/museum/" + hash + "/" + FILE);
    }

    static boolean installed(Context context, JSONObject record) {
        String hash = record.optString("sha256");
        return hash.equals(active(context).getString(record.optString("id"), null))
                && file(context, hash).length() == record.optLong("size");
    }

    static synchronized void activate(Context context, JSONObject record) {
        active(context).edit().putString(record.optString("id"), record.optString("sha256")).apply();
    }

    static JSONObject read(File file, String id) throws IOException, JSONException {
        try (FileInputStream in = new FileInputStream(file)) {
            JSONObject doc = new JSONObject(new String(SignedCatalogue.read(in, LIMIT), StandardCharsets.UTF_8));
            JSONObject notes = doc.getJSONObject("notes");
            if (!id.equals(doc.getString("id")) || !notes.has("en")) throw new IOException("Invalid exhibit note");
            for (Iterator<String> keys = notes.keys(); keys.hasNext();) {
                Object text = notes.get(keys.next());
                if (!(text instanceof String) || ((String) text).trim().isEmpty()) throw new IOException("Empty exhibit note");
            }
            return notes;
        }
    }

    static String localized(Context context, String id, String lang) {
        String hash = active(context).getString(id, "");
        if (!hash.matches("[0-9a-f]{64}")) return null;
        File note = file(context, hash);
        if (note.isFile()) try {
            if (note.length() <= LIMIT && hash.equals(SourceIdentity.sha256(note))) {
                JSONObject notes = read(note, id);
                return notes.optString(lang, notes.getString("en"));
            }
        } catch (JSONException | IOException e) { Log.w("Museum", "Using bundled exhibit", e); }
        // An older reader may overlap a replacement. Never remove the newer selection.
        synchronized (MuseumNote.class) {
            if (hash.equals(active(context).getString(id, ""))) active(context).edit().remove(id).apply();
        }
        return null;
    }
}
