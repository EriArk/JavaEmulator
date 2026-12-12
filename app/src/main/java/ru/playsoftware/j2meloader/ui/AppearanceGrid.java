// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.R;

/** Modern appearance choices. Focus shows the cursor, the tick shows the saved value. */
final class AppearanceGrid extends LinearLayout {
    private final float density = getResources().getDisplayMetrics().density;
    private final int ink = color(R.color.text_primary);
    private final int accent = color(R.color.accent);
    private int dp(int n) { return Math.round(n * density); }
    private int color(int id) { return AppPalette.color(getContext(), id); }

    AppearanceGrid(Context c, ListPreference backdrop, java.util.function.Consumer<String> select) {
        super(c);
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView heading = new TextView(c);
        heading.setText(backdrop == null ? c.getString(R.string.settings_visual_style) : backdrop.getTitle());
        heading.setTextColor(ink);
        heading.setTextSize(18);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(dp(6), dp(2), dp(6), dp(8));
        addView(heading);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(c);
        String palette = AppPalette.selected(c);
        String pattern = prefs.getString(MenuBackdrop.KEY, "space");
        int strength = prefs.getInt(MenuBackdrop.INTENSITY, 50);
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        CharSequence[] names = backdrop == null ? getResources().getStringArray(R.array.palette_names) : backdrop.getEntries();
        CharSequence[] values = backdrop == null ? AppPalette.VALUES : backdrop.getEntryValues();
        Configuration config = getResources().getConfiguration();
        int columns = config.screenWidthDp >= 420 * config.fontScale ? 3 : 2;
        LinearLayout row = null;
        for (int i = 0; i < values.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(c);
                row.setWeightSum(columns);
                addView(row, new LayoutParams(-1, -2));
            }
            String value = values[i].toString();
            boolean current = value.equals(backdrop == null ? palette : pattern);
            Context sample = backdrop == null ? AppPalette.preview(c, value, night) : c;
            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(VERTICAL);
            tile.setPadding(dp(6), dp(6), dp(6), dp(6));
            tile.setSelected(current);
            tile.setContentDescription(names[i]);
            tile.setFocusable(true);
            tile.setDefaultFocusHighlightEnabled(false);
            tile.setAccessibilityDelegate(new AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(RadioButton.class.getName());
                    info.setCheckable(true);
                    info.setChecked(host.isSelected());
                }
            });
            StateListDrawable states = new StateListDrawable();
            states.addState(new int[]{android.R.attr.state_pressed}, frame(true));
            states.addState(new int[]{android.R.attr.state_focused}, frame(true));
            states.addState(new int[0], frame(false));
            tile.setBackground(states);
            tile.setOnClickListener(v -> select.accept(value));
            View thumbnail = new Sample(sample, backdrop == null ? pattern : value,
                    backdrop == null ? strength : 80, backdrop == null);
            tile.addView(thumbnail, new LayoutParams(-1, dp(50)));
            TextView label = new TextView(c);
            label.setGravity(Gravity.CENTER);
            label.setTextSize(13);
            label.setText(current ? "✓  " + names[i] : names[i]);
            label.setTextColor(current ? accent : ink);
            if (current) label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setPadding(0, dp(3), 0, 0);
            tile.addView(label, new LayoutParams(-1, -2));
            LayoutParams lp = new LayoutParams(0, -1, 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(tile, lp);
            if (current) tile.setFocusedByDefault(true);
        }
    }

    private GradientDrawable frame(boolean focus) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color(focus ? R.color.focus_surface : R.color.config_card));
        bg.setStroke(focus ? dp(2) : 1, focus ? accent : color(R.color.config_card_stroke));
        bg.setCornerRadius(dp(12));
        return bg;
    }

    private static final class Sample extends View {
        private final MenuBackdrop scene;
        private final boolean drawUI;
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();

        Sample(Context c, String pattern, int strength, boolean drawUI) {
            super(c);
            this.drawUI = drawUI;
            // No drawable callback: rain stays still in the picker.
            scene = new MenuBackdrop(c, pattern, strength);
        }
        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            scene.setBounds(0, 0, w, h);
            clip.reset();
            clip.addRoundRect(0, 0, w, h, h*.14f, h*.14f, Path.Direction.CW);
        }
        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.clipPath(clip);
            scene.draw(canvas);
            if (drawUI) {
                float w = getWidth(), h = getHeight(), r = h*.08f;
                brush.setColor(AppPalette.color(getContext(), R.color.text_primary));
                canvas.drawRoundRect(w*.07f,h*.16f,w*.46f,h*.24f,r,r,brush);
                brush.setColor(AppPalette.color(getContext(), R.color.accent));
                canvas.drawRoundRect(w*.07f,h*.38f,w*.46f,h*.85f,r,r,brush);
                brush.setColor(AppPalette.color(getContext(), R.color.selected_surface));
                canvas.drawRoundRect(w*.51f,h*.38f,w*.93f,h*.85f,r,r,brush);
                brush.setColor(AppPalette.color(getContext(), R.color.text_secondary));
                canvas.drawRoundRect(w*.56f,h*.57f,w*.84f,h*.65f,r,r,brush);
            }
            canvas.restore();
        }
    }
}
