// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import ru.playsoftware.j2meloader.R;

/** The same palette as the Modern home screen, without changing menu placement or input. */
public final class ModernPopup {
    private final float density;
    private final int base, card, ink, secondary, accent, focus, stroke;
    private final boolean midnight, porcelain, highContrast;

    public static ModernPopup forContext(Context context) {
        return "modern".equals(InterfaceLayout.selected(context)) ? new ModernPopup(context) : null;
    }

    public ModernPopup(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        String palette = AppPalette.selected(c);
        highContrast = "contrast".equals(palette);
        midnight = "midnight".equals(palette);
        porcelain = "porcelain".equals(palette);
        ink = AppPalette.color(c, R.color.text_primary);
        secondary = AppPalette.color(c, R.color.text_secondary);
        base = AppPalette.color(c, R.color.background);
        int panel = AppPalette.color(c, R.color.config_card);
        // A custom accent can be indistinguishable from the current background.
        accent = readable(AppPalette.modernAccent(c), panel, 3);
        card = mix(panel, ink, midnight || porcelain ? 0 : .035f);
        stroke = mix(card, ink, highContrast ? .43f : .11f);
        focus = mix(panel, accent, highContrast ? .08f : .18f);
    }

    private int dp(float n) { return Math.round(density * n); }
    private static int mix(int a, int b, float t) { return ColorUtils.blendARGB(a, b, t); }
    private int readable(int color, int background, double contrast) {
        return ColorUtils.calculateContrast(color, background) >= contrast ? color : ink;
    }

    private GradientDrawable surface(int top, int bottom, int radius, int border, int width) {
        GradientDrawable face = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{top, bottom});
        face.setCornerRadius(dp(radius));
        if (width != 0) face.setStroke(width, border);
        return face;
    }

    public GradientDrawable panel() {
        int fill = highContrast ? base : mix(base, accent, midnight ? .04f : .08f);
        return surface(fill, fill, 22, mix(fill, ink, highContrast ? .55f : .12f), dp(1));
    }

    public int dividerColor() { return mix(base, ink, highContrast ? .5f : .19f); }

    public void heading(TextView title) {
        title.setTextColor(ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
    }

    public int accent() { return accent; }

    public void swatch(View view, int color) {
        // Keep the sample color intact in both controller and touch states.
        StateListDrawable states = new StateListDrawable();
        for (int state : new int[]{android.R.attr.state_focused, android.R.attr.state_pressed}) {
            states.addState(new int[]{state}, surface(color, color, 10, ink, dp(2)));
        }
        states.addState(new int[0], surface(color, color, 10, stroke, 1));
        view.setStateListAnimator(null);
        view.setBackgroundTintList(null);
        view.setDefaultFocusHighlightEnabled(false);
        view.setBackground(new InsetDrawable(states, dp(3), dp(5), dp(3), dp(5)));
    }

    public void navigation(android.widget.ImageButton button) {
        control(button, false, true);
        button.setImageTintList(ColorStateList.valueOf(secondary));
    }

    private Drawable highlight(int fill) {
        return surface(fill, fill, 12, readable(accent, fill, 3), dp(highContrast ? 2 : 1));
    }

    /** Keep artwork and text on the page until a row is pressed or focused. */
    public void row(View view) {
        row(view, new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
    }

    public void row(View view, Drawable rest) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, highlight(mix(focus, accent, .10f)));
        states.addState(new int[]{android.R.attr.state_focused}, highlight(focus));
        states.addState(new int[0], rest);
        view.setDefaultFocusHighlightEnabled(false);
        view.setBackground(states);
    }

    /** A constant footprint for mixed artwork, without an opaque tile beneath it. */
    public void gameCard(View view) {
        if (ColorUtils.calculateLuminance(base) < .4) {
            row(view);
            return;
        }
        int line = mix(base, ink, highContrast ? .55f : .21f);
        row(view, surface(Color.TRANSPARENT, Color.TRANSPARENT, 12, line, Math.max(1, dp(.8f))));
    }

    public Drawable listSelector() {
        return highlight(focus);
    }

    public void listAction(TextView button, boolean primary) {
        control(button, false, true);
        button.setTextColor(ink);
        button.setTypeface(Typeface.create(primary ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        button.setTextSize(16);
        button.setCompoundDrawableTintList(new ColorStateList(new int[][]{
                {android.R.attr.state_focused}, {android.R.attr.state_pressed},
                {android.R.attr.state_selected}, {}},
                new int[]{readable(accent, focus, 3), readable(accent, focus, 3),
                        accent, readable(secondary, base, 3)}));
    }

    public void control(View view, boolean primary, boolean quiet) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},
                quiet ? new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT) : surface(card, card, 12, 0, 0));
        states.addState(new int[]{android.R.attr.state_pressed}, highlight(mix(focus, accent, .10f)));
        states.addState(new int[]{android.R.attr.state_focused}, highlight(focus));
        states.addState(new int[]{android.R.attr.state_selected},
                surface(mix(card, accent, .13f), card, 12, mix(card, accent, .52f), Math.max(1, dp(1))));
        int fill = primary ? mix(card, accent, .14f) : card;
        Drawable rest = quiet ? new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                : surface(fill, mix(fill, base, .12f), 12, primary ? mix(card, accent, .45f) : stroke, 1);
        states.addState(new int[0], rest);
        view.setBackgroundTintList(null);
        view.setStateListAnimator(null);
        view.setDefaultFocusHighlightEnabled(false);
        view.setElevation(0);
        view.setBackground(states);
    }

    public void action(TextView button, boolean primary) {
        control(button, primary, !primary);
        button.setTextColor(ink);
        if (primary) button.setTypeface(Typeface.DEFAULT_BOLD);
    }

    /** Solid call to action with a distinct focus ring even in high contrast. */
    public void primary(TextView button) {
        action(button, true);
        int foreground = ColorUtils.calculateContrast(Color.BLACK, accent) >= 4.5 ? Color.BLACK : Color.WHITE;
        StateListDrawable states = new StateListDrawable();
        for (int state : new int[]{android.R.attr.state_pressed, android.R.attr.state_focused}) {
            states.addState(new int[]{state}, surface(accent, accent, 12, foreground, dp(2)));
        }
        states.addState(new int[0], surface(accent, accent, 12, 0, 0));
        button.setTextColor(foreground);
        button.setBackground(states);
    }

    public void field(android.widget.EditText input) {
        control(input, false, false);
        input.setTextColor(ink);
        input.setHintTextColor(readable(secondary, card, 4.5));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
    }

    public void slider(android.widget.SeekBar slider) {
        slider.setForeground(null);
        control(slider, false, true);
        slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setThumbTintList(ColorStateList.valueOf(accent));
    }

    public void toggle(android.widget.Switch toggle) {
        toggle.setForeground(null);
        control(toggle, false, true);
        toggle.setThumbTintList(checkedColors(accent, secondary));
        toggle.setTrackTintList(checkedColors(mix(base, accent, .36f), mix(base, ink, .18f)));
    }

    private ColorStateList checkedColors(int on, int off) {
        return new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{on, off});
    }

    public void choice(TextView label, boolean dropdown) {
        label.setTextColor(ink);
        if (dropdown) {
            StateListDrawable item = new StateListDrawable();
            for (int state : new int[]{android.R.attr.state_selected, android.R.attr.state_pressed,
                    android.R.attr.state_activated, android.R.attr.state_focused})
                item.addState(new int[]{state}, highlight(focus));
            item.addState(new int[0], new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            label.setBackground(item);
        } else label.setBackground(null);
    }

    private static int outline(int id) {
        if (id == android.R.drawable.ic_media_play) return R.drawable.ic_popup_play;
        if (id == android.R.drawable.ic_menu_close_clear_cancel) return R.drawable.ic_popup_exit;
        if (id == android.R.drawable.ic_media_previous) return R.drawable.ic_popup_back;
        if (id == android.R.drawable.ic_menu_myplaces) return R.drawable.ic_menu_account;
        if (id == android.R.drawable.ic_dialog_email) return R.drawable.ic_library_messages_square;
        if (id == android.R.drawable.ic_menu_share) return R.drawable.ic_popup_share;
        if (id == android.R.drawable.ic_popup_sync) return R.drawable.ic_theme_update;
        if (id == R.drawable.ic_check) return R.drawable.ic_theme_check;
        if (id == R.drawable.ic_setting_folder) return R.drawable.ic_menu_folder;
        if (id == R.drawable.ic_add_white) return R.drawable.ic_library_plus;
        if (id == R.drawable.ic_baseline_tune_24) return R.drawable.ic_popup_settings;
        if (id == R.drawable.ic_quick_size) return R.drawable.ic_popup_display;
        if (id == R.drawable.ic_action_keyboard) return R.drawable.ic_popup_controls;
        return id;
    }

    public Drawable icon(Context c, int id) {
        int glyph = outline(id);
        Drawable icon = c.getDrawable(glyph).mutate();
        int tint = accent;
        if (!midnight && (glyph == R.drawable.ic_popup_display || glyph == R.drawable.ic_menu_folder))
            tint = AppPalette.color(c, R.color.phone_cyan);
        if (!midnight && (glyph == R.drawable.ic_popup_controls || glyph == R.drawable.ic_library_plus))
            tint = AppPalette.color(c, R.color.phone_green);
        tint = readable(tint, card, 3);
        icon.setTint(tint);
        if (porcelain && glyph != R.drawable.ic_theme_check) {
            int fill = mix(card, tint, .12f);
            icon = new LayerDrawable(new Drawable[]{surface(fill, fill, 9, 0, 0), new InsetDrawable(icon, dp(5))});
        }
        int size = dp(porcelain ? 30 : 22);
        icon.setBounds(0, 0, size, size);
        return icon;
    }
}
