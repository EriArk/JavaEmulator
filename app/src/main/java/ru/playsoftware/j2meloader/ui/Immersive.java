// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.os.Build;
import android.view.WindowManager.LayoutParams;
import android.view.View;
import android.view.Window;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/** Shared by menus, game windows and dialogs. Keep game scaling independent of the system bars. */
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

    private static void allowCutout(Window window) {
        if (window.isFloating() || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        LayoutParams params = window.getAttributes();
        if (params.layoutInDisplayCutoutMode != mode) {
            params.layoutInDisplayCutoutMode = mode;
            window.setAttributes(params);
        }
    }

    public static void hide(Window window) {
        allowCutout(window);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
    }

    /** A Spinner gives its list a separate focusable popup with no public Window. */
    @SuppressWarnings("deprecation")
    public static void dropdown(View row) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            row.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            return;
        }
        row.post(() -> {
            // Rows created just to measure the dropdown have no controller.
            android.view.WindowInsetsController bars = row.getWindowInsetsController();
            if (bars == null) return;
            bars.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(android.view.WindowInsets.Type.systemBars());
        });
    }

    public static void install(Window window) {
        View decor = window.getDecorView();
        hide(window);
        // The first request may run before the window has an insets controller.
        decor.post(() -> {
            if (decor.isAttachedToWindow() && decor.hasWindowFocus()) hide(window);
        });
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
