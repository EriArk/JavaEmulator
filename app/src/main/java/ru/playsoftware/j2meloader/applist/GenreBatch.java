// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.os.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.GameArchiveSection;
import ru.playsoftware.j2meloader.catalog.GameInformation;
import ru.playsoftware.j2meloader.ui.MenuAlertBuilder;

/** A single foreground job, limited to the chosen collection. No manual tags in requests. */
final class GenreBatch {
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();
    private final Context c;
    private final GameGenres index;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh;
    private volatile boolean stopped;
    private Future<?> job;
    private long next;

    GenreBatch(Context context, List<AppItem> items, Runnable changed) {
        c = context;
        index = GameGenres.get(c);
        refresh = changed;
        if (!online()) {
            new MenuAlertBuilder(c).setTitle(R.string.archive_online)
                    .setMessage(c.getString(R.string.archive_disclosure))
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.archive_online,(d,w)-> {
                        index.reviews.edit().putBoolean("online",true).apply();
                        confirm(items);
                    }).show();
        } else confirm(items);
    }

    private void confirm(List<AppItem> items) {
        new MenuAlertBuilder(c).setTitle(R.string.genre_batch)
                .setMessage(c.getString(R.string.genre_run)+"\n\n"+c.getString(R.string.archive_disclosure))
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,(d,w)->start(items)).show();
    }

    private boolean online() { return index.reviews.getBoolean("online",false) && !BuildConfig.GAME_ARCHIVE_URL.isEmpty(); }

    private void start(List<AppItem> items) {
        if (!online()) {
            Toast.makeText(c,R.string.archive_online,Toast.LENGTH_LONG).show();
            return;
        }
        androidx.appcompat.app.AlertDialog progress = new MenuAlertBuilder(c).setTitle(R.string.genre_batch)
                .setMessage("0 / " + items.size()).setNegativeButton(android.R.string.cancel,null).show();
        progress.setOnDismissListener(d -> {
            stopped = true;
            if (job != null) job.cancel(true);
            refresh.run();
        });
        progress.getWindow().getDecorView().addOnAttachStateChangeListener(new android.view.View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(android.view.View view) { }
            public void onViewDetachedFromWindow(android.view.View view) {
                stopped = true;
                if (job != null) job.cancel(true);
            }
        });
        job = QUEUE.submit(() -> {
            index.migrate(c.getApplicationContext(),items);
            Map<String,JSONObject> seen = new HashMap<>();
            int scanned = 0, updated = 0;
            try {
                for (AppItem item : items) {
                    if (stopped || !online()) break;
                    if (LibraryQuery.countsAsGame(LibraryQuery.platform(item),item) && !index.manual(item) && index.tags(item).isEmpty()) {
                        JSONObject query = GameInformation.archiveQuery(c,item);
                        String key = GameGenres.reviewKey(query);
                        if (!seen.containsKey(key)) seen.put(key,lookup(query,key));
                        JSONObject card = seen.get(key);
                        if (card != null && !stopped) {
                            index.remember(item,card);
                            if (!index.tags(item).isEmpty()) updated++;
                        }
                    }
                    String info = ++scanned+" / "+items.size()+" · "+item.getTitle();
                    main.post(()-> { if (!stopped) progress.setMessage(info); });
                }
            } catch (InterruptedException cancelled) { return; }
            int count = updated, total = scanned;
            main.post(()-> {
                if (stopped) return;
                progress.dismiss();
                Toast.makeText(c,c.getString(R.string.genre_finished,count,total),Toast.LENGTH_LONG).show();
            });
        });
    }

    private JSONObject lookup(JSONObject query, String key) throws InterruptedException {
        String cached = index.reviews.getString(key,null);
        if (cached != null) try {
            JSONObject card = new JSONObject(cached);
            if ((card.has("genres") || !"found".equals(card.optString("status")))
                    && System.currentTimeMillis()-card.optLong("saved") < 86400000L) return card;
        } catch (JSONException ignored) { }
        for (int attempt=0; attempt<3; attempt++) {
            Thread.sleep(Math.max(0,next-SystemClock.elapsedRealtime()));
            if (stopped || !online()) return null;
            next = SystemClock.elapsedRealtime()+2200;
            try {
                JSONObject card = GameArchiveSection.retrieve(BuildConfig.GAME_ARCHIVE_URL,query);
                if (stopped || !online()) return null;
                if ("found".equals(card.optString("status")) && (card.optInt("schema")!=1 ||
                        !query.optString("language").equals(card.optString("language")) ||
                        !card.has("fields") || !card.has("sources"))) return null;
                if (!Arrays.asList("found","missing","ambiguous").contains(card.optString("status"))) return null;
                if (cached == null || "found".equals(card.optString("status")))
                    index.reviews.edit().putString(key,card.put("saved",System.currentTimeMillis()).toString()).apply();
                return card;
            } catch (IOException unavailable) {
                next = SystemClock.elapsedRealtime()+(3000L << attempt);
            } catch (JSONException badCard) { return null; }
        }
        return null;
    }
}
