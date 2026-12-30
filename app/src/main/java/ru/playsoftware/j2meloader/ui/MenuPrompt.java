/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import ru.playsoftware.j2meloader.R;

/** Compact prompts shared by profile and control editors. */
public final class MenuPrompt {
    private MenuPrompt() {}

    public interface Submit {
        boolean accept();
    }

    public static void confirm(Context context, String title, String message, Runnable action) {
        TextView body = new TextView(context);
        body.setTextSize(15);
        body.setTextColor(AppPalette.color(context, R.color.text_primary));
        body.setLineSpacing(0, 1.1f);
        body.setText(message);
        show(context, title, body, context.getString(android.R.string.ok), () -> {
            action.run();
            return true;
        });
    }

    public static void show(Context context, String title, View body, String accept, Submit submit) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setTitle(title);
        Window window = dialog.getWindow();
        int accent = AppPalette.color(context, R.color.accent);
        int text = AppPalette.color(context, R.color.text_primary);
        int surface = AppPalette.color(context, R.color.menu_surface);
        int pad = dp(context, 16);
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(surface);
        panel.setCornerRadius(pad);
        panel.setStroke(dp(context, 1), ColorUtils.blendARGB(surface, text, .24f));
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        window.setDimAmount(.60f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        TextView heading = new TextView(context);
        LinearLayout actions = new LinearLayout(context);
        LinearLayout root = new LinearLayout(context) {
            @Override protected void onMeasure(int w, int h) {
                if (body instanceof EditText && MeasureSpec.getMode(h) != MeasureSpec.UNSPECIFIED) {
                    // A square handheld can leave only 108 dp above the keyboard.
                    // Keep the field and both actions visible, then restore the title on dismissal.
                    int available = MeasureSpec.getSize(h);
                    boolean compact = available < dp(context, 170);
                    int gap = Math.min(dp(context, 8), Math.max(0, available - dp(context, 100)) / 3);
                    heading.setVisibility(compact ? GONE : VISIBLE);
                    setPadding(pad, compact ? gap : pad, pad, compact ? gap : dp(context, 10));
                    actions.setPadding(0, compact ? gap : dp(context, 12), 0, 0);
                }
                boolean widePicker = body instanceof ColorChooser && MeasureSpec.getSize(h) < dp(context, 380);
                int width = MeasureSpec.getMode(w) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(w)
                        : Math.min(dp(context, widePicker ? 532 : 400), MeasureSpec.getSize(w) - pad * 2);
                super.onMeasure(MeasureSpec.makeMeasureSpec(Math.max(1, width), MeasureSpec.EXACTLY), h);
            }
        };
        ModernPopup popup = ModernPopup.forContext(context);
        root.setBackground(popup == null ? panel : popup.panel());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, dp(context, 10));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        heading.setAccessibilityHeading(true);
        heading.setText(title);
        heading.setTextSize(19);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setTextColor(text);
        heading.setPadding(0, 0, 0, dp(context, 12));
        content.addView(heading, -1, -2);
        if (body instanceof EditText) {
            if (popup != null) popup.field((EditText) body);
            EditText input = (EditText) body;
            input.setTextColor(text);
            if (input.getHint() == null) input.setHint(title);
            body.setMinimumHeight(dp(context, 48));
        }
        content.addView(body, -1, -2);
        ScrollView scroll = new ScrollView(context);
        scroll.setDefaultFocusHighlightEnabled(false);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1));

        actions.setBaselineAligned(false);
        actions.setPadding(0, dp(context, 12), 0, 0);
        root.addView(actions, -1, -2);
        Button cancel = button(context, android.R.id.button2, context.getString(R.string.game_cancel), text);
        Button ok = button(context, android.R.id.button1, accept,
                ColorUtils.calculateContrast(accent, surface) >= 4.5 ? accent : text);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0, -1, 1);
        if (popup != null) {
            popup.action(cancel, false);
            popup.action(ok, true);
            cancelParams.setMarginEnd(dp(context, 8));
        }
        actions.addView(cancel, cancelParams);
        actions.addView(ok, new LinearLayout.LayoutParams(0, -1, 1));
        boolean confirmation = body instanceof TextView && !(body instanceof EditText) && !body.isFocusable();
        if (confirmation) {
            cancel.setFocusedByDefault(true);
            scroll.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) ->
                    v.setFocusable(v.canScrollVertically(-1) || v.canScrollVertically(1)));
        }
        cancel.setOnClickListener(v -> dialog.cancel());
        ok.setOnClickListener(v -> { if (submit.accept()) dialog.dismiss(); });
        dialog.setOnKeyListener((d, code, event) -> {
            if (confirmation && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0 && !event.isCanceled()) {
                    (code == KeyEvent.KEYCODE_DPAD_RIGHT ? ok : cancel).requestFocusFromTouch();
                }
                return true;
            }
            if (code != KeyEvent.KEYCODE_BUTTON_A && code != KeyEvent.KEYCODE_BUTTON_B) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                View focus = dialog.getCurrentFocus();
                if (code == KeyEvent.KEYCODE_BUTTON_B) dialog.cancel();
                else if (focus != null && focus.isClickable()) focus.performClick();
                else cancel.requestFocusFromTouch();
            }
            return true;
        });
        dialog.setContentView(root);
        window.setGravity(Gravity.CENTER);
        // Floating Android themes can cap a landscape dialog at half the screen before
        // the picker even measures. Reserve the full two-column width on short screens.
        android.content.res.Configuration config = context.getResources().getConfiguration();
        int width = WindowManager.LayoutParams.WRAP_CONTENT;
        if (body instanceof ColorChooser && config.screenHeightDp < 380 && config.screenWidthDp >= 460) {
            width = dp(context, Math.min(532, config.screenWidthDp - 32));
        }
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
        MenuLayout.watchDialog(dialog);
        dialog.show();
        if (body instanceof EditText) body.requestFocus();
        else if (confirmation) {
            // The window can clear a pre-layout focus request when it enters touch mode.
            cancel.post(() -> {
                View focus = dialog.getCurrentFocus();
                if (dialog.isShowing() && (focus == null || focus == scroll)) cancel.requestFocusFromTouch();
            });
        } else if (body instanceof TextView) cancel.requestFocusFromTouch();
    }

    private static Button button(Context context, int id, String label, int color) {
        Button button = new Button(context);
        ConsoleSurface.apply(button, ConsoleSurface.Kind.KEY);
        button.setId(id);
        button.setTextColor(color);
        button.setTextSize(15);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(dp(context, 52));
        int pad = dp(context, 10);
        button.setPadding(pad, pad, pad, pad);
        button.setText(label);
        return button;
    }

    private static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }
}
