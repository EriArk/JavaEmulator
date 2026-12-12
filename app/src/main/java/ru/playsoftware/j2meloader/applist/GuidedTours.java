// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable, ordered editorial catalogue. Stop IDs identify stories, even for a shared exhibit. */
final class GuidedTours {
    final Map<String,JSONObject> groups;
    final Map<String,JSONObject> tours;
    private final String language;
    final JSONObject coverLayout;

    GuidedTours(Context context) throws IOException, JSONException {
        JSONObject catalog = new JSONObject(ArchiveCatalogue.text(context, "guided-tours/catalog.json"));
        coverLayout = new JSONObject(ArchiveCatalogue.text(context, "guided-tours/cover-layout.json"));
        groups = byId(catalog.getJSONArray("groups"));
        tours = byId(catalog.getJSONArray("tours"));
        language = PlatformHistoryActivity.language(context, catalog.getJSONArray("groups")
                .getJSONObject(0).getJSONObject("title"));
    }

    private static Map<String,JSONObject> byId(JSONArray items) throws JSONException {
        Map<String,JSONObject> result = new LinkedHashMap<>();
        for (int i = 0; i < items.length(); ++i) {
            JSONObject item = items.getJSONObject(i);
            result.put(item.getString("id"), item);
        }
        return result;
    }

    String title(JSONObject item) throws JSONException {
        JSONObject title = item.getJSONObject("title");
        return title.optString(language, title.getString("en"));
    }

    JSONObject narration(JSONObject stop) throws JSONException {
        JSONObject copy = stop.getJSONObject("copy");
        return copy.has(language) ? copy.getJSONObject(language) : copy.getJSONObject("en");
    }

    int cover(Context context, String tourId) {
        return context.getResources().getIdentifier("museum_" + tourId.replace('-', '_'),
                "drawable", context.getPackageName());
    }
}
