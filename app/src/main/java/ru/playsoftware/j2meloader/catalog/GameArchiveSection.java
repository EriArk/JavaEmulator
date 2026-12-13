// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.ui.AppPalette;

/** Owned by one visible game-information page. Leaving the page cancels its request. */
public final class GameArchiveSection extends LinearLayout {
    private static final ExecutorService NETWORK = Executors.newFixedThreadPool(2);
    private static final long DAY = 86_400_000L;
    private AppItem game;
    private Runnable onTags;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final JSONObject query;
    private final String endpoint, key;
    private final SharedPreferences prefs;
    private final LinearLayout record;
    private final ProgressBar wheel;
    private final TextView status;
    private final Button retry;
    private boolean active;
    private Future<?> future;
    private int generation;
    private final Runnable slow = () -> slowMessage();
    private final Runnable timeout = () -> failed(R.string.archive_timeout);

    public static void show(GameMenuDialog dialog, AppItem item) { show(dialog,item,null); }
    public static void show(GameMenuDialog dialog, AppItem item, Runnable onTags) {
        Context c = dialog.getContext();
        dialog.message(GameInformation.describe(c, item));
        GameArchiveSection section = new GameArchiveSection(c, GameInformation.archiveQuery(c, item), BuildConfig.GAME_ARCHIVE_URL);
        // Keep the description in view when the saved card is rendered synchronously.
        if (section.enabled() || section.prefs.contains(section.key)) dialog.focusPageHeader();
        section.game = item;
        section.onTags = onTags;
        if (onTags != null) onTags.run();
        dialog.addSection(section);
        if (!section.endpoint.isEmpty()) {
            dialog.message(c.getString(R.string.archive_disclosure));
            dialog.toggle(c.getString(R.string.archive_online), section.enabled(), value -> {
                section.prefs.edit().putBoolean("online", value).apply();
                section.start();
            });
        }
        section.start();
    }

    GameArchiveSection(Context context, JSONObject query, String endpoint) {
        super(context);
        this.query = query;
        this.endpoint = endpoint;
        this.key = cacheKey(endpoint + "\n" + query);
        prefs = context.getSharedPreferences("game-archive-v1", Context.MODE_PRIVATE);
        setOrientation(VERTICAL);
        int pad = dp(6);
        setPadding(pad, pad, pad, pad);
        record = new LinearLayout(context);
        record.setOrientation(VERTICAL);
        addView(record);
        LinearLayout line = new LinearLayout(context);
        line.setGravity(Gravity.CENTER_VERTICAL);
        wheel = new ProgressBar(context, null, android.R.attr.progressBarStyleSmall);
        wheel.setIndeterminate(true);
        wheel.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams wheelSize = new LayoutParams(dp(24), dp(24));
        wheelSize.setMarginEnd(dp(10));
        line.addView(wheel, wheelSize);
        status = label(15);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        line.addView(status, new LayoutParams(0, -2, 1));
        addView(line);
        retry = new Button(context);
        retry.setText(R.string.system_retry);
        retry.setAllCaps(false);
        retry.setOnClickListener(v -> fetch());
        addView(retry);
    }

    public static String cacheKey(String identity) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(bytes, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView label(int size) {
        TextView view = new TextView(getContext());
        view.setTextSize(size);
        view.setTextColor(AppPalette.color(getContext(), R.color.text_primary));
        view.setPadding(0, dp(3), 0, dp(3));
        return view;
    }
    private boolean enabled() { return prefs.getBoolean("online", false); }

    void start() {
        cancel();
        record.removeAllViews();
        String saved = prefs.getString(key, null);
        boolean fresh = false;
        if (saved != null) {
            try {
                JSONObject card = new JSONObject(saved);
                render(card);
                long age = System.currentTimeMillis() - card.getLong("saved");
                fresh = age >= 0 && age < ("found".equals(card.getString("status")) ? 30 * DAY : DAY);
            } catch (JSONException invalid) { prefs.edit().remove(key).apply(); }
        }
        if (endpoint.isEmpty()) state(R.string.archive_unconfigured, false, false);
        else if (!enabled()) state(record.getChildCount() == 0 ? R.string.archive_local : R.string.archive_saved, false, false);
        else if (fresh) state(R.string.archive_saved, false, false);
        else fetch();
    }

    private void fetch() {
        cancel();
        active = true;
        int request = generation;
        state(R.string.archive_loading, true, false);
        main.postDelayed(slow, 4000);
        main.postDelayed(timeout, 18000);
        future = NETWORK.submit(() -> {
            try {
                JSONObject card = retrieve(endpoint, query);
                main.post(() -> {
                    if (request != generation) return;
                    try {
                        render(card);
                        card.put("saved", System.currentTimeMillis());
                        prefs.edit().putString(key, card.toString()).apply();
                        cancel();
                        state(0, false, false);
                    } catch (JSONException invalid) { failed(R.string.archive_unavailable); }
                });
            } catch (IOException | JSONException error) {
                int message = error instanceof SocketTimeoutException ? R.string.archive_timeout :
                        error instanceof Busy ? R.string.archive_busy : R.string.archive_unavailable;
                main.post(() -> { if (request == generation) failed(message); });
            }
        });
    }

    private void slowMessage() { if (active) status.setText(R.string.archive_wait); }
    private void failed(int message) { cancel(); state(message, false, true); }
    private void cancel() {
        generation++;
        active = false;
        main.removeCallbacks(slow);
        main.removeCallbacks(timeout);
        if (future != null) { future.cancel(true); future = null; }
    }
    @Override protected void onDetachedFromWindow() { cancel(); super.onDetachedFromWindow(); }

    private void state(int message, boolean loading, boolean canRetry) {
        wheel.setVisibility(loading ? VISIBLE : GONE);
        status.setVisibility(message == 0 ? GONE : VISIBLE);
        if (message != 0) status.setText(message);
        retry.setVisibility(canRetry ? VISIBLE : GONE);
    }

    private void render(JSONObject card) throws JSONException {
        String result = card.getString("status");
        if ("missing".equals(result) || "ambiguous".equals(result)) {
            record.removeAllViews();
            addText(getContext().getString("missing".equals(result) ? R.string.archive_missing : R.string.archive_ambiguous), 16);
            return;
        }
        if (!"found".equals(result) || card.getInt("schema") != 1) throw new JSONException("Unknown archive response");
        JSONObject fields = card.getJSONObject("fields");
        JSONArray sources = card.getJSONArray("sources");
        String title = card.getString("title");
        if (!query.optString("language").equals(card.getString("language")) || sources.length() == 0)
            throw new JSONException("Incomplete archive response");
        if (game != null) ru.playsoftware.j2meloader.applist.GameGenres.get(getContext()).remember(game,card);
        if (onTags != null) onTags.run();
        record.removeAllViews();
        addText(title, 21);
        if (!card.optString("summary").isEmpty()) addText(card.optString("summary"), 16);
        String[] keys = {"developer", "publisher", "year", "genre"};
        String[] names = getResources().getStringArray(R.array.archive_fields);
        for (int i = 0; i < keys.length; i++) {
            String value = fields.optString(keys[i]);
            if (onTags != null && "genre".equals(keys[i])) continue;
            addText(names[i] + " · " + (value.isEmpty() ? getContext().getString(R.string.game_info_missing) : value), 14);
        }
        addText(card.optString("attribution") + " · " + card.optString("updated"), 13);
        for (int i = 0; i < sources.length(); i++) {
            Uri source = Uri.parse(sources.getString(i));
            if (!"https".equals(source.getScheme()) || source.getHost() == null) continue;
            Button link = new Button(getContext());
            link.setAllCaps(false);
            link.setText(source.getHost() + " ↗");
            link.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_VIEW, source);
                try { getContext().startActivity(intent); }
                catch (android.content.ActivityNotFoundException e) { android.widget.Toast.makeText(getContext(), source.toString(), 1).show(); }
            });
            record.addView(link);
        }
    }
    private void addText(String value, int size) {
        TextView text = label(size);
        text.setText(value);
        record.addView(text);
    }

    private static final class Busy extends IOException {}
    public static JSONObject retrieve(String endpoint, JSONObject query) throws IOException, JSONException {
        HttpURLConnection conn = (HttpURLConnection)new URL(endpoint).openConnection();
        try {
            conn.setConnectTimeout(4500); conn.setReadTimeout(16000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod("POST"); conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = query.toString().getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream output = conn.getOutputStream()) { output.write(bytes); }
            int code = conn.getResponseCode();
            if (code == 429) throw new Busy();
            if (code != 200) throw new IOException("Archive unavailable");
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] block = new byte[4096]; int count;
                while ((count = in.read(block)) != -1) {
                    if (data.size() + count > 65536) throw new IOException("Oversized archive response");
                    data.write(block, 0, count);
                }
                return new JSONObject(data.toString("UTF-8"));
            }
        } finally { conn.disconnect(); }
    }
}
