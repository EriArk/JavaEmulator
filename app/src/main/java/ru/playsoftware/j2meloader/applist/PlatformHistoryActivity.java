// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;

public final class PlatformHistoryActivity extends AppCompatActivity {
    // Persistent Android shelf IDs index this table. Archive IDs are independent of artwork and translated titles.
    private static final String[] CARD_IDS = {null, "java-me", "mophun", "symbian", "n-gage", "wipi-skvm",
            "dingoo-a320", "gemei-a330", "piece", "gp32", "supervision", "mega-duck", "cybiko", "flash-lite",
            "gamate", "gameking", "palm-os", "mre", "palm-webos", "firefox-os", "kaios", "atari-portfolio",
            "pocket-pc", "gizmondo", "iphone-os", "arduboy", "gamebuino", "pokitto", "hartung", "epoch",
            "thumby", "thumby-color", "espboy", "jsky", "doja", "tizen", "makecode", "microvision", "brick", "tamagotchi", "gamewatch", "tigerlcd", "rzone", "gamecom", "playdate", "pewpew", "picopad", "psion3", "newton", "zodiac", "star", "ezplus", "vsmile", "leapster", "brew", "zeebo", "gp2x", "wiz", "caanoo", "gnex", "blackberry", "pmb887x", "nokiageos", "maemo", "meego", "sailfish", "wp7", "bada", "danger", "picosystem", "snowfish", "mrp", "coolbar", "exen", "spmp8000", "lavax", "bbk", "wqx", "zaurus", "didj", "explorer", "bb10", "gamebuino-meta", "tiny-arcade", "adobe-flash", "casio-fx9860g", "casio-prizm", "motoezx", "motomagx", "nspire", "zune"};

    static String cardId(int shelf) { return shelf > 0 && shelf < CARD_IDS.length ? CARD_IDS[shelf] : null; }

    private static final int MATCH = -1, WRAP = -2;
    private static final Pattern CREDIT_LINK = Pattern.compile("\\[([^\\]]+)\\]\\((https?://[^)]+)\\)");
    private boolean modern;
    private ScrollView scroll;
    private MuseumGallery exhibit;
    private String section;
    private MuseumGames games;
    private String openPanel;
    private int sourceSection = -1;
    private JSONObject card, labels, extraNote;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        AppPalette.apply(this);
        modern = "modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(this));
        int art = getIntent().getIntExtra("art", 0);
        int shelf = getIntent().getIntExtra("shelf", 0);
        String cardId = cardId(shelf);
        if (cardId == null) { finish(); return; }
        try {
            card = read(cardId);
            MuseumContent.applyCard(this, card);
            extraNote = MuseumNote.current(this, card);
            JSONObject glossary = read("localization");
            String language = language(this, glossary.getJSONObject("labels"));
            labels = glossary.getJSONObject("labels").getJSONObject(language);
            if ((modern && getIntent().getBooleanExtra("fullExhibit", false)) || getIntent().getBooleanExtra("focusPhoto", false)) {
                showExhibit(art, shelf, glossary, language, state);
            } else {
                setContentView(layout(art, glossary, language));
            }
            if (state != null) {
                if (scroll != null) scroll.post(() -> scroll.scrollTo(0, state.getInt("scroll")));
                String panel = state.getString("panel");
                if ("sources".equals(panel)) showSources(state.getInt("sourceSection", -1));
                if ("credit".equals(panel)) showCredit();
            }
        } catch (IOException | JSONException e) {
            Log.e("PlatformHistory", "Could not load bundled history", e);
            Toast.makeText(this, R.string.error, Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private JSONObject read(String name) throws IOException, JSONException {
        try (InputStream stream = getAssets().open("platform-history/" + name + ".json");
             java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                     stream, java.nio.charset.StandardCharsets.UTF_8))) {
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) json.append(line);
            return new JSONObject(json.toString());
        }
    }

    static String language(android.content.Context context, JSONObject available) {
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        if (available.has(locale.toLanguageTag())) return locale.toLanguageTag();
        String lang = locale.getLanguage();
        if ("pt".equals(lang)) return "pt-BR";
        if ("zh".equals(lang)) return "zh-CN";
        return available.has(lang) ? lang : "en";
    }

    private View layout(int art, JSONObject glossary, String lang) throws JSONException {
        Configuration config = getResources().getConfiguration();
        boolean spread = config.screenWidthDp >= 540 && config.screenWidthDp > config.screenHeightDp
                && config.fontScale <= 1.3f;
        LinearLayout root = column();
        root.setBackgroundColor(color(R.color.background));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), 0, dp(16), 0);
        ImageButton close = new ImageButton(this);
        close.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        close.setColorFilter(color(R.color.text_primary));
        close.setContentDescription(getString(androidx.appcompat.R.string.abc_action_bar_up_description));
        selectable(close);
        close.setOnClickListener(v -> finish());
        if (!modern) bar.addView(close, dp(48), dp(48));
        else bar.setMinimumHeight(dp(44));
        bar.addView(text(getString(R.string.platform_history), 15, R.color.text_primary, Typeface.DEFAULT_BOLD));
        TextView platform = text(LibraryQuery.PLATFORMS[getIntent().getIntExtra("shelf", 0)], 14, R.color.text_secondary, Typeface.DEFAULT);
        platform.setGravity(Gravity.END);
        bar.addView(platform, new LinearLayout.LayoutParams(0, WRAP, 1));
        root.addView(bar);
        rule(root);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(spread ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(14), dp(20), dp(14));
        LinearLayout paper = column();
        scroll.addView(paper);
        paper.addView(content);
        LinearLayout figure = column(), story = column();
        if (spread) {
            figure.setGravity(Gravity.CENTER_VERTICAL);
            figure.setPadding(0, 0, dp(18), 0);
            content.addView(figure, new LinearLayout.LayoutParams(0, MATCH, .40f));
            content.addView(story, new LinearLayout.LayoutParams(0, WRAP, .60f));
        } else {
            content.addView(figure);
            content.addView(story);
        }

        figure.addView(text(card.getString("device"), 32, R.color.text_primary, Typeface.DEFAULT_BOLD));
        String year = card.getString("year");
        year = glossary.getJSONObject("periods").getJSONObject(lang).optString(year, year);
        String place = glossary.getJSONObject("countries").getJSONObject(lang).getString(card.getString("country"));
        figure.addView(text(year + "  ·  " + card.getString("maker") + "  ·  " + place,
                15, R.color.accent, Typeface.DEFAULT_BOLD));
        ImageView device = new ImageView(this);
        device.setImageResource(art);
        device.setScaleType(ImageView.ScaleType.FIT_CENTER);
        device.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        device.setPadding(dp(4), dp(10), dp(4), dp(12));
        if (art != 0) figure.addView(device, MATCH, dp(spread ? 165 : 149));
        if (!spread) rule(figure);

        JSONObject copy = card.getJSONObject("copy").getJSONObject(lang);
        TextView heading = text(copy.getString("headline"), 25, R.color.text_primary, Typeface.SERIF);
        heading.setPadding(0, dp(7), 0, dp(8));
        story.addView(heading);
        TextView article = text(copy.getString("article"), 17, R.color.text_primary, Typeface.DEFAULT);
        article.setLineSpacing(dp(2), 1f);
        article.setPadding(0, 0, 0, dp(14));
        story.addView(article);
        String note = MuseumNote.localized(extraNote, lang);
        if (note != null) {
            TextView addition = text(note, 17, R.color.text_primary, Typeface.DEFAULT);
            addition.setLineSpacing(dp(2), 1f);
            addition.setPadding(0, dp(8), 0, dp(14));
            story.addView(addition);
            if (extraNote.has("sources"))
                story.addView(action(noteReferences(), () -> showSources(-3)), WRAP, WRAP);
            if (getIntent().getBooleanExtra("focusNote", false)) addition.post(() -> {
                android.graphics.Rect bounds = new android.graphics.Rect();
                addition.getDrawingRect(bounds);
                scroll.offsetDescendantRectToMyCoords(addition, bounds);
                scroll.scrollTo(0, bounds.top);
            });
        }
        rule(story);
        if (modern) {
            story.addView(action(getString(R.string.museum_exhibit), () -> startActivity(
                    new Intent(getIntent()).putExtra("fullExhibit", true))));
        }
        if (getIntent().getBooleanExtra("museumGames", false)) {
            story.addView(action(getString(R.string.archive_games), () -> startActivity(
                    ArchiveActivity.intent(this, "games").putExtra("shelf", getIntent().getIntExtra("shelf", 0)))));
        }
        JSONObject specs = card.getJSONObject("specs");
        JSONObject values = glossary.getJSONObject("specValues").getJSONObject(lang);
        // Use two columns on small displays so long translated values can wrap.
        LinearLayout row = null;
        int perRow = (spread || config.screenWidthDp < 390 || config.fontScale > 1.2f) ? 2 : 3;
        int index = 0;
        for (Iterator<String> keys = specs.keys(); keys.hasNext(); index++) {
            String key = keys.next(), value = specs.getString(key);
            if (index % perRow == 0) {
                row = new LinearLayout(this);
                story.addView(row);
            }
            LinearLayout fact = column();
            fact.setPadding(0, dp(7), dp(8), 0);
            fact.addView(text(labels.getString(key), 13, R.color.text_secondary, Typeface.DEFAULT));
            fact.addView(text(values.optString(value, value), 15, R.color.text_primary, Typeface.DEFAULT_BOLD));
            row.addView(fact, new LinearLayout.LayoutParams(0, WRAP, 1));
        }
        JSONArray reading = localizedReading(lang);
        if (reading.length() > 0) {
            LinearLayout body = column();
            int inset = Math.max(dp(20), (getResources().getDisplayMetrics().widthPixels - dp(620)) / 2);
            body.setPadding(inset, 0, inset, dp(18));
            paper.addView(body);
            for (int i = 0; i < reading.length(); i++) {
                JSONObject part = reading.getJSONObject(i);
                if (part.has("group")) {
                    rule(body);
                    TextView label = text(part.getString("group"), 14, R.color.accent, Typeface.DEFAULT_BOLD);
                    label.setPadding(0, dp(14), 0, 0);
                    body.addView(label);
                }
                TextView title = text(part.getString("heading"), 22, R.color.text_primary, Typeface.SERIF);
                title.setPadding(0, dp(6), 0, dp(10));
                body.addView(title);
                JSONArray paragraphs = part.getJSONArray("paragraphs");
                for (int j = 0; j < paragraphs.length(); j++) {
                    TextView paragraph = text(paragraphs.getString(j), 17, R.color.text_primary, Typeface.DEFAULT);
                    paragraph.setLineSpacing(dp(3), 1f);
                    paragraph.setPadding(0, 0, 0, dp(9));
                    body.addView(paragraph);
                }
                int chapter = i;
                Button more = action(labels.getString("sources"), () -> showSources(chapter));
                more.setContentDescription(part.getString("heading") + " · " + labels.getString("sources"));
                body.addView(more, WRAP, WRAP);
            }
            body.addView(action(labels.getString("aboutEdition"), this::showAbout), WRAP, WRAP);
        }
        LinearLayout links = new LinearLayout(this);
        links.setGravity(Gravity.START);
        links.addView(action(labels.getString("sources"), this::showSources),
                new LinearLayout.LayoutParams(0, WRAP, 1));
        links.addView(action(labels.getString("imageCredit"), this::showCredit),
                new LinearLayout.LayoutParams(0, WRAP, 1));
        rule(root);
        root.addView(links);
        return root;
    }

    // Both the native sheet and the WebView read the very same paragraphs.
    private JSONArray localizedReading(String lang) throws JSONException {
        JSONArray parts = card.optJSONArray("sections");
        JSONArray result = new JSONArray();
        String prior = "";
        for (int i = 0; parts != null && i < parts.length(); i++) {
            JSONObject section = parts.getJSONObject(i);
            JSONObject words = section.getJSONObject("copy").getJSONObject(lang);
            JSONObject part = new JSONObject().put("heading", words.getString("heading"))
                    .put("paragraphs", words.getJSONArray("paragraphs"));
            String kind = section.getString("kind");
            if (!prior.equals(kind)) {
                String caption = "platform".equals(kind) ? labels.getString("storyPlatform")
                        : "device".equals(kind) ? labels.getString("storyDevice") : labels.getString("storyObject");
                if ("device".equals(kind)) caption += " · " + card.getString("device");
                if ("platform".equals(kind)) caption += " · " + LibraryQuery.PLATFORMS[getIntent().getIntExtra("shelf", 0)];
                part.put("group", caption);
            }
            prior = kind;
            result.put(part);
        }
        return result;
    }

    static final int EDITION = 41;

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == EDITION && result == RESULT_OK && data != null) {
            setResult(result, data);
            finish();
        }
    }

    private void leaveExhibit(int destination) {
        setResult(RESULT_OK, new Intent().putExtra(ArchiveActivity.DESTINATION, destination));
        finish();
    }

    private void showExhibit(int art, int shelf, JSONObject glossary, String lang, Bundle state) throws JSONException {
        exhibit = new MuseumGallery(this, state, MuseumGallery.Page.EXHIBIT);
        LinearLayout frame = column();
        ru.playsoftware.j2meloader.ui.MenuBackdrop.apply(frame);
        LinearLayout header = null, dock = null;
        if (modern && getIntent().hasExtra(ArchiveActivity.MUSEUM_TAB)) {
            ModernHome style = new ModernHome(this);
            int selected = getIntent().getIntExtra(ArchiveActivity.MUSEUM_TAB, R.string.museum_halls);
            header = style.browsingHeader(text(getString(R.string.museum_exhibit), 18,
                    R.color.text_primary, Typeface.DEFAULT_BOLD), true,
                    () -> leaveExhibit(R.id.library_search_toggle), this::leaveExhibit);
            dock = style.museumNavigation(selected, this::leaveExhibit);
            exhibit.bindBars(header, dock, selected);
            frame.addView(header);
            frame.addView(exhibit, new LinearLayout.LayoutParams(MATCH, 0, 1));
            frame.addView(dock, MATCH, WRAP);
        } else frame.addView(exhibit, MATCH, MATCH);
        ru.playsoftware.j2meloader.ui.MenuLayout.edgeToEdge(this, frame, header, dock);
        setContentView(frame);
        JSONObject copy = card.getJSONObject("copy").getJSONObject(lang);
        String article = copy.getString("article");
        String note = MuseumNote.localized(extraNote, lang);
        boolean openNote = getIntent().getBooleanExtra("focusNote", false) && note != null;
        String initial = getIntent().getBooleanExtra("focusPhoto", false) ? "gallery" : openNote ? "history" : "overview";
        section = state == null ? initial : state.getString("section", "overview");
        String id = card.getString("id");
        JSONObject replacement = MuseumContent.read(this, "photo-" + id);
        if (replacement != null) {
            exhibit.museumPhoto(id, replacement.getString("jpeg"));
            card.put("photo", new JSONObject().put("file", id + ".jpg")
                    .put("author", replacement.getString("author")).put("license", replacement.getString("license"))
                    .put("source", replacement.getString("source")));
        }
        JSONObject photo = card.optJSONObject("photo");
        if (photo != null) exhibit.route("photo-source", () -> openLink(photo.optString("source")));
        JSONObject data = new JSONObject().put("device", card.getString("device")).put("art", exhibit.image(art))
                .put("year", glossary.getJSONObject("periods").getJSONObject(lang).optString(card.getString("year"), card.getString("year")))
                .put("maker", card.getString("maker")).put("country", glossary.getJSONObject("countries").getJSONObject(lang).getString(card.getString("country")))
                .put("photo", card.optJSONObject("photo")).put("headline", copy.getString("headline"))
                .put("article", article).put("note", note).put("openNote", openNote && state == null)
                .put("exhibit", getString(R.string.museum_exhibit)).put("overview", getString(R.string.museum_overview))
                .put("gallery", getString(R.string.view_mode_gallery)).put("history", getString(R.string.platform_history))
                .put("games", getString(R.string.archive_games)).put("hasGames", LibraryNavigation.available(shelf) || getIntent().getBooleanExtra("museumGames", false))
                .put("sources", labels.getString("sources")).put("credit", labels.getString("imageCredit"))
                .put("open", getString(R.string.museum_open_action)).put("back", getString(R.string.menu_back)).put("section", section);
        JSONArray facts = new JSONArray();
        JSONObject specs = card.getJSONObject("specs"), values = glossary.getJSONObject("specValues").getJSONObject(lang);
        for (Iterator<String> keys = specs.keys(); keys.hasNext();) {
            String key = keys.next(), value = specs.getString(key);
            facts.put(new JSONArray().put(labels.getString(key)).put(values.optString(value, value)));
        }
        JSONArray reading = localizedReading(lang);
        data.put("facts", facts).put("reading", reading).put("aboutEdition", labels.getString("aboutEdition"))
                .put("illustration", labels.getString("illustration")).put("photograph", labels.getString("photograph"));
        if (state != null) data.put("scroll", state.getInt("readingY"));
        for (int i = 0; i < reading.length(); i++) {
            int chapter = i;
            exhibit.route("refs-" + i, () -> showSources(chapter));
        }
        exhibit.route("label-refs", () -> showSources(-2));
        if (extraNote != null && extraNote.has("sources")) {
            data.put("noteReferences", noteReferences());
            exhibit.route("note-refs", () -> showSources(-3));
        }
        exhibit.route("about", this::showAbout);
        for (String tab : new String[]{"overview", "history", "gallery", "games"}) {
            exhibit.route(tab, () -> {
                section = tab;
                if (games != null) games.visible("games".equals(tab));
                else if ("games".equals(tab)) games = new MuseumGames(this, exhibit, shelf);
                exhibit.evaluateJavascript("openSection('" + tab + "')", null);
            });
        }
        exhibit.route("sources", this::showSources);
        exhibit.route("credit", this::showCredit);
        data.put("waiting", getString(R.string.game_catalogue_wait));
        if ("games".equals(section)) games = new MuseumGames(this, exhibit, shelf);
        exhibit.show(data);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String label, int size, int role, Typeface font) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color(role));
        view.setTypeface(font);
        return view;
    }

    private Button action(String label, Runnable run) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(label);
        button.setTextColor(color(R.color.accent));
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setOnClickListener(v -> run.run());
        return button;
    }

    private void selectable(View view) {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, value, true);
        view.setBackgroundResource(value.resourceId);
    }

    private int color(int role) { return AppPalette.color(this, role); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private void rule(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(color(R.color.phone_line));
        parent.addView(line, MATCH, dp(1));
    }

    private String noteReferences() throws JSONException {
        String title = extraNote.optString("title");
        return labels.getString("sources") + (title.isEmpty() ? "" : " · " + title);
    }

    private void showSources() { showSources(-1); }

    private void showSources(int selected) {
        sourceSection = selected;
        JSONObject item = selected == -3 && extraNote != null ? extraNote : card;
        panel("sources", MuseumReferences.list(this, labels, item, selected, mediaLabel(), this::openLink));
    }

    private String mediaLabel() {
        String media = labels.optString("illustration");
        JSONObject photo = card.optJSONObject("photo");
        if (photo != null) media += "\n" + labels.optString("photograph") + " · "
                + photo.optString("author") + " · " + photo.optString("license");
        return media;
    }

    private void showAbout() {
        MuseumReferences.about(this, labels, card.optString("id"), mediaLabel());
    }

    private void showCredit() {
        String credit = card.optString("credit");
        Matcher match = CREDIT_LINK.matcher(credit);
        AlertDialog.Builder dialog = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(labels.optString("imageCredit"))
                .setMessage(mediaLabel() + "\n\n" + match.replaceAll("$1") + "\n" + card.optString("creditSource"))
                .setPositiveButton(Uri.parse(card.optString("creditSource")).getHost(),
                        (d, w) -> openLink(card.optString("creditSource")));
        if (match.reset().find()) {
            String license = match.group(2);
            dialog.setNeutralButton(match.group(1), (d, w) -> openLink(license));
        }
        panel("credit", dialog);
    }

    private void panel(String name, AlertDialog.Builder builder) {
        openPanel = name;
        AlertDialog dialog = builder.setNegativeButton(android.R.string.cancel, null).create();
        dialog.setOnDismissListener(d -> openPanel = null);
        dialog.setOnKeyListener((d, code, event) -> {
            if (code != KeyEvent.KEYCODE_BUTTON_B) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) dialog.dismiss();
            return true;
        });
        dialog.show();
    }

    private void openLink(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, url, Toast.LENGTH_LONG).show(); }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) modeKeys.reset();
    }

    private final MuseumModeKeys modeKeys = new MuseumModeKeys(this);

    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
        if (modern) modeKeys.motion(event, false);
        return super.dispatchGenericMotionEvent(event);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (modern && modeKeys.key(event, false)) return true;
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_BUTTON_B) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) finish();
            return true;
        }
        if (exhibit != null && exhibit.navigationKey(event)) return true;
        if (key == KeyEvent.KEYCODE_BUTTON_A && getCurrentFocus() != null && getCurrentFocus().isClickable()) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) getCurrentFocus().performClick();
            return true;
        }
        // ScrollView.arrowScroll keeps chapter links reachable between long paragraphs.
        return super.dispatchKeyEvent(event);
    }

    private final ru.playsoftware.j2meloader.ui.EdgeBackGesture edgeBack = new ru.playsoftware.j2meloader.ui.EdgeBackGesture();
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        android.view.MotionEvent cancel = modern ? edgeBack.cancelIfBack(event, getWindow().getDecorView()) : null;
        if (cancel == null) return super.dispatchTouchEvent(event);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override protected void onDestroy() {
        if (exhibit != null) {
            android.view.ViewGroup parent = (android.view.ViewGroup) exhibit.getParent();
            if (parent != null) parent.removeView(exhibit);
            exhibit.destroy();
        }
        super.onDestroy();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (exhibit != null) {
            exhibit.save(state);
            state.putString("section", section);
            state.putInt("readingY", Math.round(exhibit.getScrollY() / getResources().getDisplayMetrics().density));
        }
        state.putInt("sourceSection", sourceSection);
        if (scroll != null) state.putInt("scroll", scroll.getScrollY());
        state.putString("panel", openPanel);
    }
}
