// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Each signed Museum object is independently replaceable and usable offline. */
final class MuseumContent {
    private MuseumContent() {}
    static final int LIMIT = 2 * 1024 * 1024;
    private static final String PREVIOUS = "previous:";
    private static JSONObject packaged;
    private static SharedPreferences active(Context context) {
        // Retain the original unprefixed IDs and file names of exhibit notes.
        return context.getSharedPreferences("museum-notes", Context.MODE_PRIVATE);
    }

    static File file(Context context, String hash) {
        return new File(context.getFilesDir(), "archive/museum/" + hash + "/" + MuseumNote.FILE);
    }

    static int shelf(String id) {
        return ArchiveCatalogue.shelf(id.replaceFirst("^(card|photo)-", ""));
    }

    static boolean supported(String id) {
        return shelf(id) > 0 || id.matches("tour-[0-9]{2,}");
    }

    // Only the build's own index can mark a signed download as already present.
    // Digest and length refer to the wire format, not the richer APK card.
    private static synchronized JSONObject bundledIndex(Context context) {
        if (packaged == null) {
            try {
                packaged = new JSONObject(ArchiveCatalogue.text(context, "platform-history/materials.json"));
            } catch (IOException | JSONException e) {
                Log.w("Museum", "Could not check packaged readings", e);
                packaged = new JSONObject();
            }
        }
        return packaged;
    }

    static boolean bundled(Context context, JSONObject record) {
        JSONObject item = bundledIndex(context).optJSONObject(record.optString("id"));
        return item != null && item.optString("sha256").equals(record.optString("sha256"))
                && item.optLong("size") == record.optLong("size");
    }

    // Called with the verified current feed under the same lock as a download
    // activation. An APK upgrade can supersede a cached text. Retain all files
    // and keep the last usable text for any replacement still pending.
    static synchronized void preferBundled(Context context, JSONArray current) {
        if (current == null) return;
        SharedPreferences store = active(context);
        SharedPreferences.Editor change = null;
        for (int i = 0; i < current.length(); ++i) {
            JSONObject item = current.optJSONObject(i);
            if (item == null) continue;
            String id = item.optString("id");
            if (store.contains(id) && bundled(context, item)) {
                if (change == null) change = store.edit();
                change.remove(id).remove(PREVIOUS + id);
            }
        }
        if (change != null) change.putLong("generation", revision(context) + 1).apply();
    }

    static boolean installed(Context context, JSONObject record) {
        if (bundled(context, record)) return true;
        String hash = record.optString("sha256");
        return hash.equals(active(context).getString(record.optString("id"), null))
                && file(context, hash).length() == record.optLong("size");
    }

    static boolean verified(Context context, JSONObject record) {
        if (bundled(context, record)) return true;
        return installed(context, record) && read(context, record.optString("id")) != null && installed(context, record);
    }

    static long revision(Context context) {
        return active(context).getLong("generation", 0);
    }

    // ArchiveTransfer checks the digest before handing over this immutable file.
    static JSONObject validate(Context context, File file, String id) throws IOException, JSONException {
        if (!supported(id)) throw new IOException("Unknown Museum item");
        if (ArchiveCatalogue.shelf(id) > 0) return MuseumNote.read(file, id);
        try (FileInputStream in = new FileInputStream(file)) {
            JSONObject doc = new JSONObject(new String(SignedCatalogue.read(in, LIMIT), StandardCharsets.UTF_8));
            if (!id.equals(doc.getString("id"))) throw new IOException("Wrong Museum item");
            if (id.startsWith("tour-")) {
                validateTour(context, doc);
                if (doc.has("cover")) image(doc.getString("cover"), "image/webp");
            } else if (id.startsWith("card-")) {
                localized(doc.getJSONObject("copy"), "headline", "article");
                if (doc.has("sources")) checkSources(doc);
                if (doc.has("sections")) validateReading(context, doc);
            } else {
                text(doc, "author");
                text(doc, "license");
                link(doc.getString("source"));
                image(doc.getString("jpeg"), "image/jpeg");
            }
            return doc;
        }
    }

    private static void text(JSONObject object, String field) throws IOException {
        Object value = object.opt(field);
        if (!(value instanceof String) || ((String) value).trim().isEmpty())
            throw new IOException("Missing Museum text: " + field);
    }

    private static void localized(JSONObject copy, String... fields) throws IOException, JSONException {
        if (!copy.has("en")) throw new IOException("Missing English fallback");
        for (Iterator<String> it = copy.keys(); it.hasNext();) {
            String locale = it.next();
            if (fields.length == 0) text(copy, locale);
            else for (String field : fields) text(copy.getJSONObject(locale), field);
        }
    }

    private static void link(String url) throws IOException {
        try {
            URI uri = URI.create(url);
            if ("https".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null) return;
        } catch (IllegalArgumentException ignored) { }
        throw new IOException("Invalid Museum source");
    }

    private static void links(JSONArray sources) throws JSONException, IOException {
        if (sources.length() == 0) throw new IOException("Missing Museum sources");
        for (int i = 0; i < sources.length(); i++) link(sources.getString(i));
    }

    static void checkSources(JSONObject doc) throws JSONException, IOException {
        JSONArray urls = doc.getJSONArray("sources");
        links(urls);
        if (doc.has("sourceTopics")) {
            JSONObject topics = doc.getJSONObject("sourceTopics");
            for (Iterator<String> it = topics.keys(); it.hasNext();) {
                JSONArray titles = topics.getJSONArray(it.next());
                if (titles.length() != urls.length()) throw new IOException("Topic count mismatch");
                for (int n = 0; n < titles.length(); n++)
                    if (!(titles.get(n) instanceof String) || titles.getString(n).trim().isEmpty())
                        throw new IOException("Missing translated source topic");
            }
        }
        if (!doc.has("sourceLabels")) return;
        JSONArray titles = doc.getJSONArray("sourceLabels");
        if (titles.length() != urls.length()) throw new IOException("Source count mismatch");
        for (int i = 0; i < titles.length(); i++) {
            Object value = titles.get(i);
            if (!(value instanceof String) || ((String) value).trim().isEmpty())
                throw new IOException("Missing source label");
        }
    }

    private static void references(JSONArray numbers, int count) throws JSONException, IOException {
        if (numbers.length() == 0) throw new IOException("Missing reference");
        for (int i = 0; i < numbers.length(); i++)
            if (!(numbers.get(i) instanceof Integer) || numbers.getInt(i) < 1 || numbers.getInt(i) > count)
                throw new IOException("Reference out of range");
    }

    private static void validateReading(Context context, JSONObject doc) throws JSONException, IOException {
        if (!doc.optString("edition").matches("[0-9a-f]{64}") || !doc.has("sourceLabels"))
            throw new IOException("Missing edition or references");
        for (String key : new String[]{"maker", "device", "country", "year"}) text(doc, key);
        JSONObject vocabulary = new JSONObject(ArchiveCatalogue.text(context, "platform-history/localization.json"));
        JSONObject languages = vocabulary.getJSONObject("labels");
        JSONObject specs = doc.getJSONObject("specs");
        JSONObject intro = doc.getJSONObject("copy");
        if (specs.length() == 0) throw new IOException("Missing specifications");
        for (Iterator<String> it = languages.keys(); it.hasNext();) {
            String lang = it.next();
            if (!intro.has(lang) || !doc.getJSONObject("sourceTopics").has(lang) || !vocabulary.getJSONObject("countries").getJSONObject(lang)
                    .has(doc.getString("country"))) throw new IOException("Unsupported exhibit translation");
            for (Iterator<String> keys = specs.keys(); keys.hasNext();) {
                String key = keys.next();
                text(specs, key);
                text(languages.getJSONObject(lang), key);
            }
        }
        int count = doc.getJSONArray("sources").length();
        JSONObject introRefs = doc.getJSONObject("citations");
        references(introRefs.getJSONArray("card"), count);
        references(introRefs.getJSONArray("facts"), count);
        JSONArray parts = doc.getJSONArray("sections");
        String last = "";
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.getJSONObject(i);
            String kind = part.getString("kind");
            if (!(i == 0 ? "object".equals(kind) || "platform".equals(kind)
                    : last.equals(kind) || ("platform".equals(last) && "device".equals(kind))))
                throw new IOException("Invalid section order");
            last = kind;
            JSONArray refs = part.getJSONArray("citations");
            if (refs.length() == 0) throw new IOException("Missing paragraphs");
            for (int j = 0; j < refs.length(); j++) references(refs.getJSONArray(j), count);
            JSONObject copy = part.getJSONObject("copy");
            for (Iterator<String> langs = intro.keys(); langs.hasNext();) {
                JSONObject body = copy.getJSONObject(langs.next());
                text(body, "heading");
                JSONArray paragraphs = body.getJSONArray("paragraphs");
                if (paragraphs.length() != refs.length()) throw new IOException("Paragraph count mismatch");
                for (int j = 0; j < paragraphs.length(); j++) {
                    Object value = paragraphs.get(j);
                    if (!(value instanceof String) || ((String) value).trim().isEmpty())
                        throw new IOException("Empty paragraph");
                }
            }
        }
        if (parts.length() == 0 || last.equals("platform")) throw new IOException("Incomplete reading");
    }

    private static void image(String encoded, String mime) throws IOException {
        byte[] bytes;
        try { bytes = Base64.getDecoder().decode(encoded); }
        catch (IllegalArgumentException e) { throw new IOException("Invalid Museum image", e); }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (!mime.equals(bounds.outMimeType) || bounds.outWidth < 1 || bounds.outHeight < 1
                || bounds.outWidth > 4096 || bounds.outHeight > 4096
                || (long) bounds.outWidth * bounds.outHeight > 4096 * 1024
                || (mime.equals("image/webp") && bounds.outWidth * 2 != bounds.outHeight * 3))
            throw new IOException("Invalid Museum image dimensions");
        bounds.inJustDecodeBounds = false;
        bounds.inSampleSize = 4;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bitmap == null) throw new IOException("Unreadable Museum image");
        bitmap.recycle();
    }

    // Cache only the stable identifiers; parsing the full manuscript for every
    // downloaded route makes opening a large offline collection quadratic.
    private static final Map<String,Set<String>> originals = new java.util.HashMap<>();
    private static final Set<String> groups = new HashSet<>();

    private static synchronized Set<String> bundledStops(Context context, String id, String group)
            throws IOException, JSONException {
        if (groups.isEmpty()) {
            GuidedTours base = new GuidedTours(context, false);
            for (Map.Entry<String,JSONObject> route : base.tours.entrySet()) {
                JSONArray stops = route.getValue().getJSONArray("stops");
                Set<String> keys = new HashSet<>();
                for (int i = 0; i < stops.length(); i++) keys.add(stops.getJSONObject(i).getString("id"));
                originals.put(route.getKey(), keys);
            }
            groups.addAll(base.groups.keySet());
        }
        if (!groups.contains(group)) throw new IOException("Unknown tour group");
        return originals.get(id);
    }

    private static void validateTour(Context context, JSONObject doc) throws IOException, JSONException {
        String id = doc.getString("id");
        Set<String> original = bundledStops(context, id, doc.getString("group"));
        localized(doc.getJSONObject("title"));
        if (original == null && !doc.has("cover")) throw new IOException("Missing new tour cover");
        JSONArray stops = doc.getJSONArray("stops");
        Set<String> ids = new HashSet<>();
        if (stops.length() == 0) throw new IOException("Empty tour");
        for (int i = 0; i < stops.length(); i++) {
            JSONObject stop = stops.getJSONObject(i);
            String key = stop.getString("id");
            if (!key.matches(id.substring(5) + "-[0-9]+") || !ids.add(key))
                throw new IOException("Invalid or duplicate stop");
            localized(stop.getJSONObject("copy"), "title", "narration");
            checkSources(stop);
            JSONArray devices = stop.getJSONArray("exhibits");
            if (devices.length() < 1 || devices.length() > 3) throw new IOException("Invalid exhibit count");
            Set<String> unique = new HashSet<>();
            for (int j = 0; j < devices.length(); j++) {
                String ref = devices.getString(j);
                if (ArchiveCatalogue.shelf(ref) == 0 || !unique.add(ref)) throw new IOException("Invalid exhibit");
            }
        }
        if (original != null && !ids.containsAll(original)) throw new IOException("Missing saved stop");
    }

    static synchronized void activate(Context context, JSONObject record) throws IOException {
        String id = record.optString("id"), hash = record.optString("sha256");
        SharedPreferences store = active(context);
        String old = store.getString(id, null);
        if (!hash.equals(old) && !store.edit().putLong("generation", revision(context) + 1)
                .putString(PREVIOUS + id, old).putString(id, hash).commit())
            throw new IOException("Could not save Museum selection");
    }

    static JSONObject read(Context context, String id) {
        SharedPreferences store = active(context);
        String hash = store.getString(id, null);
        if (hash == null) return null;
        JSONObject doc = checked(context, id, hash);
        if (doc != null) return doc;
        String previous = store.getString(PREVIOUS + id, null);
        doc = checked(context, id, previous);
        synchronized (MuseumContent.class) {
            if (hash.equals(store.getString(id, null)))
                store.edit().putLong("generation", revision(context) + 1).putString(id, doc == null ? null : previous).remove(PREVIOUS + id).apply();
        }
        return doc;
    }

    private static JSONObject checked(Context context, String id, String hash) {
        if (hash == null || !hash.matches("[0-9a-f]{64}")) return null;
        File f = file(context, hash);
        try {
            if (f.isFile() && f.length() <= LIMIT && hash.equals(SourceIdentity.sha256(f)))
                return validate(context, f, id);
        } catch (IOException | JSONException e) { Log.w("Museum", "Cannot read " + id, e); }
        return null;
    }

    static void applyTours(Context context, Map<String,JSONObject> tours) throws JSONException {
        for (String id : active(context).getAll().keySet()) {
            if (!id.startsWith("tour-")) continue;
            JSONObject update = read(context, id);
            if (update == null) continue;
            JSONObject original = tours.get(id);
            if (original != null) {
                preserveTranslations(original.getJSONObject("title"), update.getJSONObject("title"));
                JSONArray old = original.getJSONArray("stops"), stops = update.getJSONArray("stops");
                for (int i = 0; i < stops.length(); i++) {
                    JSONObject stop = stops.getJSONObject(i);
                    for (int j = 0; j < old.length(); j++) {
                        JSONObject prior = old.getJSONObject(j);
                        if (stop.getString("id").equals(prior.getString("id")))
                            preserveTranslations(prior.getJSONObject("copy"), stop.getJSONObject("copy"));
                    }
                }
            }
            tours.put(id, update);
        }
    }

    private static void preserveTranslations(JSONObject bundled, JSONObject replacement) throws JSONException {
        for (Iterator<String> it = bundled.keys(); it.hasNext();) {
            String lang = it.next();
            if (!replacement.has(lang)) replacement.put(lang, bundled.get(lang));
        }
    }

    static void applyCard(Context context, JSONObject card) throws JSONException {
        JSONObject update = read(context, "card-" + card.getString("id"));
        if (update == null) return;
        JSONObject copy = update.getJSONObject("copy");
        preserveTranslations(card.getJSONObject("copy"), copy);
        card.put("copy", copy);
        if (update.has("sections")) {
            for (String key : new String[]{"device", "year", "country", "maker", "specs",
                    "citations", "sources", "sourceLabels", "sourceTopics", "sections", "edition"})
                card.put(key, update.get(key));
        } else if (update.has("sources")) {
            // A legacy list has no passage numbers. Never associate older URLs with newer paragraphs.
            if (card.has("sections")) {
                JSONArray kept = card.getJSONArray("sources"), labels = card.getJSONArray("sourceLabels");
                JSONArray old = update.getJSONArray("sources");
                for (int i = 0; i < old.length(); i++) {
                    String url = old.getString(i);
                    boolean present = false;
                    for (int j = 0; j < kept.length(); j++) if (url.equals(kept.optString(j))) present = true;
                    if (!present) { kept.put(url); labels.put(url); }
                }
            } else {
                card.put("sources", update.getJSONArray("sources"));
                if (update.has("sourceLabels")) card.put("sourceLabels", update.getJSONArray("sourceLabels"));
            }
        }
    }
}
