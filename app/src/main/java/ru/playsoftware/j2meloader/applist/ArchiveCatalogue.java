// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import ru.playsoftware.j2meloader.R;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Installed with the APK and usable with an empty library and no connection. */
final class ArchiveCatalogue {
    final List<JSONObject> exhibits = new ArrayList<>();
    final List<JSONObject> systems = new ArrayList<>();
    final List<JSONObject> museum = new ArrayList<>();
    final List<JSONObject> updates = new ArrayList<>();
    final List<JSONObject> games = new ArrayList<>();
    final List<String[]> resources = new ArrayList<>();
    final JSONObject countries, periods, museumLabels;
    final String sourcesLabel;
    final ArchiveFeed feed;
    final long revision;

    ArchiveCatalogue(Context context) throws IOException, JSONException {
        JSONObject glossary = new JSONObject(text(context, "platform-history/localization.json"));
        String language = PlatformHistoryActivity.language(context, glossary.getJSONObject("countries"));
        museumLabels = glossary.getJSONObject("labels").getJSONObject(language);
        sourcesLabel = museumLabels.getString("sources");
        countries = glossary.getJSONObject("countries").getJSONObject(language);
        periods = glossary.getJSONObject("periods").getJSONObject(language);
        load(exhibits, new JSONArray(text(context, "platform-history/exhibits.json")));
        feed = new ArchiveFeed(context);
        JSONObject current;
        synchronized (ArchiveFeed.class) {
            current = feed.current();
            MuseumContent.preferBundled(context, current.optJSONArray("museum"));
        }
        revision = current.getLong("version");
        load(games, current.getJSONArray("games"));
        GameGenres.get(context).update(current.getJSONArray("games"));
        if (current.has("systemResources")) load(systems, current.getJSONArray("systemResources"));
        if (current.has("museum")) load(museum, current.getJSONArray("museum"));
        loadUpdates(context, current, updates);
        try (BufferedReader reader = reader(context, "archive/system-resources.tsv")) {
            reader.readLine();
            for (String line; (line = reader.readLine()) != null;) {
                String[] fields = line.split("\t", -1);
                if (fields.length != 5) throw new IOException("Invalid resource inventory");
                resources.add(fields);
            }
        }
    }

    // Read one signed feed without rebuilding the rest of the Archive. A failed
    // read keeps the displayed result, while an empty list removes old offers.
    List<JSONObject> cachedUpdates(Context context, boolean tester) {
        try {
            JSONObject current = (tester ? ArchiveFeed.tester(context) : feed).current();
            List<JSONObject> offers = new ArrayList<>();
            if (current.has("updates")) load(offers, current.getJSONArray("updates"));
            return offers;
        } catch (IOException | JSONException unavailable) {
            return null;
        }
    }

    // Re-read signed offers at install time. A download or permission dialog can
    // outlive a catalogue refresh, and tester offers have their own revision.
    JSONObject currentUpdate(Context context, String digest) throws IOException, JSONException {
        List<JSONObject> offers = new ArrayList<>();
        loadUpdates(context, feed.current(), offers);
        for (JSONObject offer : offers) {
            if (digest.equals(offer.optString("sha256"))
                    && context.getPackageName().equals(offer.optString("package"))) return offer;
        }
        return null;
    }

    private static void loadUpdates(Context context, JSONObject current, List<JSONObject> out)
            throws IOException, JSONException {
        if (current.has("updates")) load(out, current.getJSONArray("updates"));
        if (ArchiveUpdates.testerBuild(context)) {
            JSONArray offers = ArchiveFeed.tester(context).current().optJSONArray("updates");
            if (offers != null) load(out, offers);
        }
    }

    private static void load(List<JSONObject> out, JSONArray data) throws JSONException {
        for (int i = 0; i < data.length(); i++) out.add(data.getJSONObject(i));
    }

    static BufferedReader reader(Context context, String asset) throws IOException {
        return new BufferedReader(new InputStreamReader(context.getAssets().open(asset), StandardCharsets.UTF_8));
    }

    static String text(Context context, String asset) throws IOException {
        try (BufferedReader reader = reader(context, asset)) {
            StringBuilder text = new StringBuilder();
            for (String line; (line = reader.readLine()) != null;) text.append(line).append('\n');
            return text.toString();
        }
    }

    // Museum illustrations are independent of the executable engines in an edition.
    static int sharedDeviceArt(String id) {
        if (id == null) return 0;
        switch (id) {
            case "java-me": return R.drawable.sticker_java;
            case "symbian": return R.drawable.sticker_symbian;
            case "atari-portfolio": return R.drawable.museum_device_portfolio;
            case "nspire": return R.drawable.museum_device_nspire;
            case "dingoo-a320": return R.drawable.museum_device_dingoo;
            case "tamagotchi": return R.drawable.museum_device_tamagotchi;
            case "vsmile": return R.drawable.museum_device_vsmile;
            case "arduboy": return R.drawable.museum_device_arduboy;
            case "zune": return R.drawable.museum_device_zune;
            default: return 0;
        }
    }

    int hallArt(Context context, String hall) {
        for (JSONObject exhibit : exhibits) {
            if (!hall.equals(exhibit.optString("hall"))) continue;
            int image = deviceArt(context, shelf(exhibit.optString("id")));
            if (image != 0) return image;
        }
        return 0;
    }

    static int deviceArt(Context context, int shelf) {
        if (shelf <= 0) return 0;
        int image = PlatformGridView.stickerResource(context, shelf);
        return image != 0 ? image : sharedDeviceArt(PlatformHistoryActivity.cardId(shelf));
    }

    static int shelf(String id) {
        for (int shelf = 1; shelf < LibraryQuery.PLATFORMS.length; shelf++)
            if (id.equals(PlatformHistoryActivity.cardId(shelf))) return shelf;
        return 0;
    }

    File prepare(Context context, JSONObject game) throws IOException, JSONException {
        return prepare(context, game, (done,total) -> true);
    }

    boolean bundled(JSONObject game) {
        JSONArray baseline = feed.baseline.optJSONArray("games");
        for (int i = 0; i < baseline.length(); i++) {
            JSONObject original = baseline.optJSONObject(i);
            if (!"remote".equals(original.optString("delivery"))
                    && game.optString("id").equals(original.optString("id"))
                    && game.optString("file").equals(original.optString("file"))
                    && game.optString("sha256").equals(original.optString("sha256"))) return true;
        }
        return false;
    }

    File prepare(Context context, JSONObject game, ArchiveTransfer.Progress progress) throws IOException, JSONException {
        String hash = game.getString("sha256"), id = game.getString("id"), name = game.getString("file");
        if (!hash.matches("[0-9a-f]{64}") || !id.matches("[a-z0-9]+(?:[.-][a-z0-9]+)*")
                || !name.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*")) throw new IOException("Invalid package identity");
        File dir = new File(context.getFilesDir(), "archive/packages/" + hash);
        Files.createDirectories(dir.toPath());
        File target = new File(dir, name);
        long size = game.getLong("size");
        if (target.isFile() && target.length() == size && hash.equals(SourceIdentity.sha256(target))) return target;
        File partial = File.createTempFile("install-", ".part", dir);
        try {
            // A downloaded revision can reuse a bundled artifact only by exact digest.
            if (!bundled(game)) return ArchiveTransfer.fetch(dir, name, game, progress);
            try (InputStream input = context.getAssets().open("archive/" + id + "/" + name);
                 FileOutputStream output = new FileOutputStream(partial)) {
                byte[] buffer = new byte[8192];
                long total = 0;
                for (int n; (n = input.read(buffer)) != -1;) {
                    if (!progress.received(total, size)) throw new java.util.concurrent.CancellationException();
                    total += n;
                    if (total > size) throw new IOException("Invalid package size");
                    output.write(buffer, 0, n);
                }
                if (total != size) throw new IOException("Incomplete package");
                output.getFD().sync();
            }
            if (!hash.equals(SourceIdentity.sha256(partial))) throw new IOException("Package checksum mismatch");
            Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            Files.deleteIfExists(partial.toPath());
        }
    }
}
