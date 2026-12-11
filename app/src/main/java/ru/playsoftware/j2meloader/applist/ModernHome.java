// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;

/** Scrollable home sections shared by the Library and Museum. */
final class ModernHome extends ScrollView {
    private final LinearLayout content;
    private LinearLayout row;
    private int column;
    private final int columns;
    ModernHome(Context context) {
        super(context);
        setFillViewport(true);
        setFocusable(false);
        int width = getResources().getConfiguration().screenWidthDp;
        float readableWidth = width / getResources().getConfiguration().fontScale;
        columns = readableWidth >= 600 ? 6 : readableWidth >= 318 ? 3 : 2;
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(8), 0, dp(8), dp(12));
        addView(content);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private int color(int id) { return AppPalette.color(getContext(), id); }
    private int accent() {
        if (!"classic".equals(AppPalette.selected(getContext()))) return color(R.color.accent);
        return ColorUtils.calculateLuminance(color(R.color.background)) < .4 ? 0xffc6acff : 0xff604293;
    }
    private GradientDrawable shape(int fill, int border, int width) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(12)); shape.setColor(fill); shape.setStroke(dp(width), border);
        return shape;
    }
    private void style(View v, boolean selected) {
        int accent = accent();
        int base = color(R.color.config_card);
        int fill = ColorUtils.blendARGB(base, accent, selected ? .25f : .08f);
        StateListDrawable states = new StateListDrawable();
        for (int state : new int[]{android.R.attr.state_focused, android.R.attr.state_pressed})
            states.addState(new int[]{state}, shape(ColorUtils.blendARGB(base, accent, .32f), accent, 2));
        states.addState(new int[0], shape(fill, selected ? accent : ColorUtils.blendARGB(base, accent, .35f), 1));
        v.setBackground(states);
        v.setDefaultFocusHighlightEnabled(false);
    }
    private TextView text(String value, int sp, boolean bold) {
        TextView label = new TextView(getContext());
        label.setText(value); label.setTextSize(sp); label.setTextColor(color(R.color.text_primary));
        if (bold) label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return label;
    }
    LinearLayout selector(boolean museum, Runnable change) {
        LinearLayout bar = new LinearLayout(getContext());
        bar.setPadding(dp(8), dp(2), dp(8), dp(2));
        for (int i = 0; i < 2; i++) {
            boolean active = (i == 1) == museum;
            Button tab = new Button(getContext());
            tab.setMinWidth(0); tab.setMinimumWidth(0); tab.setAllCaps(false);
            tab.setText(i == 0 ? R.string.system_library : R.string.abyss_museum);
            tab.setTextColor(color(R.color.text_primary)); tab.setSelected(active);
            tab.setTextSize(15); tab.setPadding(dp(4), 0, dp(4), 0);
            style(tab, active);
            if (!active) tab.setOnClickListener(v -> change.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(2), 0, dp(2), 0); bar.addView(tab, lp);
        }
        return bar;
    }
    void clear() { content.removeAllViews(); column = 0; }
    void section(int title, Runnable all) {
        column = 0;
        LinearLayout bar = new LinearLayout(getContext());
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(3), dp(6), dp(3), dp(4));
        bar.addView(text(getContext().getString(title), 17, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (all != null) {
            Button see = new Button(getContext(), null, android.R.attr.borderlessButtonStyle);
            see.setAllCaps(false); see.setText(R.string.library_all_generations); see.setTextColor(accent());
            see.setContentDescription(getContext().getString(title) + " · " + see.getText());
            see.setOnClickListener(v -> all.run()); bar.addView(see);
        }
        content.addView(bar);
    }
    void feature(String title, String detail, int art, Runnable action) {
        LinearLayout tile = new LinearLayout(getContext());
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(10), dp(10), dp(14), dp(10));
        style(tile, true);
        ImageView img = image(art, null);
        tile.addView(img, dp(106), dp(100));
        LinearLayout copy = new LinearLayout(getContext());
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(text(getContext().getString(R.string.museum_featured), 13, true));
        copy.addView(text(title, 22, true));
        copy.addView(text(detail, 14, false));
        tile.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        tile.setFocusable(true); tile.setOnClickListener(v -> action.run()); content.addView(tile);
    }
    private ImageView image(int art, Bitmap bitmap) {
        ImageView view = new ImageView(getContext());
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (bitmap != null) view.setImageBitmap(bitmap); else if (art != 0) view.setImageResource(art);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }
    View tile(String title, int art, Bitmap bitmap, Runnable action) {
        if (column == 0) {
            row = new LinearLayout(getContext()); content.addView(row);
            row.setWeightSum(columns);
        }
        LinearLayout tile = new LinearLayout(getContext());
        tile.setOrientation(LinearLayout.VERTICAL); tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(5), dp(5), dp(5), dp(5)); style(tile, false);
        tile.addView(image(art, bitmap), -1, dp(52));
        TextView caption = text(title, 14, true);
        caption.setGravity(Gravity.CENTER); caption.setMaxLines(2); caption.setMinLines(2);
        caption.setEllipsize(TextUtils.TruncateAt.END); tile.addView(caption, -1, -2);
        tile.setContentDescription(title); tile.setFocusable(true); tile.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2)); row.addView(tile, lp);
        column = (column + 1) % columns;
        return tile;
    }
}
