// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import org.json.JSONException;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.appsdb.AppDatabase;

/** Worker-only display names. Profile selection and writes always use the original directory. */
public final class ProfileGameLabels {
    private ProfileGameLabels() {}

    public static Map<File, String> load(File root, File phones, List<File> configs) {
        File ordinary = new File(root, "configs");
        Set<String> keys = new HashSet<>();
        for (File dir : configs) if (ordinary.equals(dir.getParentFile())) keys.add(dir.getName());
        Map<String, String> details = new HashMap<>();
        Map<String, String> titles = installed(root, keys, details);
        Map<File, JSONObject> phoneTitles = new HashMap<>();
        Map<File, String> models = new HashMap<>();
        Map<File, String> labels = new HashMap<>();
        Set<String> seen = new HashSet<>();
        Set<String> duplicates = new HashSet<>();
        for (File dir : configs) {
            String id = dir.getName();
            String label;
            if (ordinary.equals(dir.getParentFile())) {
                label = titles.get(id);
                if (label == null) label = handheld(root, id);
                if (label == null || label.trim().isEmpty()) label = id;
            } else {
                label = phone(phones, dir, models, phoneTitles);
            }
            labels.put(dir, label);
            if (!seen.add(label)) duplicates.add(label);
        }
        // Preserve both choices when two platforms or editions use the same title.
        seen.removeAll(duplicates);
        Map<String, Integer> counts = new HashMap<>();
        for (File dir : configs) {
            String name = labels.get(dir);
            if (!duplicates.contains(name)) continue;
            String key = dir.getName();
            int split = key.lastIndexOf('-');
            String detail = details.get(key);
            if (detail == null && split > 0 && HandheldBackup.ENGINES.contains(key.substring(0, split)))
                detail = key.substring(0, split).toUpperCase(Locale.ROOT);
            String base = detail == null || detail.isEmpty() ? name : name + " · " + detail;
            String choice;
            do {
                int n = counts.merge(base, 1, Integer::sum);
                choice = n == 1 ? base : base + " (" + n + ")";
            } while (!seen.add(choice));
            labels.put(dir, choice);
        }
        return labels;
    }

    private static Map<String, String> installed(File root, Set<String> keys, Map<String, String> details) {
        Map<String, String> titles = new HashMap<>();
        if (keys.isEmpty()) return titles;
        File file = AppDatabase.catalogueFile(root);
        try {
            if (!file.isFile()) return titles;
            HandheldBackup.checkPath(root, file);
            // A settings dialog must never create, migrate or repair a library.
            // Android's default corruption handler may delete a corrupt database.
            try (SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null,
                    SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS, ignored -> {});
                 Cursor rows = db.rawQuery("SELECT path, title, author, version FROM apps", null)) {
                while (rows.moveToNext()) {
                    String key = rows.getString(0);
                    if (!keys.contains(key)) continue;
                    titles.put(key, rows.getString(1));
                    String author = rows.isNull(2) ? "" : rows.getString(2);
                    String version = rows.isNull(3) ? "" : rows.getString(3);
                    details.put(key, (author + " " + version).trim());
                }
            }
        } catch (IOException | SQLiteException | SecurityException ignored) {
            // Missing storage must not hide local configurations.
        }
        return titles;
    }

    private static String handheld(File root, String id) {
        int split = id.lastIndexOf('-');
        if (split < 1 || !HandheldBackup.ENGINES.contains(id.substring(0, split))
                || !id.substring(split + 1).matches("[a-f0-9]{64}")) return null;
        File file = new File(root, id.substring(0, split) + "/packages/" + id.substring(split + 1) + "/card.properties");
        try {
            HandheldBackup.checkPath(root, file);
            if (!file.isFile() || file.length() > 1024 * 1024) return null;
            Properties card = new Properties();
            try (InputStream in = Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                card.load(in);
            }
            return card.getProperty("title");
        } catch (IOException | IllegalArgumentException | SecurityException ignored) {
            return null;
        }
    }

    private static String phone(File phones, File dir, Map<File, String> models, Map<File, JSONObject> names) {
        File parent = dir.getParentFile();
        String id = "profiles".equals(parent.getName()) ? parent.getParentFile().getName() : parent.getName();
        String prefix = id.substring(0, Math.min(8, id.length()));
        File system = new File(phones, "symbian-systems/" + id);
        String model = models.computeIfAbsent(system, s -> json(s, "set.json", 65536).optString("model", prefix));
        JSONObject titles = names.computeIfAbsent(system,
                s -> json(s, "library-titles.json", 1024 * 1024)).optJSONObject("titles");
        String fallback = "App " + dir.getName();
        String title = titles == null ? fallback : titles.optString(dir.getName(), fallback);
        return title + " · " + model + " (" + prefix + ")";
    }

    private static JSONObject json(File system, String name, int limit) {
        File file = new File(system, name);
        try {
            if (file.isFile() && file.length() < limit)
                return new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (IOException | JSONException | SecurityException ignored) {
            // Keep a distinct fallback for each virtual phone.
        }
        return new JSONObject();
    }
}
