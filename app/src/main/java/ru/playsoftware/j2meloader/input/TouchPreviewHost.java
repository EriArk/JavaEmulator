// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Rect;
import android.view.View;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.ui.GameArea;

/** Dimensions in game pixels. The editor dialog may have different insets from the game. */
final class TouchPreviewHost {
    private final View window, game;
    private final GameChrome.SessionColumn column;
    private final GameArea.Calibration calibration;
    private final ProfileModel profile;

    TouchPreviewHost(Context context, View fallback, ProfileModel profile) {
        this.profile = profile;
        while (context instanceof ContextWrapper && !(context instanceof Activity))
            context = ((ContextWrapper) context).getBaseContext();
        window = context instanceof Activity ? ((Activity) context).getWindow().getDecorView() : fallback;
        View handle = window.findViewById(R.id.game_controls_handle);
        game = handle != null && handle.getParent() instanceof View ? (View) handle.getParent() : null;
        column = game != null && game.getParent() instanceof GameChrome.SessionColumn
                ? (GameChrome.SessionColumn) game.getParent() : null;
        calibration = new GameArea.Calibration(context);
    }

    void configure(TouchDeck preview) {
        if (column != null || game == null && profile.platformControls == null)
            preview.attachCompactBar();
        if (column != null && column.keypad != null)
            preview.previewLayer(column.keypad.digitsOpen());
    }

    Rect measure(boolean landscape, boolean compact) {
        int w = window.getWidth(), h = window.getHeight();
        if (w <= 0 || h <= 0) {
            android.util.DisplayMetrics m = window.getResources().getDisplayMetrics();
            w = m.widthPixels;
            h = m.heightPixels;
        }
        boolean rotate = w != h && (w > h) != landscape;
        boolean dock = compact && profile.dockGameBar;
        if (!rotate && game != null && game.getWidth() > 0 && game.getHeight() > 0) {
            View surface = game.findViewById(R.id.displayable_container);
            if (surface == null || surface.getWidth() <= 0 || surface.getHeight() <= 0) surface = game;
            int height = surface.getHeight();
            // The measured session already excludes the current dock. Only apply a draft change.
            if (column != null && column.getHeight() > 0) {
                int currentDock = column.getHeight() - game.getHeight();
                if (!dock) height += currentDock;
                else if (currentDock == 0)
                    height -= GameChrome.dockHeight(column, Math.round(GameChrome.safeBounds(column).top));
            }
            return new Rect(0, 0, surface.getWidth(), Math.max(1, height));
        }
        Rect area = calibration.area(landscape, rotate ? h : w, rotate ? w : h);
        if (dock) {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(window);
            // Settings can report transient system bars while the dialog opens.
            // Only the physical cutout survives entry into immersive gameplay.
            int top = insets == null || rotate ? 0 : insets.getInsets(WindowInsetsCompat.Type.displayCutout()).top;
            area.top += GameChrome.dockHeight(window, Math.max(0, top - area.top));
        }
        return new Rect(0, 0, Math.max(1, area.width()), Math.max(1, area.height()));
    }
}
