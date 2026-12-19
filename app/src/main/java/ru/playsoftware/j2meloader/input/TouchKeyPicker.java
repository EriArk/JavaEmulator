// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.LinkedHashSet;
import java.util.function.Consumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.ConsoleSurface;
import ru.playsoftware.j2meloader.ui.MenuPrompt;

/** Physical key positions come from the guest's own pad, including empty cells. */
final class TouchKeyPicker {
    private final Context context;
    private final PlatformControls platform;
    private final LinkedHashSet<Integer> selected = new LinkedHashSet<>();
    private final java.util.ArrayList<TextView> faces = new java.util.ArrayList<>();
    private final TextView summary;
    private final int height;

    TouchKeyPicker(Context context, PlatformControls platform) {
        this.context = context;
        this.platform = platform;
        height = context.getResources().getConfiguration().screenHeightDp < 500 ? 44 : 52;
        summary = text("",16);
        summary.setTypeface(Typeface.DEFAULT_BOLD);
        summary.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    private int dp(int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }
    private TextView text(String caption,int size) {
        TextView v=new TextView(context);
        v.setText(caption);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(size);
        v.setTextColor(AppPalette.color(context,R.color.text_primary));
        return v;
    }

    private void refresh() {
        for (TextView key : faces) key.setSelected(selected.contains((Integer)key.getTag()));
        summary.setText(selected.isEmpty() ? context.getString(R.string.mapper_unbound) :
                TouchChord.label(platform,keys()).replace("+"," + "));
    }
    private int[] keys() {
        int[] codes = new int[selected.size()];
        int i=0;
        for (int key:selected) codes[i++]=key;
        return codes;
    }

    private LinearLayout column() {
        LinearLayout group=new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        return group;
    }
    private void row(LinearLayout group,int... values) {
        LinearLayout line=new LinearLayout(context);
        line.setBaselineAligned(false);
        line.setGravity(Gravity.CENTER);
        for (int code:values) {
            PlatformControls.Button b = platform==null ? null : platform.find(code);
            if (code==0 || platform!=null && b==null) {
                line.addView(new View(context),new LinearLayout.LayoutParams(0,1,1));
                continue;
            }
            String name=b==null ? TouchMappings.glyph(code) : b.name;
            TextView key = text(b==null ? name : b.face,18);
            key.setTag(code);
            key.setContentDescription(name);
            key.setMaxLines(1);
            key.setAutoSizeTextTypeUniformWithConfiguration(10,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            key.setPadding(dp(4),0,dp(4),0);
            key.setFocusable(true);
            ConsoleSurface.apply(key,ConsoleSurface.Kind.KEY);
            key.setOnClickListener(v -> {
                if (!selected.remove(code)) selected.add(code);
                refresh();
            });
            faces.add(key);
            line.addView(key,new LinearLayout.LayoutParams(0,-1,1));
        }
        if (values.length>6) {
            android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(context);
            strip.setFillViewport(true);
            strip.addView(line,dp(44)*values.length,dp(height));
            group.addView(strip,-1,dp(height));
        } else group.addView(line,-1,dp(height));
    }

    void show(int[] initial, Consumer<int[]> apply) {
        for (int code:initial) {
            if (platform==null ? TouchMappings.validCode(code) : platform.hasKey(code)) selected.add(code);
        }
        LinearLayout panel=column();
        LinearLayout clusters = new LinearLayout(context);
        boolean phone = platform==null || platform.phoneKeypad();
        boolean shortScreen=context.getResources().getConfiguration().screenHeightDp < 500;
        boolean directions = platform==null || platform.supportsDirection(-1) || platform.supportsDirection(-3);
        boolean side=directions && (!phone || shortScreen);
        clusters.setOrientation(side ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        clusters.setGravity(Gravity.CENTER);
        clusters.setBaselineAligned(false);
        LinearLayout nav=column(), actions=column();
        if (directions) {
            if (phone || platform.supportsDirection(-1)) row(nav,phone ? -6 : 0,-1,phone ? -7 : 0);
            if (phone || platform.supportsDirection(-3)) row(nav,-3,phone ? -5 : 0,-4);
            if (phone || platform.supportsDirection(-2)) row(nav,0,-2,0);
            if (side) {
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                lp.setMarginEnd(dp(8));
                clusters.addView(nav,lp);
            } else clusters.addView(nav,-1,-2);
        }
        clusters.addView(actions,new LinearLayout.LayoutParams(side ? 0 : -1,-2,side ? 1 : 0));
        panel.addView(clusters,-1,-2);
        if (phone) {
            row(actions,'1','2','3'); row(actions,'4','5','6');
            row(actions,'7','8','9'); row(actions,'*','0','#');
        }
        if (platform!=null) {
            PlatformControls.Button[][] rows=platform.mappingRows();
            for (int i=phone ? 5 : 0;i<rows.length;i++) {
                int[] codes=new int[rows[i].length];
                for (int j=0;j<codes.length;j++) if (rows[i][j]!=null) codes[j]=rows[i][j].code;
                row(i>=platform.rows.length ? panel : actions,codes);
            }
        }
        LinearLayout status=new LinearLayout(context);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.addView(summary,new LinearLayout.LayoutParams(0,-2,1));
        TextView clear=text("×",24);
        clear.setContentDescription(context.getString(R.string.mapper_unbound));
        clear.setFocusable(true);
        ConsoleSurface.apply(clear,ConsoleSurface.Kind.KEY);
        clear.setOnClickListener(v->{ selected.clear(); refresh(); });
        status.addView(clear,dp(48),dp(48));
        panel.addView(status,-1,-2);
        refresh();
        MenuPrompt.show(context,context.getString(R.string.template_keys),panel,
                context.getString(R.string.template_apply),()->{apply.accept(keys());return true;});
    }
}
