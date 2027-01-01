// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Daily signed offers and optional Museum downloads. Games and APKs remain manual. */
public final class ArchiveSyncJob extends JobService {
    static final int ID = 0x415243;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private JobParameters running;
    private Future<?> task;

    private static boolean enabled(SharedPreferences prefs) {
        return prefs.getBoolean("dailyCatalogue", false) || prefs.getBoolean("dailyMuseum", false);
    }

    static void configure(Context context, SharedPreferences prefs) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (!enabled(prefs)) {
            scheduler.cancel(ID);
            return;
        }
        int network = prefs.getBoolean("unmetered", true)
                ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY;
        JobInfo job = new JobInfo.Builder(ID, new ComponentName(context, ArchiveSyncJob.class))
                .setRequiredNetworkType(network).setPersisted(true)
                .setPeriodic(TimeUnit.DAYS.toMillis(1)).build();
        scheduler.schedule(job);
    }

    // Activity.getPreferences uses getLocalClassName. The public and tester app IDs
    // differ from the Java namespace, so the on-disk name can be fully qualified.
    static SharedPreferences preferences(Context context) {
        String name = new ComponentName(context, ArchiveActivity.class).getShortClassName();
        return context.getSharedPreferences(name.startsWith(".") ? name.substring(1) : name, MODE_PRIVATE);
    }

    @Override public boolean onStartJob(JobParameters params) {
        SharedPreferences prefs = preferences(this);
        if (!enabled(prefs)) return false;
        running = params;
        task = worker.submit(() -> {
            boolean tester = ArchiveUpdates.testerBuild(this);
            ArchiveUpdates.configureTester(this, prefs);
            String endpoint = prefs.getString("testerFeedUrl", "");
            ArchiveUpdates.Check route = ArchiveUpdates.checkFor(true, tester, prefs.getBoolean("testerUpdates", tester), endpoint);
            boolean publicCheck = prefs.getBoolean("dailyCatalogue", false) && route == ArchiveUpdates.Check.PUBLIC;
            if (publicCheck || prefs.getBoolean("dailyMuseum", false)) try {
                ArchiveFeed feed = new ArchiveFeed(this);
                feed.refresh();
                prefs.edit().putLong("lastCatalogueCheck", System.currentTimeMillis()).apply();
                if (!Thread.currentThread().isInterrupted() && publicCheck)
                    UpdateNotification.check(this, prefs, false, feed.current());
            } catch (IOException e) { Log.i("Archive", "Scheduled public catalogue check unavailable"); }
            if (!Thread.currentThread().isInterrupted() && prefs.getBoolean("dailyMuseum", false)) {
                try {
                    ArchiveDownloads downloads = ArchiveDownloads.get(this, prefs);
                    for (org.json.JSONObject item : new ArchiveCatalogue(this).museum) {
                        if (Thread.currentThread().isInterrupted() || !prefs.getBoolean("dailyMuseum", false)) break;
                        if (MuseumContent.supported(item.optString("id")) && !MuseumContent.verified(this, item))
                            downloads.offerMuseum(item);
                    }
                } catch (IOException | org.json.JSONException e) {
                    Log.i("Archive", "Scheduled Museum refresh unavailable", e);
                }
            }
            if (!Thread.currentThread().isInterrupted() && prefs.getBoolean("dailyCatalogue", false)
                    && route == ArchiveUpdates.Check.TESTER && prefs.getBoolean("testerUpdates", true)
                    && endpoint.equals(prefs.getString("testerFeedUrl", ""))) {
                try {
                    ArchiveFeed feed = ArchiveFeed.tester(this);
                    feed.refresh(new URL(endpoint));
                    if (!Thread.currentThread().isInterrupted() && ArchiveUpdates.recordTesterCheck(prefs, endpoint)) {
                        UpdateNotification.check(this, prefs, true, feed.current());
                    }
                } catch (IOException e) { Log.i("Archive", "Scheduled tester catalogue check unavailable"); }
            }
            main.post(() -> {
                if (running == params) {
                    running = null;
                    task = null;
                    jobFinished(params, false);
                }
            });
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (running == params) {
            running = null;
            if (task != null) task.cancel(true);
            task = null;
        }
        return false;
    }

    @Override public void onDestroy() {
        running = null;
        worker.shutdownNow();
        super.onDestroy();
    }
}
