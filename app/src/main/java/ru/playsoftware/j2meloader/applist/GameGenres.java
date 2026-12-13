// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import java.text.Normalizer;
import org.json.*;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.*;

/** The installation owns the override. Signed editions and confirmed cards supply suggestions only. */
public final class GameGenres {
    static final String UNKNOWN = "?";
    private static GameGenres active;
    final String language;
    final Map<String,String> parent = new LinkedHashMap<>(), names = new LinkedHashMap<>();
    private final Map<String,String> terms = new HashMap<>(), exact = new HashMap<>();
    // AppItem instances live for one library snapshot. Avoid probing installation
    // manifests on every keystroke and keep no strong references to old snapshots.
    private final Map<AppItem,String> identities = Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<AppItem,Boolean> migrated = Collections.synchronizedMap(new WeakHashMap<>());
    private final SharedPreferences store;
    final SharedPreferences reviews;
    private volatile Map<String,Set<String>> catalogue = Collections.emptyMap();

    public static synchronized GameGenres get(Context c) {
        String language = c.getResources().getConfiguration().getLocales().get(0).getLanguage();
        if (active == null || !language.equals(active.language)) active = new GameGenres(c, language);
        return active;
    }

    private GameGenres(Context c, String lang) {
        language = lang;
        store = c.getSharedPreferences("game-genres", 0);
        reviews = c.getSharedPreferences("game-archive-v1", 0);
        try {
            JSONObject translations = new JSONObject(ArchiveCatalogue.text(c, "archive/genre-labels.json"));
            JSONObject local = translations.optJSONObject(lang);
            JSONArray groups = new JSONObject(ArchiveCatalogue.text(c, "archive/game-genre-taxonomy.json")).getJSONArray("groups");
            for (int i = 0; i < groups.length(); i++) {
                JSONObject group = groups.getJSONObject(i);
                JSONArray children = group.getJSONArray("genres");
                for (int n = -1; n < children.length(); n++) {
                    JSONObject tag = n < 0 ? group : children.getJSONObject(n);
                    String id = tag.getString("id"), en = tag.getString("label");
                    parent.put(id, group.getString("id"));
                    String title = local == null ? en : local.optString(id, en);
                    names.put(id, title.split(";")[0]);
                    List<String> words = new ArrayList<>(Arrays.asList(title.split(";")));
                    words.add(en); words.add(id.replace('-', ' '));
                    JSONArray aliases = tag.optJSONArray("aliases");
                    if (aliases != null) for (int k=0; k<aliases.length(); k++) words.add(aliases.getString(k));
                    terms.put(id, fold(String.join("\n", words)));
                    for (String word : words) exact.putIfAbsent(fold(word), id);
                    for (Iterator<String> it = translations.keys(); it.hasNext(); )
                        for (String word : translations.getJSONObject(it.next()).optString(id, en).split(";"))
                            exact.putIfAbsent(fold(word), id);
                }
            }
            update(new ArchiveFeed(c).current().getJSONArray("games"));
        } catch (Exception badAssets) { android.util.Log.e("GameGenres", "Genre assets unavailable", badAssets); }
    }

    void update(JSONArray games) throws JSONException {
        Map<String,Set<String>> map = new HashMap<>();
        for (int i=0; i<games.length(); i++) {
            JSONObject game = games.getJSONObject(i);
            map.put(game.optInt("platform") + "/" + game.optString("sha256"), read(game.optJSONArray("genres")));
        }
        catalogue = map;
    }

    static String fold(String word) {
        return Normalizer.normalize(word.toLowerCase(Locale.ROOT).trim(), Normalizer.Form.NFKD)
                .replaceAll("[\\u0300-\\u036f]", "").replace('-', ' ');
    }
    boolean contains(String id, String text) { return terms.getOrDefault(id,"").contains(text); }

    static String key(AppItem item) {
        if (item instanceof ExternalLibrary.Item) return "external/" + item.getPath();
        String hash = item.getSourceHash();
        return hash == null || hash.isEmpty() ? "app/" + item.getPath() : LibraryQuery.platform(item) + "/" + hash;
    }
    private Set<String> read(JSONArray list) {
        Set<String> out = new LinkedHashSet<>();
        if (list != null) for (int i=0; i<list.length(); i++) {
            String id = list.optString(i);
            if (names.containsKey(id)) out.add(id);
        }
        return out;
    }
    private String identity(AppItem item) {
        return identities.computeIfAbsent(item,GameGenres::key);
    }
    private Set<String> stored(String field) {
        if (!store.contains(field)) return Collections.emptySet();
        try { return read(new JSONArray(store.getString(field, "[]"))); }
        catch (JSONException invalid) { return Collections.emptySet(); }
    }
    boolean manual(AppItem item) { return store.contains("manual/" + identity(item)); }
    void save(AppItem item, Set<String> tags) {
        String field = "manual/" + identity(item);
        if (tags == null) store.edit().remove(field).apply();
        else store.edit().putString(field, new JSONArray(tags).toString()).apply();
    }
    private Set<String> curated(AppItem item) {
        String hash = item.getSourceHash();
        return hash == null || hash.isEmpty() ? Collections.emptySet() :
                catalogue.getOrDefault(item instanceof ExternalLibrary.Item ?
                        LibraryQuery.platform(item) + "/" + hash : identity(item), Collections.emptySet());
    }
    Set<String> automatic(AppItem item) {
        Set<String> signed = curated(item);
        return signed.isEmpty() ? stored("auto/" + identity(item)) : signed;
    }
    String source(AppItem item) {
        return !curated(item).isEmpty() ? "curated" : store.getString("source/" + identity(item), "source");
    }
    Set<String> tags(AppItem item) {
        return manual(item) ? stored("manual/" + identity(item)) : automatic(item);
    }
    Set<String> tags(JSONObject game, AppItem owned) {
        return owned == null ? read(game.optJSONArray("genres")) : tags(owned);
    }
    String labels(Collection<String> tags) {
        List<String> values = new ArrayList<>();
        for (String id : tags) if (names.containsKey(id)) values.add(names.get(id));
        return String.join(" · ", values);
    }

    boolean matches(Set<String> ids, Set<String> selected) {
        if (selected.isEmpty()) return true;
        if (ids.isEmpty()) return selected.contains(UNKNOWN);
        for (String id : ids) if (selected.contains(id) || selected.contains(parent.get(id))) return true;
        return false;
    }
    boolean search(Set<String> ids, String needle) {
        if (needle.isEmpty()) return true;
        for (String id : ids) if (contains(id, needle) || contains(parent.get(id), needle)) return true;
        return false;
    }

    public void remember(AppItem item, JSONObject card) {
        if (!"found".equals(card.optString("status")) || card.optInt("schema") != 1
                || card.optJSONArray("sources") == null || card.optJSONArray("sources").length()==0) return;
        Set<String> result = read(card.optJSONArray("genres"));
        if (card.has("genres") && (card.optJSONArray("genres") == null ||
                (card.optJSONArray("genres").length() > 0 && result.isEmpty()))) return;
        if (!card.has("genres") && card.optJSONObject("fields") != null) {
            for (String label : card.optJSONObject("fields").optString("genre").split("[,、;]")) {
                String tag = exact.get(fold(label).replaceFirst(" video game$", " game"));
                if (tag == null) tag = exact.get(fold(label).replaceFirst(" (video )?game$", ""));
                if (tag != null) result.add(tag);
            }
        }
        if (result.isEmpty() && !"curated".equals(card.optString("genreSource"))) return;
        store.edit().putString("auto/"+identity(item), new JSONArray(result).toString())
                .putString("source/"+identity(item),card.optString("genreSource","source")).apply();
    }

    static String reviewKey(JSONObject query) {
        return GameArchiveSection.cacheKey(BuildConfig.GAME_ARCHIVE_URL + "\n" + query);
    }
    void migrate(Context c, List<AppItem> items) {
        if (reviews.getAll().size() <= (reviews.contains("online") ? 1 : 0)) return;
        for (AppItem item : items) {
            if (Thread.currentThread().isInterrupted()) return;
            if (migrated.containsKey(item) || store.contains("auto/"+identity(item)) || !curated(item).isEmpty()) continue;
            try {
                JSONObject query = GameInformation.archiveQuery(c, item);
                for (String lang : new String[]{"en","ru","es","fr","de","pt-BR","zh-CN","ja"}) {
                    String saved = reviews.getString(reviewKey(query.put("language",lang)),null);
                    if (saved != null) remember(item,new JSONObject(saved));
                    if (store.contains("auto/"+identity(item))) break;
                }
                migrated.put(item,true);
            } catch (JSONException ignored) { /* Old, incomplete review. */ }
        }
    }

    public void backup(com.google.gson.JsonObject info, AppItem item, String enginePath) {
        String id = item == null ? "external/"+enginePath : identity(item);
        for (String type : new String[]{"manual","auto","source"}) {
            String value = store.getString(type+"/"+id,null);
            if (value != null) info.addProperty("genres-"+type,value);
        }
    }
    public void restore(com.google.gson.JsonObject info, AppItem item, String enginePath) {
        if (info == null) return;
        String id = item == null ? "external/"+enginePath : identity(item);
        for (String type : new String[]{"manual","auto","source"}) {
            String field = type+"/"+id;
            if (store.contains(field) || !info.has("genres-"+type)) continue;
            try {
                String raw = info.get("genres-"+type).getAsString();
                if (type.equals("source")) {
                    if (!Arrays.asList("curated","source","inferred").contains(raw)) continue;
                } else {
                    JSONArray tags = new JSONArray(raw);
                    if (read(tags).size() != tags.length()) continue;
                }
                store.edit().putString(field,raw).apply();
            } catch (RuntimeException | JSONException ignored) { /* Optional metadata. */ }
        }
    }
}
