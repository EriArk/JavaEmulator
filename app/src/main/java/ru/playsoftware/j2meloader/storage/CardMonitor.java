/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.storage;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;

import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.File;

/** Each engine process discards its cached file handles after its volume is ejected. */
public final class CardMonitor extends BroadcastReceiver implements Application.ActivityLifecycleCallbacks {
    static final String WAIT = "waitForLibrary", EJECTED = "ejectedLibraryVolume";
    private Activity foreground;
    private String lost;

    public static void install(Application app) {
        if (Application.getProcessName().equals(app.getPackageName() + ":storage")) return;
        CardMonitor monitor = new CardMonitor();
        app.registerReceiver(monitor, events());
        app.registerActivityLifecycleCallbacks(monitor);
        if (Application.getProcessName().equals(app.getPackageName()) && StoragePaths.pointer(app).exists()) {
            new Thread(() -> {
                try { new LibraryMove(app).rememberMountedCard(); }
                catch (Exception e) { android.util.Log.d("LibraryStorage","Could not update card identity",e); }
            },"Identify library card").start();
        }
    }

    static IntentFilter events() {
        IntentFilter filter = new IntentFilter();
        for (String event : new String[]{Intent.ACTION_MEDIA_EJECT,Intent.ACTION_MEDIA_UNMOUNTED,
                Intent.ACTION_MEDIA_REMOVED,Intent.ACTION_MEDIA_BAD_REMOVAL,Intent.ACTION_MEDIA_MOUNTED}) filter.addAction(event);
        filter.addDataScheme("file");
        return filter;
    }

    @Override public void onReceive(Context c, Intent event) {
        File volume = event.getData() == null || event.getData().getPath() == null ? null : new File(event.getData().getPath());
        if (volume == null || StoragePaths.moving(c)) return;
        String root = StoragePaths.read(StoragePaths.pointer(c)).optString("root");
        if (root.isEmpty() || !new File(root).toPath().startsWith(volume.toPath())) return;
        if (!Intent.ACTION_MEDIA_MOUNTED.equals(event.getAction())) {
            lost = volume.getPath();
            if (foreground != null) recover(foreground,lost);
        }
    }

    private void recover(Activity activity,String ejected) {
        if (activity.isFinishing()) return;
        Intent intent = new Intent(activity,StorageActivity.class).putExtra(WAIT,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // An eject notification can precede the actual unmount. A backgrounded
        // process may have missed the entire swap before its next resume.
        if (ejected != null) intent.putExtra(EJECTED,ejected);
        activity.startActivity(intent);
        activity.finish();
    }
    @Override public void onActivityResumed(Activity a) {
        foreground = a;
        if (lost != null) recover(a,null);
    }
    @Override public void onActivityPaused(Activity a) { if (foreground == a) foreground = null; }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
