// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.settings;

import android.app.Dialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import androidx.preference.*;
import java.util.Locale;
import ru.playsoftware.j2meloader.config.SharedProfiles;
import ru.playsoftware.j2meloader.config.SharedProfileDialog;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.*;

/** Search the active translated preference tree, including nested pages and choice labels. */
final class SettingsSearch {
    private final SettingsActivity host;
    private final PreferenceScreen root;
    private final Dialog dialog;
    private final LinearLayout rows;
    private final ModernPopup style;

    SettingsSearch(SettingsActivity host, SettingsFragment fragment) {
        this.host = host;
        style = ModernPopup.forContext(host);
        root = fragment.getPreferenceScreen();
        dialog = new Dialog(host, android.R.style.Theme_Material_NoActionBar);
        rows = new LinearLayout(host);
        rows.setOrientation(LinearLayout.VERTICAL);
    }

    void show() {
        LinearLayout body = new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        if (style == null) body.setBackgroundColor(AppPalette.color(host, R.color.background));
        else MenuBackdrop.apply(body);
        int pad = host.dp(12);
        body.setPadding(pad,pad,pad,pad);
        EditText field = new EditText(host);
        field.setHint(R.string.find_setting);
        field.setTextColor(AppPalette.color(host, R.color.text_primary));
        field.setHintTextColor(AppPalette.color(host, R.color.text_secondary));
        if (style != null) style.field(field);
        field.setSingleLine();
        field.setMinHeight(host.dp(48));
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        body.addView(field, -1, -2);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(rows);
        body.addView(scroll, -1, -1);
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable query) {
                scroll.scrollTo(0,0);
                render(normalize(query));
            }
        });
        field.setOnEditorActionListener((v,id,e) -> {
            if (rows.getChildCount() > 0 && rows.getChildAt(0).isClickable()) rows.getChildAt(0).performClick();
            return true;
        });
        dialog.setOnKeyListener((d,key,event) -> {
            boolean back = key == KeyEvent.KEYCODE_BUTTON_B;
            if (!back && key != KeyEvent.KEYCODE_BUTTON_A) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                if (back) dialog.dismiss();
                else if (dialog.getCurrentFocus() != null) dialog.getCurrentFocus().performClick();
            }
            return true;
        });
        dialog.setContentView(body);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        androidx.lifecycle.DefaultLifecycleObserver cleanup = new androidx.lifecycle.DefaultLifecycleObserver() {
            @Override public void onDestroy(androidx.lifecycle.LifecycleOwner owner) { dialog.dismiss(); }
        };
        host.getLifecycle().addObserver(cleanup);
        dialog.setOnDismissListener(d -> {
            host.getLifecycle().removeObserver(cleanup);
            rows.removeAllViews();
        });
        render("");
        ru.playsoftware.j2meloader.ui.Immersive.install(dialog.getWindow());
        dialog.show();
        field.requestFocus();
    }

    static String normalize(CharSequence text) {
        String normalized = text.toString().trim().toLowerCase(Locale.ROOT).replace('ё','е');
        return java.text.Normalizer.normalize(normalized, java.text.Normalizer.Form.NFKD)
                .replaceAll("(?<=\\p{IsLatin})\\p{M}+", "");
    }

    private void render(String query) {
        rows.removeAllViews();
        if (!query.isEmpty()) {
            destination(query, "pref_graphics_profiles", SharedProfiles.GRAPHICS, R.string.game_phone_resolution, R.string.phone_screen);
            destination(query, "pref_shared_profiles", SharedProfiles.CONTROLS, R.string.touch_button_opacity, R.string.menu_opacity);
            destination(query, "pref_shared_profiles", SharedProfiles.CONTROLS, R.string.game_feedback, R.string.edit_vibration);
            destination(query, "pref_shared_profiles", SharedProfiles.CONTROLS, R.string.edit_stick, R.string.controls_sticks);
            destination(query, "pref_physical_profiles", SharedProfiles.PHYSICAL, R.string.edit_stick, R.string.controls_left_stick);
            destination(query, "pref_shared_profiles", SharedProfiles.CONTROLS, R.string.template_import, R.string.template_import);
        }
        append(root, query);
        if (rows.getChildCount() == 0) {
            TextView empty = new TextView(host);
            empty.setText(R.string.museum_no_match);
            empty.setTextColor(AppPalette.color(host, R.color.text_secondary));
            empty.setGravity(Gravity.CENTER);
            rows.addView(empty, -1, host.dp(64));
        }
    }

    private void destination(String query, String key, SharedProfiles.Store store, int target, int alias) {
        Preference parent = root.findPreference(key);
        if (parent == null || !parent.isVisible()) return;
        String label = host.getString(target);
        if (!normalize(label).contains(query) && !normalize(host.getString(alias)).contains(query)) return;
        Button hit = new Button(host);
        if (style == null) ConsoleSurface.apply(hit, ConsoleSurface.Kind.KEY);
        else style.listAction(hit, false);
        hit.setTextColor(AppPalette.color(host, R.color.text_primary));
        hit.setAllCaps(false);
        hit.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        hit.setMinHeight(host.dp(52));
        hit.setPadding(host.dp(14), host.dp(10), host.dp(14), host.dp(10));
        hit.setText(label + " · " + parent.getTitle() + (target == R.string.template_import ||
                target == R.string.game_phone_resolution ? "" : " · " + host.getString(R.string.shared_profiles_default)));
        hit.setOnClickListener(v -> {
            v.requestFocusFromTouch();
            host.getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(v.getWindowToken(), 0);
            SharedProfileDialog.search(host, store, target);
        });
        rows.addView(hit, -1, -2);
    }

    private String terms(String key) {
        if (key == null) return "";
        int[] labels;
        switch (key) {
            case "pref_graphics_profiles":
                labels = new int[]{R.string.editor_graphics, R.string.game_display, R.string.game_picture_size,
                        R.string.editor_color,
                        R.string.game_orientation, R.string.game_enhancements}; break;
            case "pref_shared_profiles":
                labels = new int[]{R.string.editor_touch, R.string.game_touch_layout, R.string.game_button_size}; break;
            case "pref_physical_profiles":
                labels = new int[]{R.string.editor_pad, R.string.game_controller_mapping}; break;
            default: return "";
        }
        StringBuilder terms = new StringBuilder();
        for (int label : labels) terms.append(host.getString(label)).append(' ');
        return terms.toString();
    }

    private void append(PreferenceScreen parent, String query) {
        for (int i=0; i<parent.getPreferenceCount(); i++) {
            Preference pref = parent.getPreference(i);
            if (!pref.isVisible() || pref.getTitle() == null) continue;
            String title = pref.getTitle().toString();
            String text = title + " " + terms(pref.getKey());
            if (pref instanceof ListPreference && ((ListPreference)pref).getEntries() != null)
                text += " " + android.text.TextUtils.join(" ", ((ListPreference)pref).getEntries());
            if (normalize(text).contains(query)) {
                Button hit = new Button(host);
                if (style == null) ConsoleSurface.apply(hit, ConsoleSurface.Kind.KEY);
                else style.listAction(hit, false);
                hit.setTextColor(AppPalette.color(host, R.color.text_primary));
                hit.setText(parent == root ? title : title + "  ·  " + parent.getTitle());
                hit.setAllCaps(false);
                hit.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                hit.setMinHeight(host.dp(52));
                hit.setPadding(host.dp(14), host.dp(10), host.dp(14), host.dp(10));
                hit.setOnClickListener(v -> {
                    dialog.dismiss();
                    if (parent == root) pref.performClick();
                    else host.openPage(parent, pref.getKey());
                });
                rows.addView(hit, -1, -2);
            }
            if (!query.isEmpty() && pref instanceof PreferenceScreen)
                append((PreferenceScreen)pref, query);
        }
    }
}
