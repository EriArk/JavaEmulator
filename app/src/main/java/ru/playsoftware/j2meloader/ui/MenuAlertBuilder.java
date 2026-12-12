/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.KeyEvent;
import android.view.Window;
import android.widget.Button;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import ru.playsoftware.j2meloader.R;

public class MenuAlertBuilder extends AlertDialog.Builder {
    public MenuAlertBuilder(Context context) { super(context); controllerBack(); }
    public MenuAlertBuilder(Context context, int theme) { super(context, theme); controllerBack(); }

    private void controllerBack() {
        if (!"modern".equals(InterfaceLayout.selected(getContext()))) return;
        setOnKeyListener((dialog, key, event) -> {
            if (key != KeyEvent.KEYCODE_BUTTON_B) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled())
                ((AlertDialog) dialog).onBackPressed();
            return true;
        });
    }

    @Override public AlertDialog create() {
        AlertDialog dialog = super.create();
        MenuLayout.watchDialog(dialog);
        Window window = dialog.getWindow();
        Context context = getContext();
        if (window == null || !"modern".equals(InterfaceLayout.selected(context))) return dialog;

        float dp = context.getResources().getDisplayMetrics().density;
        int surface = AppPalette.color(context, R.color.menu_surface);
        int ink = AppPalette.color(context, R.color.text_primary);
        GradientDrawable panel = new GradientDrawable();
        panel.setCornerRadius(16 * dp);
        panel.setColor(surface);
        panel.setStroke(Math.max(1, Math.round(dp)), ColorUtils.blendARGB(surface, ink, .16f));
        window.setBackgroundDrawable(panel);
        window.setDimAmount(.62f);
        // AlertController creates its buttons during show. Preserve the caller's onShow listener.
        window.getDecorView().post(() -> {
            for (int id : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
                Button button = dialog.getButton(id);
                if (button == null || button.getVisibility() != android.view.View.VISIBLE) continue;
                ConsoleSurface.apply(button, ConsoleSurface.Kind.KEY);
                button.setAllCaps(false);
                button.setTextColor(ink);
                button.setMinHeight(Math.round(44 * dp));
                int pad = Math.round(12 * dp);
                button.setPadding(pad, pad / 2, pad, pad / 2);
            }
        });
        return dialog;
    }
}
