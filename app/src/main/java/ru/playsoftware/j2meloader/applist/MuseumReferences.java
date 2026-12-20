// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.MenuAlertBuilder;

/** Titles and addresses are local text. Only an explicit choice opens an external URL. */
final class MuseumReferences {
    private MuseumReferences() {}

    static AlertDialog.Builder list(Activity host, JSONObject labels, JSONObject item,
                                    int section, String media, Consumer<String> open) {
        JSONArray urls = item.optJSONArray("sources");
        JSONArray names = item.optJSONArray("sourceLabels");
        JSONObject translations = item.optJSONObject("sourceTopics");
        JSONArray subjects = translations == null ? null
                : translations.optJSONArray(PlatformHistoryActivity.language(host, translations));
        String id = item.optString("id");
        LinkedHashSet<Integer> selected = new LinkedHashSet<>();
        JSONArray sections = item.optJSONArray("sections");
        if (section >= 0 && sections != null && section < sections.length()) {
            JSONArray refs = sections.optJSONObject(section).optJSONArray("citations");
            for (int i = 0; i < refs.length(); i++) add(selected, refs.optJSONArray(i));
        } else if (section == -2 && item.has("citations") && item.optJSONObject("citations") != null) {
            JSONObject refs = item.optJSONObject("citations");
            add(selected, refs.optJSONArray("card"));
            add(selected, refs.optJSONArray("facts"));
        }
        if (selected.isEmpty() && urls != null)
            for (int i = 0; i < urls.length(); i++) selected.add(i);
        List<String[]> entries = new ArrayList<>();
        for (int i : selected) {
            String url = urls.optString(i);
            String label = names == null ? "" : names.optString(i);
            if (label.isEmpty() || label.equals(url)) label = Uri.parse(url).getHost();
            String subject = subjects == null ? "" : subjects.optString(i);
            entries.add(new String[]{subject.isEmpty() ? label : subject, url,
                    subject.isEmpty() ? url : label + "\n" + url});
        }
        if (urls == null && item.has("source")) {
            entries.add(new String[]{item.optString("author") + " · " + item.optString("version"), item.optString("source")});
        }
        String help = labels.optString("aboutEdition");
        entries.add(new String[]{help, item.has("imageCredit") ? media + "\n" + id : id});
        ArrayAdapter<String[]> rows = new ArrayAdapter<String[]>(host, android.R.layout.simple_list_item_1, entries) {
            @Override public View getView(int n, View recycled, ViewGroup parent) {
                LinearLayout row = recycled == null ? new LinearLayout(host) : (LinearLayout) recycled;
                if (recycled == null) {
                    int pad = Math.round(12 * host.getResources().getDisplayMetrics().density);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(pad * 2, pad, pad * 2, pad);
                    for (boolean title : new boolean[]{true, false}) {
                        TextView text = new TextView(host);
                        text.setTextSize(title ? 15 : 13);
                        text.setTypeface(Typeface.DEFAULT, title ? Typeface.BOLD : Typeface.NORMAL);
                        text.setTextColor(AppPalette.color(host, title ? R.color.text_primary : R.color.text_secondary));
                        row.addView(text);
                    }
                }
                String[] entry = entries.get(n);
                ((TextView) row.getChildAt(0)).setText(entry[0]);
                ((TextView) row.getChildAt(1)).setText(entry[entry.length - 1]);
                return row;
            }
        };
        return new MenuAlertBuilder(host).setTitle(labels.optString("sources") + " · " + id)
                .setAdapter(rows, (dialog, i) -> {
                    if (i == entries.size() - 1) about(host, labels, id, media);
                    else open.accept(entries.get(i)[1]);
                })
                .setNeutralButton(labels.optString("correction"), (d, w) -> correct(host, labels, id))
                .setNegativeButton(android.R.string.cancel, null);
    }

    private static void add(LinkedHashSet<Integer> ids, JSONArray refs) {
        if (refs != null) for (int j = 0; j < refs.length(); j++) ids.add(refs.optInt(j) - 1);
    }

    static void about(Activity host, JSONObject labels, String id, String media) {
        new MenuAlertBuilder(host).setTitle(labels.optString("aboutEdition"))
                .setMessage(labels.optString("aboutBody") + "\n\n" + media + "\n\n" + id)
                .setPositiveButton(labels.optString("correction"), (d, w) -> correct(host, labels, id))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void correct(Activity host, JSONObject labels, String id) {
        String title = "AbyssME Museum · " + id;
        String details = title + "\n" + labels.optString("suggest") + "\n";
        Uri target = Uri.parse("https://github.com/EriArk/JavaEmulator/issues/new").buildUpon()
                .appendQueryParameter("template", "feature_request.yml").appendQueryParameter("title", title)
                .appendQueryParameter("details", details).build();
        new MenuAlertBuilder(host).setTitle(labels.optString("correction"))
                .setMessage(details).setPositiveButton("GitHub", (d, w) -> {
                    try { host.startActivity(new Intent(Intent.ACTION_VIEW, target)); }
                    catch (ActivityNotFoundException e) { copy(host, title, details); }
                }).setNeutralButton(android.R.string.copy, (d, w) -> copy(host, title, details))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private static void copy(Activity host, String title, String text) {
        ClipboardManager clipboard = host.getSystemService(ClipboardManager.class);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText(title, text));
        Toast.makeText(host, title, Toast.LENGTH_SHORT).show();
    }
}
