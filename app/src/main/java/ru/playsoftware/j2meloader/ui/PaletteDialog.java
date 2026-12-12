package ru.playsoftware.j2meloader.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.R;

public final class PaletteDialog extends Dialog {
    private final Activity activity;
    private final androidx.preference.ListPreference backdrop;
    private final boolean modern;

    public PaletteDialog(Activity activity) { this(activity, null); }

    public PaletteDialog(Activity activity, androidx.preference.ListPreference backdrop) {
        super(activity); this.activity = activity; AppPalette.apply(getContext());
        this.backdrop = backdrop;
        modern = "modern".equals(InterfaceLayout.selected(activity));
    }
    @Override protected void onCreate(Bundle state) {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        super.onCreate(state);
        if (modern) {
            setTitle(backdrop == null ? activity.getString(R.string.settings_visual_style) : backdrop.getTitle());
            ScrollView scroll = new ScrollView(getContext());
            scroll.addView(new AppearanceGrid(getContext(), backdrop, this::select));
            setContentView(scroll);
            return;
        }
        setTitle(R.string.settings_visual_style);
        LinearLayout rows = new LinearLayout(getContext()); rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(12), dp(8), dp(12), dp(12));
        TextView heading = new TextView(getContext()); heading.setText(R.string.settings_visual_style);
        heading.setTextSize(18); heading.setTextColor(AppPalette.color(getContext(), R.color.text_primary));
        heading.setPadding(dp(12),dp(12),dp(12),dp(8));rows.addView(heading);
        int night = getContext().getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        String[] names = getContext().getResources().getStringArray(R.array.palette_names);
        for (int i = 0; i < AppPalette.VALUES.length; i++) {
            final String value = AppPalette.VALUES[i];
            Context palette = AppPalette.preview(getContext(), value, night);
            LinearLayout row = new LinearLayout(palette); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(12), dp(12), dp(12));
            ConsoleSurface.apply(row, ConsoleSurface.Kind.KEY); row.setFocusable(true); row.setClickable(true);
            row.setSelected(value.equals(AppPalette.selected(activity)));
            row.setContentDescription(names[i]);
            row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host,
                        android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(RadioButton.class.getName());
                    info.setCheckable(true); info.setChecked(host.isSelected());
                }
            });
            TextView title = new TextView(palette); title.setText(names[i]);
            title.setTextColor(AppPalette.color(palette, R.color.text_primary)); title.setTextSize(17);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout description = new LinearLayout(palette);
            description.setOrientation(LinearLayout.VERTICAL);
            description.addView(title, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout swatches = new LinearLayout(palette);
            for (int color : new int[]{R.color.accent, R.color.phone_cyan, R.color.text_primary}) {
                View swatch = new View(palette); GradientDrawable shape = new GradientDrawable();
                shape.setColor(AppPalette.color(palette, color)); shape.setCornerRadius(dp(3)); swatch.setBackground(shape);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(28), dp(10)); lp.setMarginEnd(dp(4));
                swatches.addView(swatch, lp);
            }
            LinearLayout.LayoutParams swatchRow = new LinearLayout.LayoutParams(-1, -2); swatchRow.topMargin=dp(8);
            description.addView(swatches, swatchRow);
            row.addView(description, new LinearLayout.LayoutParams(0, -2, 1));
            RadioButton selected = new RadioButton(palette); selected.setClickable(false); selected.setFocusable(false);
            selected.setChecked(value.equals(AppPalette.selected(activity)));
            selected.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            selected.setButtonTintList(android.content.res.ColorStateList.valueOf(AppPalette.color(palette, R.color.accent)));
            row.addView(selected, new LinearLayout.LayoutParams(dp(44), dp(48)));
            row.setOnClickListener(v -> select(value));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(8); rows.addView(row, lp);
        }
        ScrollView scroll = new ScrollView(getContext()); scroll.addView(rows); setContentView(scroll);
    }
    private void select(String value) {
        dismiss();
        if (backdrop != null) {
            if (backdrop.callChangeListener(value)) backdrop.setValue(value);
        } else if (!value.equals(AppPalette.selected(activity))) {
            PreferenceManager.getDefaultSharedPreferences(activity).edit().putString(AppPalette.PREFERENCE, value).apply();
            activity.recreate();
        }
    }

    @Override public void show() {
        super.show();
        MenuLayout.watchDialog(this);
        if (modern) {
            GradientDrawable panel = new GradientDrawable();
            panel.setCornerRadius(dp(18));
            panel.setColor(AppPalette.color(getContext(), R.color.background));
            getWindow().setBackgroundDrawable(panel);
            getWindow().setLayout(Math.min(dp(540), getContext().getResources().getDisplayMetrics().widthPixels - dp(24)),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            return;
        }
        getWindow().setBackgroundDrawable(new ConsoleSurface(getContext(), ConsoleSurface.Kind.PANEL));
        getWindow().setLayout(Math.min(dp(440), getContext().getResources().getDisplayMetrics().widthPixels - dp(24)),
                Math.min(dp(380), getContext().getResources().getDisplayMetrics().heightPixels - dp(48)));
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event.getKeyCode()==android.view.KeyEvent.KEYCODE_BUTTON_B) {
            if (event.getAction()==android.view.KeyEvent.ACTION_UP) dismiss(); return true;
        }
        if (event.getKeyCode()==android.view.KeyEvent.KEYCODE_BUTTON_A && getCurrentFocus()!=null && getCurrentFocus().isClickable()) {
            if (event.getAction()==android.view.KeyEvent.ACTION_UP) getCurrentFocus().performClick(); return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private int dp(int value) { return Math.round(value * getContext().getResources().getDisplayMetrics().density); }
}
