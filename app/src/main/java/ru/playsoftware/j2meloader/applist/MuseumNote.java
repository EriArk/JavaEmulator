// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/** Keep the last verified text in use while a replacement is waiting to download. */
final class MuseumNote {
    static final String FILE = "note.json";
    static final int LIMIT = 256 * 1024;
    private MuseumNote() {}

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
        JSONObject notes = MuseumContent.read(context, id);
        return notes == null ? null : notes.optString(lang, notes.optString("en"));
    }
}
