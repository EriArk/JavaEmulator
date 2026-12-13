// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import java.util.function.IntConsumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.ModernPopup;

/** Shared source picker. Detection is explicit so a pad can still navigate the editor. */
final class BindingBar extends LinearLayout {
    final Spinner picker;
    private final Button detect;
    private String[] labels;

    BindingBar(Context context, Button detect, IntConsumer select) {
        super(context);
        this.detect = detect;
        setGravity(Gravity.CENTER_VERTICAL);
        setBaselineAligned(false);
        picker = new Spinner(context, Spinner.MODE_DROPDOWN);
        picker.setContentDescription(context.getString(R.string.touch_mapping_button));
        picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == picker.getSelectedItemPosition()) select.accept(position);
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        addView(picker, new LayoutParams(0, -2, 1));
        int unit = Math.round(4 * getResources().getDisplayMetrics().density);
        detect.setCompoundDrawables(null, null, null, null);
        detect.setAllCaps(false);
        detect.setTextSize(13);
        detect.setTypeface(android.graphics.Typeface.DEFAULT);
        detect.setPadding(unit, unit, unit, unit);
        detect.setMinHeight(12 * unit);
        detect.setMinWidth(0);
        detect.setMinimumWidth(0);
        ModernPopup.forContext(context).control(detect, false, false);
        LayoutParams params = new LayoutParams(0, -2, .78f);
        params.setMarginStart(unit);
        addView(detect, params);
        listening(false);
    }

    void listening(boolean active) {
        detect.setText(active ? R.string.pause_listen : R.string.mapper_detect);
        detect.setContentDescription(detect.getText());
        detect.setSelected(active);
    }

    void update(String[] options, int index) {
        if (labels == null || labels.length != options.length) {
            labels = options;
            GameMenuDialog.styleChoices(picker, labels, true);
        } else if (!java.util.Arrays.equals(labels, options)) {
            System.arraycopy(options, 0, labels, 0, options.length);
            ((ArrayAdapter<?>) picker.getAdapter()).notifyDataSetChanged();
        }
        if (picker.getSelectedItemPosition() != index) picker.setSelection(index);
    }
}
