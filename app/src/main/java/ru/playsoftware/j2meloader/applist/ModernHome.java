// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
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
    private static final class TileRow extends LinearLayout {
        TileRow(Context context) { super(context); }
    }
    private TileRow row;
    private LinearLayout shelfStrip;
    void startShelfStrip() {
        HorizontalScrollView scroll = new HorizontalScrollView(getContext()) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                // Measure the visible strip, including after a rotation or a split-screen resize.
                LinearLayout strip = (LinearLayout) getChildAt(0);
                int available = MeasureSpec.getSize(widthSpec);
                int slots = Math.max(2, Math.min(6, available / dp(106)));
                int width = Math.max(dp(86), Math.min(dp(160), available / slots));
                for (int i = 0; i < strip.getChildCount(); i++)
                    strip.getChildAt(i).getLayoutParams().width = width;
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFocusable(false);
        shelfStrip = new LinearLayout(getContext());
        scroll.addView(shelfStrip);
        content.addView(scroll);
    }
    void endShelfStrip() { shelfStrip = null; }
    void toolbarAction(View view) {
        interactive(view, shape(android.graphics.Color.TRANSPARENT, 0, 0), accent());
    }

    void shelfTab(View tab) {
        StateListDrawable rest = new StateListDrawable();
        Drawable selected = shape(mix(color(R.color.config_card), accent(), fineLines ? .11f : .18f), 0, 0);
        if (midnight) {
            android.graphics.drawable.LayerDrawable mark = new android.graphics.drawable.LayerDrawable(
                    new Drawable[]{shape(accent(), 0, 0)});
            mark.setLayerSize(0, dp(46), dp(2));
            mark.setLayerGravity(0, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            selected = mark;
        }
        rest.addState(new int[]{android.R.attr.state_selected}, selected);
        rest.addState(new int[0], shape(Color.TRANSPARENT, 0, 0));
        interactive(tab, rest, accent());
    }

    private int column;
    private int columns;
    private final int maxColumns;
    private final boolean midnight, porcelain, fineLines, dark;
    private GradientDrawable lastEntry;
    private View lastLink;

    ModernHome(Context context) {
        this(context, 6);
    }
    ModernHome(Context context, int maxColumns) {
        super(context);
        this.maxColumns = maxColumns;
        String palette = AppPalette.selected(context);
        midnight = "midnight".equals(palette);
        porcelain = "porcelain".equals(palette);
        fineLines = midnight || porcelain || "lavender".equals(palette);
        dark = ColorUtils.calculateLuminance(color(R.color.background)) < .4;
        setFillViewport(true);
        setFocusable(false);
        int width = getResources().getConfiguration().screenWidthDp;
        columns = columnsFor(width);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int gutter = dp(gutter(width));
        content.setPadding(gutter, dp(6), gutter, dp(16));
        addView(content);
        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) {
                if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return;
                content.setAlpha(.65f);
                content.setTranslationY(dp(5));
                content.animate().translationY(0).alpha(1).setDuration(160).start();
            }
            public void onViewDetachedFromWindow(View view) {
                content.animate().cancel();
                content.setAlpha(1);
                content.setTranslationY(0);
            }
        });
    }

    static int gutter(float widthDp) {
        return Math.max(14, Math.min(32, Math.round(widthDp * .036f)));
    }

    private int columnsFor(float widthDp) {
        float width = widthDp / getResources().getConfiguration().fontScale;
        return Math.min(maxColumns, width >= 600 ? 6 : width >= 300 ? 3 : 2);
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0) {
            int side = dp(gutter(w / getResources().getDisplayMetrics().density));
            content.setPadding(side, dp(6), side, dp(16));
            post(this::resizeGrid);
        }
    }
    private void resizeGrid() {
        int next = columnsFor(getWidth() / getResources().getDisplayMetrics().density);
        if (getWidth() == 0 || next == columns) return;
        columns = next;
        View focused = findFocus();
        for (int i = 0; i < content.getChildCount();) {
            if (!(content.getChildAt(i) instanceof TileRow)) { i++; continue; }
            java.util.ArrayList<View> tiles = new java.util.ArrayList<>();
            while (content.getChildAt(i) instanceof TileRow) {
                TileRow old = (TileRow) content.getChildAt(i);
                while (old.getChildCount() > 0) {
                    tiles.add(old.getChildAt(0));
                    old.removeViewAt(0);
                }
                content.removeViewAt(i);
            }
            column = 0;
            for (View tile : tiles) {
                if (column == 0) content.addView(newRow(), i++);
                row.addView(tile);
                column = (column + 1) % columns;
            }
        }
        if (focused != null && focused.isAttachedToWindow()) focused.requestFocus();
    }
    private TileRow newRow() {
        row = new TileRow(getContext());
        row.setWeightSum(columns);
        return row;
    }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private int color(int id) { return AppPalette.color(getContext(), id); }
    private int accent() {
        return accent(getContext());
    }
    static int accent(Context context) {
        return AppPalette.modernAccent(context);
    }
    private GradientDrawable shape(int fill, int border, int width) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(12)); shape.setColor(fill); shape.setStroke(dp(width), border);
        return shape;
    }
    private static int mix(int base, int tint, float ratio) {
        return ColorUtils.blendARGB(base, tint, ratio);
    }
    private GradientDrawable surface(int top, int bottom, int border) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bottom});
        d.setCornerRadius(dp(fineLines ? 12 : 10));
        d.setStroke(fineLines ? 1 : dp(1), border);
        return d;
    }
    private void interactive(View view, Drawable normal, int tone) {
        int focus = mix(color(R.color.config_card), tone, .42f);
        StateListDrawable states = new StateListDrawable();
        for (int state : new int[]{android.R.attr.state_focused, android.R.attr.state_pressed})
            states.addState(new int[]{state}, fineLines ? focusedCard() : shape(focus, accent(), 2));
        states.addState(new int[0], normal);
        view.setBackground(states);
        view.setDefaultFocusHighlightEnabled(false);
        if (fineLines) return; // Keep the outline within the scroll viewport.
        view.setOnFocusChangeListener((target, focused) -> {
            if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
                target.setScaleX(1); target.setScaleY(1); return;
            }
            float scale = focused ? 1.018f : 1f;
            target.animate().scaleX(scale).scaleY(scale).setDuration(130).start();
        });
    }
    private GradientDrawable focusedCard() {
        int focus = color(R.color.focus_surface);
        GradientDrawable card = surface(focus, mix(focus, color(R.color.config_card), .32f), accent());
        card.setStroke(Math.max(1, Math.round(dp(3) / 2f)), accent());
        return card;
    }

    private void card(View view, int tone, float strength) {
        int base = color(R.color.config_card);
        if (fineLines) {
            int stroke = color(R.color.config_card_stroke);
            GradientDrawable normal = surface(mix(base, tone, midnight || porcelain ? 0 : strength * .36f),
                    mix(base, color(R.color.background), porcelain ? .16f : .28f),
                    mix(base, stroke, midnight ? .12f : .45f));
            interactive(view, normal, tone);
            if (porcelain) view.setElevation(dp(1));
            return;
        }
        interactive(view, surface(mix(base, tone, strength), mix(base, tone, .10f),
                mix(base, tone, .16f)), tone);
    }
    private TextView text(String value, int sp, boolean bold) {
        TextView label = new TextView(getContext());
        label.setText(value); label.setTextSize(sp); label.setTextColor(color(R.color.text_primary));
        if (bold) label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return label;
    }
    TextView museumLink(Runnable open) {
        return modeLink(R.string.abyss_museum, R.drawable.ic_modern_museum, open);
    }
    private TextView modeLink(int label, int glyph, Runnable open) {
        TextView link = text(getContext().getString(label), 14, true);
        link.setContentDescription(link.getText());
        link.setTooltipText(link.getText());
        link.setGravity(Gravity.CENTER);
        link.setTextColor(accent());
        link.setPadding(dp(10), 0, dp(10), 0);
        Drawable icon = getContext().getDrawable(glyph).mutate();
        icon.setTint(accent());
        icon.setBounds(0, 0, dp(22), dp(22));
        link.setCompoundDrawablesRelative(icon, null, null, null);
        link.setCompoundDrawablePadding(dp(4));
        toolbarAction(link);
        link.setFocusable(true);
        link.setOnClickListener(v -> open.run());
        return link;
    }

    static int actionSize(float width) {
        return width < 350 ? 40 : width < 390 ? 44 : 48;
    }

    LinearLayout browsingHeader(TextView title, boolean museum, Runnable search,
                                java.util.function.IntConsumer navigate) {
        Context context = getContext();
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int width = getResources().getConfiguration().screenWidthDp;
        bar.setPadding(dp(gutter(width) + 4), dp(4), dp(12), 0);
        title.setMaxLines(2);
        title.setAutoSizeTextTypeUniformWithConfiguration(13, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        if (museum) {
            TextView library = modeLink(R.string.system_library, R.drawable.ic_modern_pad,
                    () -> navigate.accept(R.string.system_library));
            if (width / getResources().getConfiguration().fontScale < 510) {
                library.setText("");
                library.setCompoundDrawablePadding(0);
            }
            bar.addView(library, -2, dp(44));
        }
        int[] actions = {R.id.library_search_toggle, R.id.rail_add_game, R.id.library_social, R.id.library_menu};
        int[] icons = {R.drawable.ic_library_search, R.drawable.ic_library_plus,
                R.drawable.ic_library_messages_square, R.drawable.ic_library_ellipsis_vertical};
        int[] labels = {R.string.search, R.string.library_add_game, R.string.social_title, R.string.library_menu_title};
        int size = dp(actionSize(width));
        for (int i = 0; i < actions.length; i++) {
            ImageButton button = new ImageButton(context);
            button.setId(actions[i]);
            button.setContentDescription(context.getString(labels[i]));
            button.setTooltipText(button.getContentDescription());
            button.setImageResource(icons[i]);
            button.setColorFilter(color(R.color.text_primary));
            button.setScaleType(ImageView.ScaleType.CENTER);
            button.setPadding(0, 0, 0, 0);
            button.setBackgroundTintList(null);
            button.setDefaultFocusHighlightEnabled(false);
            toolbarAction(button);
            button.setOnClickListener(v -> {
                if (v.getId() == R.id.library_search_toggle) search.run();
                else navigate.accept(v.getId());
            });
            bar.addView(button, size, dp(48));
        }
        return bar;
    }

    LinearLayout museumNavigation(int selected, java.util.function.IntConsumer navigate) {
        return destinations(selected, navigate, R.string.museum_halls, R.drawable.ic_modern_museum,
                R.string.museum_tours, R.drawable.ic_modern_book);
    }

    LinearLayout libraryNavigation(int selected, java.util.function.IntConsumer navigate) {
        return destinations(selected, navigate, R.string.platform_launcher, R.drawable.ic_library_layout_grid,
                R.string.library_favorites, R.drawable.ic_modern_favorite);
    }

    private LinearLayout destinations(int selected, java.util.function.IntConsumer navigate,
                                      int second, int secondIcon, int third, int thirdIcon) {
        LinearLayout bar = navigation();
        int[] labels = {R.string.modern_home, second, third, R.string.abyss_archive};
        int[] icons = {R.drawable.ic_modern_home, secondIcon, thirdIcon, R.drawable.ic_setting_folder};
        for (int i = 0; i < labels.length; i++) {
            int label = labels[i];
            destination(bar, label, icons[i], label == selected, () -> navigate.accept(label));
        }
        return bar;
    }

    LinearLayout navigation() {
        LinearLayout bar = new LinearLayout(getContext());
        bar.setBackgroundColor(fineLines ? color(R.color.config_card) : mix(color(R.color.background), accent(), .055f));
        bar.setPadding(dp(3), dp(2), dp(3), dp(2));
        return bar;
    }
    void destination(LinearLayout bar, int label, int glyph, boolean current, Runnable open) {
        LinearLayout tab = new LinearLayout(getContext());
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        int ink = color(R.color.text_primary);
        ImageView icon = image(glyph, null);
        icon.setColorFilter(ink);
        tab.addView(icon, dp(18), dp(18));
        TextView caption = text(getContext().getString(label), 12, current);
        caption.setGravity(Gravity.CENTER); caption.setTextColor(ink);
        caption.setMaxLines(2); caption.setEllipsize(TextUtils.TruncateAt.END);
        tab.addView(caption, -1, -2);
        tab.setMinimumHeight(dp(44)); tab.setTag(label);
        tab.setContentDescription(caption.getText()); tab.setFocusable(true);
        shelfTab(tab);
        styleDestination(tab, current);
        tab.setOnClickListener(v -> open.run());
        bar.addView(tab, new LinearLayout.LayoutParams(0, -1, 1));
    }
    private void styleDestination(LinearLayout tab, boolean active) {
        tab.setSelected(active);
        int ink = active ? accent() : color(fineLines ? R.color.text_secondary : R.color.text_primary);
        ((ImageView) tab.getChildAt(0)).setColorFilter(ink);
        TextView label = (TextView) tab.getChildAt(1);
        label.setTextColor(ink);
        label.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
    }
    void selectDestination(LinearLayout bar, int label) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            LinearLayout tab = (LinearLayout) bar.getChildAt(i);
            boolean active = Integer.valueOf(label).equals(tab.getTag());
            if (tab.isSelected() != active) styleDestination(tab, active);
        }
    }
    void clear() { content.removeAllViews(); column = 0; lastEntry = null; lastLink = null; }
    void section(int title, Runnable all) {
        column = 0;
        LinearLayout bar = new LinearLayout(getContext());
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(3), dp(3), dp(3), dp(2));
        bar.addView(text(getContext().getString(title), 17, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (all != null) {
            Button see = new Button(getContext(), null, android.R.attr.borderlessButtonStyle);
            see.setAllCaps(false); see.setText(R.string.library_all_generations); see.setTextColor(accent());
            see.setContentDescription(getContext().getString(title) + " · " + see.getText());
            toolbarAction(see);
            see.setOnClickListener(v -> all.run()); bar.addView(see);
        }
        content.addView(bar);
    }
    void resumeGame(String title, String platform, long elapsed, Bitmap frame, int icon, Runnable open) {
        column = 0;
        LinearLayout link = new LinearLayout(getContext());
        link.setGravity(Gravity.CENTER_VERTICAL);
        card(link, accent(), .23f);
        link.setPadding(dp(8), dp(6), dp(12), dp(6));
        ImageView shot = image(icon, frame);
        shot.setBackground(shape(mix(color(R.color.background),accent(),.06f),0,0));
        shot.setClipToOutline(true);
        link.addView(shot, dp(getResources().getConfiguration().screenWidthDp < 380 ? 80 : 108), dp(68));
        LinearLayout copy = new LinearLayout(getContext());
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp(12),0,dp(6),0);
        String resume = getContext().getString(R.string.resume_last_game);
        TextView heading = text(resume, 13, true);
        heading.setTextColor(accent());
        copy.addView(heading);
        TextView name = text(title, 17, true);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(name);
        String detail = platform + (elapsed < 1000 ? "" : "  ·  " + android.text.format.DateUtils.formatElapsedTime(elapsed/1000));
        copy.addView(text(detail, 12, false));
        link.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        TextView play = text("▶", 21, false);
        play.setTextColor(accent());
        link.addView(play);
        link.setContentDescription(resume + " · " + title + " · " + detail);
        link.setFocusable(true);
        link.setOnClickListener(v -> open.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        content.addView(link, params);
    }

    View entry(String title, String detail, int art, int tint, Runnable action) {
        column = 0;
        LinearLayout link = new LinearLayout(getContext());
        link.setGravity(Gravity.CENTER_VERTICAL);
        if (midnight) {
            // Join only consecutive rows. A recommendation shelf starts a new group.
            boolean join = lastLink != null && content.getChildAt(content.getChildCount() - 1) == lastLink;
            if (join) lastEntry.setCornerRadii(corners(lastEntry.getCornerRadii()[0], 0));
            lastEntry = shape(color(R.color.config_card), 0, 0);
            lastEntry.setCornerRadii(corners(join ? 0 : dp(12), dp(12)));
            lastLink = link;
            interactive(link, lastEntry, accent());
        } else card(link, accent(), .16f);
        link.setPadding(dp(12), dp(7), dp(10), dp(7)); link.setMinimumHeight(dp(50));
        ImageView symbol = image(art, null);
        if (fineLines) {
            tint = entryInk(art);
            int pad = dp(porcelain ? 5 : 3);
            symbol.setPadding(pad, pad, pad, pad);
            if (porcelain) symbol.setBackground(shape(mix(color(R.color.config_card), tint, .13f), 0, 0));
        }
        if (tint != 0) symbol.setColorFilter(tint);
        link.addView(symbol, dp(31), dp(31));
        LinearLayout copy = new LinearLayout(getContext());
        copy.setPadding(dp(10), 0, dp(6), 0); copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(text(title, 15, true));
        if (!detail.isEmpty()) {
            TextView summary = text(detail, 12, false);
            if (fineLines) summary.setTextColor(color(R.color.text_secondary));
            copy.addView(summary);
        }
        link.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (fineLines) {
            ImageView arrow = image(R.drawable.ic_theme_arrow, null);
            arrow.setColorFilter(color(R.color.text_secondary));
            link.addView(arrow, dp(16), dp(16));
        } else {
            TextView arrow = text("›", 23, false);
            arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            link.addView(arrow);
        }
        link.setFocusable(true); link.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        if (midnight) {
            lp.setMargins(0, 1, 0, 0);
            link.setMinimumHeight(dp(54));
        } else lp.setMargins(0, dp(2), 0, dp(2));
        content.addView(link, lp);
        return link;
    }
    private static float[] corners(float top, float bottom) {
        return new float[]{top, top, top, top, bottom, bottom, bottom, bottom};
    }

    private int entryInk(int art) {
        if (art == R.drawable.ic_modern_pad) return accent();
        if (midnight) return color(R.color.phone_cyan);
        if (art == R.drawable.ic_modern_chip) return color(R.color.phone_green);
        if (art == R.drawable.ic_modern_museum) return dark ? 0xffffc875 : 0xff9c470d;
        return color(R.color.phone_cyan);
    }

    private int outline(int art) {
        if (art == R.drawable.ic_modern_pad) return R.drawable.ic_theme_pad;
        if (art == R.drawable.ic_modern_chip) return R.drawable.ic_theme_chip;
        if (art == R.drawable.ic_modern_museum) return R.drawable.ic_theme_museum;
        if (art == R.drawable.ic_modern_update) return R.drawable.ic_theme_update;
        if (art == R.drawable.ic_library_layout_grid) return R.drawable.ic_theme_grid;
        if (art == android.R.drawable.stat_sys_download) return R.drawable.ic_theme_download;
        if (art == R.drawable.ic_check) return R.drawable.ic_theme_check;
        return art;
    }

    private ImageView image(int art, Bitmap bitmap) {
        ImageView view = new ImageView(getContext());
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (bitmap != null) view.setImageBitmap(bitmap); else if (art != 0) view.setImageResource(fineLines ? outline(art) : art);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }
    View tile(String title, int art, Bitmap bitmap, Runnable action) {
        return tile(title, art, bitmap, accent(), false, action);
    }
    View tile(String title, int art, Bitmap bitmap, int tone, boolean cover, Runnable action) {
        if (shelfStrip == null && column == 0) {
            content.addView(newRow());
        }
        LinearLayout tile = new LinearLayout(getContext());
        tile.setOrientation(LinearLayout.VERTICAL); tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(5), dp(5), dp(5), dp(5));
        if (shelfStrip != null) interactive(tile, shape(Color.TRANSPARENT, 0, 0), tone);
        else card(tile, tone, .08f);
        ImageView illustration = image(art, bitmap);
        if (bitmap == null && art == R.drawable.ic_library_plus) illustration.setColorFilter(accent());
        tile.addView(illustration, -1, dp(cover ? 76 : 58));
        // Give compact covers a natural break in long mixed-case game names.
        String label = cover ? title.replaceAll("(?<=[a-z])(?=[A-Z])", "\u200b") : title;
        TextView caption = text(label, cover ? 13 : 14, true);
        caption.setGravity(cover ? Gravity.START : Gravity.CENTER); caption.setMaxLines(2); caption.setMinLines(shelfStrip == null ? 2 : 1);
        caption.setEllipsize(TextUtils.TruncateAt.END); tile.addView(caption, -1, -2);
        tile.setContentDescription(title); tile.setFocusable(true); tile.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (shelfStrip != null) {
            shelfStrip.addView(tile, new LinearLayout.LayoutParams(dp(106), -2));
            return tile;
        }
        lp.setMargins(dp(2), dp(2), dp(2), dp(2)); row.addView(tile, lp);
        column = (column + 1) % columns;
        return tile;
    }
}
