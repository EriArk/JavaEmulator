// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import androidx.preference.PreferenceManager;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.EzplusPackages;
import ru.playsoftware.j2meloader.catalog.SourceHints;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.MenuPrompt;
import ru.playsoftware.j2meloader.ui.ModernPopup;

/** A Java ME fallback for newly prepared games. Never overlay dimensions onto shared graphics. */
final class JavaScreen {
    private JavaScreen() {}

    static boolean standard(File app) {
        return !AdditionalGames.isManaged(app) && !new File(app, ".doja").isFile()
                && !new File(app, ".jsky").isFile() && !new File(app, ".ezplus").isFile()
                && !EzplusPackages.isKjx(SourceHints.read(app));
    }

    static boolean valid(int w, int h) {
        return w > 0 && h > 0 && w <= 4096 && h <= 4096 && w * h <= 8388608;
    }

    static int[] fallback(ProfileModel model, File app) {
        if (app != null && !standard(app)) return new int[]{240, 320};
        try {
            SharedProfiles.Catalog c = SharedProfiles.GRAPHICS.read(SharedProfiles.root(model));
            if (valid(c.javaMeWidth, c.javaMeHeight)) return new int[]{c.javaMeWidth, c.javaMeHeight};
        } catch (IOException ignored) { /* A damaged catalogue must not prevent launch. */ }
        return new int[]{240, 320};
    }

    static String size(int w, int h) { return w + " × " + h; }

    private static EditText number(Context c, int hint, int value) {
        EditText input = new EditText(c);
        input.setSingleLine();
        input.setGravity(Gravity.CENTER);
        input.setHint(hint);
        input.setContentDescription(c.getString(hint));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        input.setText(Integer.toString(value));
        input.setSelectAllOnFocus(true);
        input.setTextColor(AppPalette.color(c, R.color.text_primary));
        ModernPopup popup = ModernPopup.forContext(c);
        if (popup != null) popup.field(input);
        input.setMinHeight(Math.round(48 * c.getResources().getDisplayMetrics().density));
        return input;
    }

    interface Save { boolean apply(int w, int h); }

    static void pick(Context c, ProfileModel game, int width, int height, Save save) {
        boolean global = game == null;
        File app = !global && game.dir != null
                ? new File(SharedProfiles.root(game), "converted/" + game.dir.getName()) : null;
        int[] base = global ? new int[]{240,320} : fallback(game, app);
        int autoW = !global && game.detectedScreenWidth > 0 ? game.detectedScreenWidth : base[0];
        int autoH = !global && game.detectedScreenHeight > 0 ? game.detectedScreenHeight : base[1];
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<int[]> sizes = new ArrayList<>();
        labels.add(c.getString(R.string.game_auto_value, size(autoW,autoH)));
        sizes.add(new int[]{autoW,autoH});
        if (!global && (base[0] != autoW || base[1] != autoH)) {
            labels.add(c.getString(R.string.shared_profiles_default) + " · " + size(base[0],base[1]));
            sizes.add(base);
        }
        LinkedHashSet<String> presets = new LinkedHashSet<>();
        for (String preset : new String[]{"128x128","128x160","132x176","176x208","176x220","208x208",
                "240x320","320x240","240x400","352x416","360x640","480x800","480x854"})
            presets.add(preset);
        for (String custom : PreferenceManager.getDefaultSharedPreferences(c)
                .getStringSet("ResolutionsPreset", java.util.Collections.emptySet())) {
            String preset = custom.replace(" ", "");
            if (preset.matches("[0-9]{1,4}x[0-9]{1,4}")) presets.add(preset);
        }
        int selected = -1;
        for (String value : presets) {
            String[] parts = value.split("x");
            int w = Integer.parseInt(parts[0]), h = Integer.parseInt(parts[1]);
            if (!valid(w,h)) continue;
            if (w == width && h == height) selected = sizes.size();
            labels.add(size(w,h));
            sizes.add(new int[]{w,h});
        }
        if (width == 0 && height == 0 && global) selected = 0;
        if (selected == -1) selected = sizes.size();
        labels.add(c.getString(R.string.pref_vk_type_custom));

        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        int gap = Math.round(8 * c.getResources().getDisplayMetrics().density);
        Spinner choices = new Spinner(c, Spinner.MODE_DROPDOWN);
        choices.setContentDescription(c.getString(R.string.game_phone_resolution));
        GameMenuDialog.styleChoices(choices, labels.toArray(new String[0]), true);
        choices.setSelection(selected);
        body.addView(choices, -1, gap * 6);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0,gap,0,gap);
        row.setBaselineAligned(false);
        EditText w = number(c, R.string.PREF_WIDTH, selected == 0 ? autoW : width);
        EditText h = number(c, R.string.PREF_HEIGHT, selected == 0 ? autoH : height);
        Button swap = new Button(c);
        swap.setText("⇄");
        swap.setPadding(0,0,0,0);
        swap.setTextSize(22);
        swap.setContentDescription(c.getString(R.string.phone_swap));
        swap.setTooltipText(swap.getContentDescription());
        ModernPopup popup = ModernPopup.forContext(c);
        if (popup != null) popup.action(swap, false);
        row.addView(w, new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(gap * 7,gap * 6);
        middle.setMargins(gap,0,gap,0);
        row.addView(swap, middle);
        row.addView(h, new LinearLayout.LayoutParams(0,-2,1));
        body.addView(row);
        TextView hint = new TextView(c);
        hint.setText(global ? R.string.phone_default_help : R.string.phone_screen_help);
        hint.setTextColor(AppPalette.color(c,R.color.text_secondary));
        body.addView(hint);
        boolean[] updating = {false};
        choices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos >= sizes.size() || choices.getSelectedItemPosition() != pos) return;
                int[] pair = sizes.get(pos);
                updating[0] = true;
                w.setText(Integer.toString(pair[0]));
                h.setText(Integer.toString(pair[1]));
                updating[0] = false;
            }
        });
        android.text.TextWatcher custom = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void afterTextChanged(android.text.Editable s) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                if (updating[0]) return;
                int pos = choices.getSelectedItemPosition();
                if (pos < 0 || pos >= sizes.size()) return;
                int[] pair = sizes.get(pos);
                if (!(Integer.toString(pair[0]).contentEquals(w.getText()) &&
                        Integer.toString(pair[1]).contentEquals(h.getText()))) choices.setSelection(sizes.size());
            }
        };
        w.addTextChangedListener(custom);
        h.addTextChangedListener(custom);
        swap.setOnClickListener(v -> {
            String old = w.getText().toString();
            w.setText(h.getText().toString());
            h.setText(old);
        });
        MenuPrompt.show(c, c.getString(global ? R.string.phone_screen : R.string.game_phone_resolution), body, c.getString(android.R.string.ok), () -> {
            if (global && choices.getSelectedItemPosition() == 0) return save.apply(0,0);
            int x = parse(w), y = parse(h);
            if (!valid(x,y)) {
                EditText invalid = x < 1 || x > 4096 ? w : h;
                invalid.setError(c.getString(R.string.invalid_resolution_not_saved));
                invalid.requestFocus();
                return false;
            }
            return save.apply(x,y);
        });
    }

    private static int parse(EditText input) {
        try { return Integer.parseInt(input.getText().toString()); }
        catch (NumberFormatException e) { return 0; }
    }
}
