// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.*;
import androidx.core.graphics.ColorUtils;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.DeviceControls;
import ru.playsoftware.j2meloader.ui.AppPalette;

/** Bundled museum presentation. Navigation stays in the Android activity stack. */
final class MuseumGallery extends WebView {
    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private final String page;
    private final Map<String,Runnable> routes = new HashMap<>();
    private final Set<Integer> images = java.util.Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<String,AppItem> gameIcons = new ConcurrentHashMap<>();
    private final Map<String,JSONObject> frameSources = new ConcurrentHashMap<>();
    private final Map<String,byte[]> museumMedia = new ConcurrentHashMap<>();
    private final Map<String,byte[]> covers = new ConcurrentHashMap<>();
    private String selection;
    private boolean loaded, pad;
    private JSONObject model;

    enum Page {
        HOME("/museum.html"), EXHIBIT("/exhibit.html"), TOURS("/tours.html"), EDITION("/edition.html"), HALLS("/halls.html");
        final String path;
        Page(String path) { this.path = path; }
    }

    MuseumGallery(Context context, Bundle state, Page screen) {
        super(context);
        page = ORIGIN + screen.path;
        selection = state == null ? "" : state.getString("galleryFocus", "");
        pad = state == null ? DeviceControls.connected(context) : state.getBoolean("galleryPad");
        setBackgroundColor(android.graphics.Color.TRANSPARENT);
        getSettings().setJavaScriptEnabled(true);
        getSettings().setAllowFileAccess(false);
        getSettings().setAllowContentAccess(false);
        getSettings().setBlockNetworkLoads(true);
        getSettings().setTextZoom(Math.round(100 * getResources().getConfiguration().fontScale));
        setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView web, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (local(uri)) {
                    byte[] media = museumMedia.get(uri.getPath());
                    if (media != null) {
                        String type = uri.getPath().endsWith(".jpg") ? "image/jpeg" : "image/webp";
                        return new WebResourceResponse(type, null, new java.io.ByteArrayInputStream(media));
                    }
                    byte[] cover = covers.get(uri.getPath());
                    if (cover != null)
                        return new WebResourceResponse("image/png", null, new java.io.ByteArrayInputStream(cover));
                    JSONObject frame = frameSources.get(uri.getPath());
                    if (frame != null) {
                        try {
                            byte[] bytes = EditionMedia.fetch(getContext(), frame);
                            return new WebResourceResponse("image/png", null, new java.io.ByteArrayInputStream(bytes));
                        } catch (java.io.IOException | java.util.concurrent.CancellationException unavailable) {
                            return new WebResourceResponse("text/plain", "UTF-8", 503, "Unavailable", null, null);
                        }
                    }
                    switch (uri.getPath()) {
                        case "/exhibit.html": return raw(R.raw.museum_exhibit_page, "text/html");
                        case "/exhibit.css": return raw(R.raw.museum_exhibit_style, "text/css");
                        case "/exhibit.js": return raw(R.raw.museum_exhibit_script, "application/javascript");
                        case "/edition.html": return raw(R.raw.archive_edition_page, "text/html");
                        case "/edition.js": return raw(R.raw.archive_edition_script, "application/javascript");
                        case "/edition.css": return raw(R.raw.archive_edition_style, "text/css");
                        case "/halls.html": return raw(R.raw.museum_halls_page, "text/html");
                        case "/halls.js": return raw(R.raw.museum_halls_script, "application/javascript");
                        case "/halls.css": return raw(R.raw.museum_halls_style, "text/css");
                        case "/navigation.js": return raw(R.raw.museum_navigation, "application/javascript");
                        case "/tours.html": return raw(R.raw.museum_tours_page, "text/html");
                        case "/tours.css": return raw(R.raw.museum_tours_style, "text/css");
                        case "/scenes.js": return raw(R.raw.museum_scenes, "application/javascript");
                        case "/tours.js": return raw(R.raw.museum_tours_script, "application/javascript");
                        case "/museum.html": return raw(R.raw.museum_home_page, "text/html");
                        case "/museum.css": return raw(R.raw.museum_home_style, "text/css");
                        case "/museum.js": return raw(R.raw.museum_home_script, "application/javascript");
                    }
                    if (screen == Page.EXHIBIT && uri.getPath().matches("/museum-photos/[a-z0-9-]+\\.jpg")) {
                        try {
                            return new WebResourceResponse("image/jpeg", null, getResources().getAssets().open(uri.getPath().substring(1)));
                        } catch (java.io.IOException ignored) { }
                    }
                    if (screen == Page.EDITION && uri.getPath().matches("/archive/edition-frames/[a-f0-9]{64}/[0-9]+\\.(png|jpg)")) {
                        String asset = uri.getPath().substring(1);
                        try {
                            return new WebResourceResponse(asset.endsWith(".png") ? "image/png" : "image/jpeg",
                                    null, getResources().getAssets().open(asset));
                        } catch (java.io.IOException ignored) { }
                    }
                    if (screen == Page.EXHIBIT && uri.getPath().startsWith("/icon/")) {
                        // Only serve downsampled pixels from a known library entry, never a URL-supplied path.
                        AppItem item = gameIcons.get(uri.getLastPathSegment());
                        if (item != null) try {
                            android.graphics.Bitmap image = IconArtUtils.loadLargeIcon(item.getImagePathExt(), 128);
                            if (image == null) image = IconArtUtils.decodeForDisplay(item.getCoverPathExt(), 128);
                            if (image != null) {
                                java.io.ByteArrayOutputStream pixels = new java.io.ByteArrayOutputStream();
                                image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, pixels);
                                return new WebResourceResponse("image/png", null,
                                        new java.io.ByteArrayInputStream(pixels.toByteArray()));
                            }
                        } catch (RuntimeException ignored) { /* fall back to device artwork */ }
                    }
                    if (uri.getPath().startsWith("/art/")) {
                        try {
                            int id = Integer.parseInt(uri.getLastPathSegment());
                            if (images.contains(id)) {
                                TypedValue file = new TypedValue();
                                getResources().getValue(id, file, true);
                                String mime = java.net.URLConnection.guessContentTypeFromName(file.string.toString());
                                return raw(id, mime == null ? "image/webp" : mime);
                            }
                        } catch (NumberFormatException ignored) { }
                    }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 404, "Not found", null, null);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (request.isForMainFrame() && local(uri) && uri.getPath().startsWith("/open/")) {
                    Runnable action = routes.get(uri.getLastPathSegment());
                    if (action != null) {
                        if (!pad) ru.playsoftware.j2meloader.ui.MenuAudio.play(R.raw.menu_open);
                        selection = uri.getQueryParameter("focus");
                        action.run();
                    }
                }
                return true;
            }
            @Override public void onPageFinished(WebView web, String url) {
                if (page.equals(url)) { loaded = true; display(); }
            }
        });
        loadUrl(page);
    }
    private boolean local(Uri uri) {
        return "https".equals(uri.getScheme()) && "appassets.androidplatform.net".equals(uri.getAuthority()) && uri.getPath() != null;
    }
    private WebResourceResponse raw(int id, String type) {
        return new WebResourceResponse(type, type.startsWith("image/") ? null : "UTF-8", getResources().openRawResource(id));
    }
    int image(int id) { if (id != 0) images.add(id); return id; }
    String museumCover(String id, String encoded) {
        String path = "tour/" + id + ".webp";
        museumMedia.put("/art/" + path, java.util.Base64.getDecoder().decode(encoded));
        return path;
    }
    void museumPhoto(String id, String encoded) {
        museumMedia.put("/museum-photos/" + id + ".jpg", java.util.Base64.getDecoder().decode(encoded));
    }
    String cover(JSONObject game) {
        if (game == null || !game.has("thumbnail")) return null;
        String path = "cover/" + game.optString("sha256");
        covers.put("/" + path, java.util.Base64.getDecoder().decode(game.optString("thumbnail")));
        return path;
    }
    org.json.JSONArray editionFrames(JSONObject game) {
        String digest = game.optString("sha256");
        org.json.JSONArray frames = new org.json.JSONArray();
        if (!digest.matches("[a-f0-9]{64}")) return frames;
        org.json.JSONArray remote = game.optJSONArray("frames");
        if (remote != null) {
            for (int i = 0; i < remote.length(); i++) {
                JSONObject record = remote.optJSONObject(i);
                String src = "frame/" + record.optString("sha256");
                frameSources.put("/" + src, record);
                frames.put(src);
            }
            return frames;
        }
        String directory = "archive/edition-frames/" + digest;
        try {
            String[] names = getResources().getAssets().list(directory);
            if (names != null) {
                java.util.Arrays.sort(names);
                for (String name : names) if (name.matches("[0-9]+\\.(png|jpg)")) frames.put(directory + "/" + name);
            }
        } catch (java.io.IOException ignored) { }
        return frames;
    }
    void route(String name, Runnable action) { routes.put(name, action); }
    private static String css(int color) { return String.format(Locale.ROOT,"#%06x",color & 0xffffff); }
    void show(JSONObject data) throws JSONException {
        Context c = getContext();
        int bg = AppPalette.color(c, R.color.background);
        boolean dark = ColorUtils.calculateLuminance(bg) < .4;
        String palette = AppPalette.selected(c);
        boolean signature = "classic".equals(palette) || "amoled".equals(palette);
        int accent = signature && ru.playsoftware.j2meloader.util.AppearanceContext.accent(c).isEmpty() ? (dark ? 0xffd3b2ff : 0xff684190) : AppPalette.color(c, R.color.accent);
        data.put("lighting", AppPalette.lighting(c)).put("dark", dark).put("oled", "amoled".equals(palette) || "midnight".equals(palette)).put("bg", css("classic".equals(palette) && dark ? 0xff15111e : bg))
                .put("surface", css(ColorUtils.blendARGB(AppPalette.color(c,R.color.config_card),accent,.14f)))
                .put("accent", css(accent)).put("on-accent", css(AppPalette.onAccent(accent)))
                .put("ink", css(AppPalette.color(c,R.color.text_primary))).put("dim", css(AppPalette.color(c,R.color.text_secondary)))
                .put("lang",getResources().getConfiguration().getLocales().get(0).toLanguageTag())
                .put("controller",pad).put("focus", selection);
        data.put("nativeBars", header != null);
        model = data;
        display();
    }
    void clearGameLinks() {
        gameIcons.clear();
        routes.keySet().removeIf(key -> key.startsWith("item-") || key.startsWith("action-item-"));
    }
    void gameIcon(String id, AppItem item) { gameIcons.put(id, item); }

    private String gameRows;
    void games(org.json.JSONArray rows, String status) {
        String next = "renderGames(" + rows + "," + JSONObject.quote(status) + ")";
        if (next.equals(gameRows)) return;
        gameRows = next;
        if (loaded && model != null) evaluateJavascript(next, null);
    }
    private void display() {
        if (loaded && model != null) {
            evaluateJavascript("renderMuseum(" + model.toString() + ")", null);
            if (gameRows != null) evaluateJavascript(gameRows, null);
            if (!model.optBoolean("editing") && (header == null || (!header.hasFocus() && !dock.hasFocus()))) requestFocus();
        }
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) pad = false;
        return super.dispatchTouchEvent(e);
    }
    private View header, dock;

    void bindBars(View header, View dock, int selected) {
        this.header = header;
        this.dock = dock;
        route("toolbar", () -> header.findViewById(R.id.library_search_toggle).requestFocusFromTouch());
        route("dock", () -> dock.findViewWithTag(selected).requestFocusFromTouch());
    }

    boolean navigationKey(KeyEvent event) {
        if (header != null && (header.hasFocus() || dock.hasFocus())) {
            int key = event.getKeyCode();
            if (key == (header.hasFocus() ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP)) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) requestFocusFromTouch();
                return true;
            }
            if (key == KeyEvent.KEYCODE_BUTTON_A) {
                View target = header.hasFocus() ? header.findFocus() : dock.findFocus();
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) target.performClick();
                return true;
            }
            return false;
        }
        String action;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: action = "left"; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: action = "right"; break;
            case KeyEvent.KEYCODE_DPAD_UP: action = "up"; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: action = "down"; break;
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: action = "open"; break;
            default: return false;
        }
        boolean open = "open".equals(action);
        if (loaded && model != null && (open ? event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()
                : event.getAction() == KeyEvent.ACTION_DOWN)) {
            pad = true;
            String handler = page.endsWith(Page.EDITION.path) ? "editionKey" : "museumKey";
            evaluateJavascript(handler + "('" + action + "')", null);
        }
        return true;
    }
    void save(Bundle state) { state.putString("galleryFocus",selection); state.putBoolean("galleryPad",pad); }
}
