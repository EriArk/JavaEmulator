// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.view.View;
import android.view.Window;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/** Shared by menus, game windows and dialogs. Leave cutouts and engine viewports to the host. */
public final class Immersive {
    private Immersive() {}

    /** Preserve the platform and Java ME dialog layouts and key handlers. */
    public static class AlertBuilder extends androidx.appcompat.app.AlertDialog.Builder {
        public AlertBuilder(android.content.Context context) { super(context); }
        public AlertBuilder(android.content.Context context, int theme) { super(context, theme); }
        @Override public androidx.appcompat.app.AlertDialog create() {
            androidx.appcompat.app.AlertDialog dialog = super.create();
            install(dialog.getWindow());
            return dialog;
        }
    }

    public static void hide(Window window) {
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
    }

    public static void install(Window window) {
        View decor = window.getDecorView();
        hide(window);
        decor.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused) hide(window);
        });
        // Closing the IME does not necessarily change window focus. Do not consume insets
        // or replace a game's inset listener, and allow a temporary system swipe.
        decor.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            private boolean keyboard;
            @Override public void onGlobalLayout() {
                WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
                if (insets == null) return;
                boolean visible = insets.isVisible(WindowInsetsCompat.Type.ime());
                if (keyboard && !visible && decor.hasWindowFocus()) hide(window);
                keyboard = visible;
            }
        });
    }
}
