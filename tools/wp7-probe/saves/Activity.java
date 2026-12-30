// SPDX-License-Identifier: GPL-3.0-only
package android.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.FrameLayout;
import java.util.HashSet;
import java.util.Set;

/** Host stand-in for the player lifecycle, with optional delayed UI callbacks. */
public class Activity {
    public static final int MODE_PRIVATE = 0;
    private static final Preferences preferences = new Preferences();
    public Runnable pending;
    public boolean defer;
    private boolean finishing, destroyed, focus = true;

    protected void onCreate(Bundle state) {}
    protected void onPause() {}
    protected void onResume() {}
    protected void onDestroy() { destroyed = true; }
    public void setContentView(FrameLayout root) {}
    public Intent getIntent() { return new Intent(); }
    public boolean isFinishing() { return finishing; }
    public boolean isDestroyed() { return destroyed; }
    public void finish() { finishing = true; }
    public boolean hasWindowFocus() { return focus; }
    public void onWindowFocusChanged(boolean value) { focus = value; }
    public void runOnUiThread(Runnable task) {
        if (defer) pending = task;
        else task.run();
    }

    public Preferences getPreferences(int mode) { return preferences; }
    public static final class Preferences {
        private final Set<String> keys = new HashSet<>();
        public boolean getBoolean(String key, boolean fallback) { return keys.contains(key) || fallback; }
        public Preferences edit() { return this; }
        public Preferences putBoolean(String key, boolean value) {
            if (!value) throw new AssertionError(key);
            keys.add(key);
            return this;
        }
        public void apply() {}
    }
}
