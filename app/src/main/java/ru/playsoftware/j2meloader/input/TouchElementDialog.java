// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.function.Consumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.ConsoleSurface;
import ru.playsoftware.j2meloader.ui.MenuPrompt;

/** Keep pending changes inside the prompt until the user accepts them. */
final class TouchElementDialog {
    private static final String[] SHAPES = {"round","square","wide"};
    private final Context context;
    private final LinearLayout panel;
    private int shape;
    private boolean toggle;

    TouchElementDialog(Context context) {
        this.context = context;
        panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
    }

    private LinearLayout choices(int initial, int[] labels, String[] icons, java.util.function.IntConsumer select) {
        LinearLayout row = new LinearLayout(context);
        panel.addView(row);
        for (int i=0;i<labels.length;i++) {
            int index=i;
            TextView button = new TextView(context);
            String title=context.getString(labels[i]);
            button.setContentDescription(title);
            button.setText(icons==null ? title : icons[i]+"\n"+title);
            button.setTextSize(14);
            button.setGravity(Gravity.CENTER);
            button.setMinHeight(Math.round((icons==null ? 48 : 64)*context.getResources().getDisplayMetrics().density));
            button.setFocusable(true);
            ConsoleSurface.apply(button,ConsoleSurface.Kind.KEY);
            button.setOnClickListener(v -> {
                select.accept(index);
                for (int j=0;j<row.getChildCount();j++) {
                    TextView b=(TextView)row.getChildAt(j);
                    b.setSelected(index==j);
                    b.setTextColor(AppPalette.color(context,index==j ? R.color.accent : R.color.text_primary));
                }
            });
            row.addView(button,new LinearLayout.LayoutParams(0,-1,1));
        }
        row.getChildAt(initial).performClick();
        return row;
    }

    private void style(ExtraTouchButton button) {
        choices(button.wide() ? 2 : "square".equals(button.shape) ? 1 : 0,
                new int[]{R.string.template_round,R.string.template_square,R.string.template_wide},
                new String[]{"●","■","▬"}, i -> shape=i);
        choices(button.toggle ? 1 : 0,new int[]{R.string.template_hold,R.string.template_toggle},null,
                i -> toggle = i==1);
    }

    void add(PlatformControls platform,Consumer<Boolean> stick,java.util.function.BiConsumer<ExtraTouchButton,int[]> accept) {
        ExtraTouchButton button=new ExtraTouchButton();
        style(button);
        int[] mode={0};
        if (stick!=null) {
            android.view.View shapes=panel.getChildAt(0);
            android.view.View behaviors=panel.getChildAt(1);
            LinearLayout selector=choices(0,new int[]{R.string.edit_screen_button,R.string.controls_left_stick,
                    R.string.controls_right_stick},null,i -> {
                mode[0]=i;
                shapes.setVisibility(i==0 ? android.view.View.VISIBLE : android.view.View.GONE);
                behaviors.setVisibility(shapes.getVisibility());
            });
            panel.removeView(selector);
            panel.addView(selector,0);
        }
        MenuPrompt.show(context,context.getString(R.string.template_add),panel,
                context.getString(android.R.string.ok),()-> {
                    if (mode[0]!=0) {
                        stick.accept(mode[0]==2);
                        return true;
                    }
                    button.shape=SHAPES[shape];
                    button.toggle=toggle;
                    new TouchKeyPicker(context,platform).show(new int[0], keys -> {
                        button.code=keys.length==0 ? ControllerInput.UNBOUND : keys[0];
                        accept.accept(button,keys);
                    });
                    return true;
                });
    }

    private SeekBar slider(int title,int min,int max,int value) {
        TextView label = new TextView(context);
        label.setText(title);
        label.setTextColor(AppPalette.color(context,R.color.text_primary));
        panel.addView(label);
        SeekBar bar = new SeekBar(context);
        bar.setMin(min);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setContentDescription(label.getText());
        panel.addView(bar);
        return bar;
    }

    private String deckLabel(TouchDeck deck,String id) {
        for (TouchDeck.Key key:deck.getKeys())
            if (key.id.equals(id)) return key.displayLabel();
        return "";
    }

    void edit(TouchDeck deck,String id,boolean landscape,boolean canLabel,Consumer<Boolean> accept) {
        ExtraTouchButton b=deck.extra(id);
        ButtonGeometry g=deck.readGeometry(id);
        EditText caption=new EditText(context);
        if (canLabel) {
            caption.setSingleLine(true);
            caption.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
            caption.setTextSize(15);
            caption.setHint(context.getString(R.string.edit_label,deckLabel(deck,id)));
            caption.setContentDescription(context.getString(R.string.edit_label_hint));
            caption.setText(b==null ? g.caption : b.label);
            panel.addView(caption);
        }
        if (b!=null && b.shape!=null) style(b);
        float scale=b==null ? Math.max(g.width,g.height) : b.position(landscape).scale();
        SeekBar size=slider(R.string.game_button_size,b==null ? 25 : 70,b==null ? 300 : 120,Math.round(scale*100));
        SeekBar opacity=slider(R.string.menu_opacity,20,100,b==null ? g.opacity : b.opacity);
        CheckBox remove=new CheckBox(context);
        remove.setText(b==null ? R.string.pause_hide : R.string.edit_remove);
        remove.setTextColor(AppPalette.color(context,R.color.text_primary));
        panel.addView(remove);
        MenuPrompt.show(context,context.getString(R.string.template_modify),panel,
                context.getString(R.string.template_apply),()->{
                    String name=caption.getText().toString().trim();
                    if (b!=null) {
                        if (b.shape!=null) {
                            b.shape=SHAPES[shape];
                            b.toggle=toggle;
                        }
                        b.label=name;
                        b.position(landscape).scale=size.getProgress()/100f;
                        b.opacity=opacity.getProgress();
                    } else {
                        ButtonGeometry dst=deck.geometry(id);
                        if (canLabel) dst.caption=name.isEmpty() ? null : name;
                        float factor=size.getProgress()/(100*scale);
                        dst.width=Math.max(.25f,Math.min(3,g.width*factor));
                        dst.height=Math.max(.25f,Math.min(3,g.height*factor));
                        dst.opacity=opacity.getProgress();
                        dst.hidden=remove.isChecked();
                    }
                    accept.accept(b!=null && remove.isChecked());
                    return true;
                });
    }
}
