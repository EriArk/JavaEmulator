// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import java.util.*;
import java.util.function.Consumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.MenuAlertBuilder;

/** Compact disclosure list. Opening a group and selecting its broad tag are separate actions. */
final class GenrePicker {
    private final GameGenres index;
    private final Context c;
    private final Set<String> selected, expanded = new HashSet<>();
    private final List<String> ids = new ArrayList<>();
    private final ArrayAdapter<String> rows;
    private final ListView list;
    private final EditText search;
    private final TextView summary;
    private final AppItem game;
    private final AlertDialog dialog;

    static Button filter(Context c, Set<String> selected, Runnable refresh, Runnable batch) {
        Button button = new Button(c);
        button.setAllCaps(false);
        ru.playsoftware.j2meloader.ui.ModernPopup style = ru.playsoftware.j2meloader.ui.ModernPopup.forContext(c);
        if (style != null) style.action(button,false);
        button.setTextSize(14);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(12,0,12,0);
        label(button, selected);
        button.setOnClickListener(v -> {
            c.getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(v.getWindowToken(),0);
            button.requestFocusFromTouch();
            new GenrePicker(c, null, selected, result -> {
                selected.clear();
                selected.addAll(result);
                label(button, selected);
                refresh.run();
            }, batch);
        });
        return button;
    }

    static void label(Button button, Set<String> selected) {
        button.setText(button.getContext().getString(R.string.genre_label) +
                (selected.isEmpty() ? " ▾" : " · " + selected.size()));
        button.setSelected(!selected.isEmpty());
    }

    static void edit(Context c, AppItem item, Runnable refresh) {
        GameGenres index = GameGenres.get(c);
        new GenrePicker(c, item, index.tags(item), value -> {
            index.save(item,value);
            refresh.run();
        }, null);
    }

    private int dp(int size) { return Math.round(size*c.getResources().getDisplayMetrics().density); }

    private GenrePicker(Context context, AppItem item, Set<String> initial, Consumer<Set<String>> done, Runnable batch) {
        c = context;
        index = GameGenres.get(c);
        game = item;
        selected = new LinkedHashSet<>(initial);
        for (String id : initial) expanded.add(index.parent.get(id));
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),dp(8),dp(12),0);
        search = new EditText(c);
        search.setHint(item == null ? R.string.genre_any : R.string.genre_edit);
        search.setSingleLine();
        search.setTextSize(15);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH |
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        body.addView(search);
        summary = new TextView(c);
        summary.setMaxLines(2);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        summary.setPadding(dp(8),0,dp(8),dp(4));
        body.addView(summary);
        list = new ListView(c);
        rows = new ArrayAdapter<String>(c,android.R.layout.simple_list_item_multiple_choice) {
            @Override public View getView(int position, View convert, ViewGroup parent) {
                CheckedTextView v = (CheckedTextView)super.getView(position,convert,parent);
                String id = ids.get(position);
                boolean header = id.startsWith("+");
                v.setTextSize(15);
                v.setMinHeight(dp(44));
                v.setPaddingRelative(dp(header || id.equals("?") ? 6 : 18),dp(5),dp(6),dp(5));
                if (header) v.setCheckMarkDrawable((android.graphics.drawable.Drawable)null);
                else v.setCheckMarkDrawable(android.R.drawable.checkbox_on_background);
                if (!header && !selected.contains(id)) v.setCheckMarkDrawable(android.R.drawable.checkbox_off_background);
                v.setTypeface(null, header ? 1 : 0);
                return v;
            }
        };
        list.setAdapter(rows);
        list.setOnItemClickListener((p,v,pos,id) -> {
            String tag = ids.get(pos);
            if (tag.startsWith("+")) {
                String group = tag.substring(1);
                if (!expanded.remove(group)) expanded.add(group);
            } else if (!selected.remove(tag)) selected.add(tag);
            int first = list.getFirstVisiblePosition(), y = list.getChildAt(0).getTop();
            refresh();
            list.setSelectionFromTop(pos, v.getTop());
            if (list.isInTouchMode()) list.setSelectionFromTop(first,y);
        });
        body.addView(list, new LinearLayout.LayoutParams(-1,Math.min(dp(390),
                Math.max(dp(84),Math.min(Math.round(c.getResources().getDisplayMetrics().heightPixels*.46f),c.getResources().getDisplayMetrics().heightPixels-dp(266))))));
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int n) {}
            public void onTextChanged(CharSequence s,int a,int b,int n) { refresh(); list.setSelection(0); }
            public void afterTextChanged(android.text.Editable s) {}
        });
        search.setOnEditorActionListener((v,action,event)-> {
            c.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);
            list.requestFocus(); return true;
        });
        Button extra = new Button(c);
        extra.setTextSize(14);
        extra.setAllCaps(false);
        ru.playsoftware.j2meloader.ui.ModernPopup style = ru.playsoftware.j2meloader.ui.ModernPopup.forContext(c);
        if (style != null) style.action(extra,false);
        if (game != null || batch != null) {
            extra.setText(game != null ? R.string.genre_reset : R.string.genre_batch);
            body.addView(extra);
        }
        dialog = new MenuAlertBuilder(c).setView(body)
                .setPositiveButton(game == null ? R.string.genre_filter : R.string.library_save,(d,w)->done.accept(selected))
                .setNeutralButton(R.string.controls_clear,null)
                .setNegativeButton(android.R.string.cancel,null).create();
        extra.setOnClickListener(v -> {
            dialog.dismiss();
            if (game != null) done.accept(null); else if (batch != null) batch.run();
        });
        refresh();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN |
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        list.setOnKeyListener((v,code,event)-> {
            if (code != KeyEvent.KEYCODE_DPAD_RIGHT && code != KeyEvent.KEYCODE_DPAD_LEFT) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN)
                dialog.getButton(code == KeyEvent.KEYCODE_DPAD_RIGHT ?
                        AlertDialog.BUTTON_POSITIVE : AlertDialog.BUTTON_NEUTRAL).requestFocus();
            return true;
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            selected.clear(); search.setText(""); refresh();
        });
        list.requestFocus();
    }

    private void add(String id,String text) { ids.add(id); rows.add(text); }
    private void refresh() {
        String term = GameGenres.fold(search.getText().toString());
        String unknown = c.getString(R.string.genre_unknown);
        String text = index.labels(selected);
        if (selected.contains("?")) text = unknown + (text.isEmpty() ? "" : " · " + text);
        if (game != null) {
            String auto = index.labels(index.automatic(game));
            text = (text.isEmpty() ? unknown : text) + "\n" + c.getString(R.string.genre_auto)
                    + " · " + (auto.isEmpty() ? unknown : auto);
        }
        summary.setText(text);
        summary.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        rows.setNotifyOnChange(false);
        rows.clear(); ids.clear();
        if (game == null && GameGenres.fold(unknown).contains(term)) add("?",unknown);
        for (String group : index.names.keySet()) {
            if (!group.equals(index.parent.get(group))) continue;
            boolean match = index.contains(group,term);
            List<String> children = new ArrayList<>();
            int count = selected.contains(group) ? 1 : 0;
            for (String id : index.names.keySet()) if (!group.equals(id) && group.equals(index.parent.get(id))) {
                if (selected.contains(id)) count++;
                if (match || index.contains(id,term)) children.add(id);
            }
            if (!match && children.isEmpty()) continue;
            boolean open = expanded.contains(group) || !term.isEmpty();
            String name = index.names.get(group);
            add("+"+group,(open ? "▾  " : "▸  ") + name + (count==0 ? "" : "  · "+count));
            if (!open) continue;
            if (match) add(group,name);
            for (String child : children) add(child,index.names.get(child));
        }
        if (ids.isEmpty()) { summary.setVisibility(View.VISIBLE); summary.setText(R.string.museum_no_match); }
        rows.notifyDataSetChanged();
    }
}
