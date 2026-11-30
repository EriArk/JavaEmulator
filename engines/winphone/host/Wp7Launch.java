// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import android.app.ActivityManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.List;
import java.io.IOException;

public final class Wp7Launch extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (running()) {
            sendBroadcast(new Intent(this, Wp7Close.class));
            waitForClose(SystemClock.uptimeMillis() + 8000);
        } else launch();
    }
    private boolean running() {
        ActivityManager manager = getSystemService(ActivityManager.class);
        List<ActivityManager.RunningAppProcessInfo> processes = manager.getRunningAppProcesses();
        if (processes != null) for (ActivityManager.RunningAppProcessInfo process : processes) {
            if (process.uid == android.os.Process.myUid() && process.processName.equals(getPackageName() + ":wp7"))
                return true;
        }
        return false;
    }
    private void waitForClose(long deadline) {
        if (isFinishing() || isDestroyed()) return;
        if (!running()) { launch(); return; }
        if (SystemClock.uptimeMillis() >= deadline) {
            Toast.makeText(this, "The previous Windows Phone game is still closing", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> waitForClose(deadline), 100);
    }
    private void launch() {
        String id = getIntent().getStringExtra("installed");
        try {
            startActivity(new Intent().setClassName(this, "io.github.eriark.abyssme.wp7.runtime.Open")
                    .putExtra("packagePath", new Wp7Library().game(this, id).getPath()).putExtra("installed", id));
        } catch (IOException e) { Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show(); }
        finish();
    }
}
