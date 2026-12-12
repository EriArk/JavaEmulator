/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.view.KeyEvent;
import android.view.Window;
import android.widget.Button;
import androidx.appcompat.app.AlertDialog;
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
        ModernPopup popup = ModernPopup.forContext(context);
        if (window == null || popup == null) return dialog;

        float dp = context.getResources().getDisplayMetrics().density;
        window.setBackgroundDrawable(popup.panel());
        window.setDimAmount(.62f);
        // AlertController creates its buttons during show. Preserve the caller's onShow listener.
        window.getDecorView().post(() -> {
            android.widget.TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            if (title != null) popup.heading(title);
            android.widget.TextView message = dialog.findViewById(android.R.id.message);
            if (message != null) message.setTextColor(AppPalette.color(context, R.color.text_primary));
            android.view.View buttons = dialog.findViewById(androidx.appcompat.R.id.buttonPanel);
            if (buttons != null) {
                int space = Math.round(8 * dp);
                buttons.setPadding(space, space, space, space);
            }
            for (int id : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
                Button button = dialog.getButton(id);
                if (button == null || button.getVisibility() != android.view.View.VISIBLE) continue;
                popup.action(button, id == AlertDialog.BUTTON_POSITIVE);
                if (button.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                    android.view.ViewGroup.MarginLayoutParams lp =
                            (android.view.ViewGroup.MarginLayoutParams) button.getLayoutParams();
                    lp.setMarginStart(Math.round(3 * dp));
                    lp.setMarginEnd(Math.round(3 * dp));
                    button.setLayoutParams(lp);
                }
                button.setAllCaps(false);
                button.setMinHeight(Math.round(44 * dp));
                int pad = Math.round(12 * dp);
                button.setPadding(pad, pad / 2, pad, pad / 2);
            }
        });
        return dialog;
    }
}
