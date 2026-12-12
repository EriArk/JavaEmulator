// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.R;

public final class AccentDialog {
    private AccentDialog() {}
    public static void show(Activity activity) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        int gap = Math.round(8 * activity.getResources().getDisplayMetrics().density);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(gap*2, gap, gap*2, gap);
        ModernPopup popup = ModernPopup.forContext(activity);
        EditText hex = new EditText(activity);
        hex.setSingleLine();
        hex.setHint("#RRGGBB");
        hex.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setText(prefs.getString("pref_accent_hex", ""));
        if (popup != null) popup.field(hex);
        body.addView(hex);
        LinearLayout swatches = new LinearLayout(activity);
        body.addView(swatches);
        for (String color : new String[]{"#A478DA","#329B92","#558BD0","#D49A55","#D07387"}) {
            Button chip = new Button(activity);
            chip.setContentDescription(color);
            if (popup != null) popup.swatch(chip, Color.parseColor(color));
            else chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(color)));
            chip.setOnClickListener(v -> hex.setText(color));
            swatches.addView(chip,new LinearLayout.LayoutParams(0,gap*6,1));
        }
        TextView preview = new TextView(activity);
        preview.setText(R.string.appearance_accent);
        preview.setGravity(android.view.Gravity.CENTER);
        body.addView(preview,new LinearLayout.LayoutParams(-1,gap*6));
        Runnable paint = () -> {
            String value = hex.getText().toString().trim();
            int color = value.matches("#[0-9a-fA-F]{6}") ? Color.parseColor(value) :
                    popup == null ? AppPalette.color(activity, R.color.accent) : popup.accent();
            GradientDrawable background = new GradientDrawable(); background.setCornerRadius(gap); background.setColor(color);
            preview.setBackground(background);
            preview.setTextColor(AppPalette.onAccent(color));
        };
        paint.run();
        hex.addTextChangedListener(new TextWatcher() {
            public void onTextChanged(CharSequence s,int start,int before,int count){paint.run();}
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void afterTextChanged(Editable e){}
        });
        ScrollView scroll = new ScrollView(activity); scroll.addView(body);
        AlertDialog dialog = new MenuAlertBuilder(activity).setTitle(R.string.appearance_accent)
                .setView(scroll).setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(R.string.appearance_reset,(d,w)->{
                    prefs.edit().remove("pref_accent_hex").apply(); activity.recreate();
                }).setPositiveButton(android.R.string.ok,null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value = hex.getText().toString().trim();
            if (!value.isEmpty() && !value.matches("#[0-9a-fA-F]{6}")) { hex.setError("#RRGGBB"); return; }
            prefs.edit().putString("pref_accent_hex",value).apply(); dialog.dismiss(); activity.recreate();
        });
    }
}
