/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;

/** Root library content. The header and its commands belong to the library fragment. */
public final class PlatformGridView extends LinearLayout {
    static final String STARTUP = "pref_platform_launcher";
    private static final int[] ART = {0, R.drawable.sticker_java, R.drawable.sticker_mophun,
            R.drawable.sticker_symbian, R.drawable.sticker_ngage, R.drawable.sticker_wipi};
    private final ScrollView scroll;
    private final GridLayout grid;
    private final EditText search;
    private final LinearLayout searchRow;
    private final Button genreButton;
    private final java.util.Set<String> selected = new java.util.LinkedHashSet<>();
    void browseGenre(String id) {
        if (!isSearching()) setSearching(true);
        search.setText("");
        selected.clear(); selected.add(id);
        GenrePicker.label(genreButton, selected);
        refresh(); focusCollection();
    }
    void genresChanged() { refresh(); }
    private void applyGenreFilter() { refresh(); if (!matches.isEmpty()) focusCollection(); }
    java.util.ArrayList<String> genreSelection() { return new java.util.ArrayList<>(selected); }
    void restoreGenres(java.util.ArrayList<String> ids) {
        if (ids == null) return;
        selected.clear();
        selected.addAll(ids);
        GenrePicker.label(genreButton,selected);
        refresh();
    }
    void actions(Consumer<AppItem> open) {
        results.setOnItemLongClickListener((parent,row,pos,id) -> {
            open.accept(matches.getItem(pos)); return true;
        });
    }
    AppItem focusedResult() {
        return isSearching() && results.hasFocus() ? (AppItem) results.getSelectedItem() : null;
    }
    private final ListView results;
    private final TextView empty;
    private final ArrayAdapter<AppItem> matches;
    private List<AppItem> games = Collections.emptyList();
    private final View[] tiles = new View[LibraryQuery.PLATFORMS.length];
    private final boolean[] populated = new boolean[tiles.length];
    private final android.graphics.ColorMatrixColorFilter grayscale;
    private boolean showEmpty;
    private boolean loaded;
    private IntConsumer setupPlatform;
    private IntConsumer openPlatform;
    private Consumer<AppItem> play;

    public PlatformGridView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        scroll = new ScrollView(context);
        grid = new GridLayout(context);
        grid.setPadding(dp(6), dp(8), dp(6), dp(8));
        scroll.addView(grid);
        addView(scroll, new LayoutParams(-1, -1));
        android.graphics.ColorMatrix colors = new android.graphics.ColorMatrix();
        colors.setSaturation(0);
        grayscale = new android.graphics.ColorMatrixColorFilter(colors);
        for (int id = 1; id < LibraryQuery.PLATFORMS.length; id++) {
            if (LibraryNavigation.available(id)) tiles[id] = sticker(id);
        }
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r - l != or - ol || b - t != ob - ot) layoutStickers(r - l, b - t);
        });
        search = new EditText(context);
        search.setSingleLine();
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        search.setHint(R.string.search_all_games);
        search.setPadding(dp(14), 0, dp(12), 0);
        searchRow = new LinearLayout(context);
        searchRow.addView(search,new LayoutParams(0,dp(48),1));
        genreButton = GenrePicker.filter(context,selected,this::applyGenreFilter, () ->
                new GenreBatch(context,LibraryQuery.select(games,collectionCategory,0,""),this::refresh));
        searchRow.addView(genreButton);
        addView(searchRow, new LayoutParams(-1,dp(48)));
        results = new ListView(context);
        matches = new ArrayAdapter<AppItem>(context, android.R.layout.simple_list_item_2, android.R.id.text1) {
            @Override public View getView(int pos, View recycled, ViewGroup parent) {
                View row = super.getView(pos, recycled, parent);
                AppItem item = getItem(pos);
                ((TextView) row.findViewById(android.R.id.text1)).setText(item.getTitle());
                ((TextView) row.findViewById(android.R.id.text2)).setText(LibraryQuery.PLATFORMS[LibraryQuery.platform(item)]);
                return row;
            }
        };
        results.setAdapter(matches);
        results.setOnItemClickListener((parent, row, pos, id) -> play.accept(matches.getItem(pos)));
        addView(results, new LayoutParams(-1, -2));
        empty = new TextView(context);
        empty.setText(R.string.platform_search_empty);
        empty.setGravity(Gravity.CENTER);
        empty.setMinHeight(dp(64));
        empty.setPadding(dp(16), dp(8), dp(16), dp(8));
        addView(empty, new LayoutParams(-1, -2));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refresh(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        setSearching(false);
    }

    void bind(IntConsumer open, IntConsumer setup, Consumer<AppItem> launch) {
        openPlatform = open;
        setupPlatform = setup;
        play = launch;
    }

    void setGames(List<AppItem> items) {
        games = items;
        loaded = true;
        java.util.Arrays.fill(populated, false);
        for (AppItem item : items) {
            int id = LibraryQuery.platform(item);
            if (LibraryQuery.countsAsGame(id, item)) populated[id] = true;
        }
        updateTiles();
        if (isSearching()) refresh();
    }

    void setShowEmpty(boolean enabled) {
        showEmpty = enabled;
        updateTiles();
    }

    private void updateTiles() {
        // Detached tiles retain their old column spec when the compact grid shrinks.
        grid.setColumnCount(GridLayout.UNDEFINED);
        int position = 0;
        for (int id = 1; id < tiles.length; id++) {
            LinearLayout tile = (LinearLayout) tiles[id];
            if (tile == null) continue;
            if (!loaded || (!populated[id] && !showEmpty)) {
                if (tile.getParent() == grid) grid.removeView(tile);
                continue;
            }
            if (tile.getParent() == null) grid.addView(tile, position);
            position++;
            ImageView image = (ImageView) tile.getChildAt(0);
            image.setColorFilter(populated[id] ? null : grayscale);
            image.setImageAlpha(populated[id] ? 255 : 155);
            tile.setContentDescription(populated[id] ? LibraryQuery.PLATFORMS[id]
                    : getResources().getString(R.string.platform_without_games, LibraryQuery.PLATFORMS[id]));
            updateLabel(tile, id);
        }
        layoutStickers(scroll.getWidth(), scroll.getHeight());
        if (!isSearching()) showGrid();
    }

    private void showGrid() {
        boolean noTiles = loaded && grid.getChildCount() == 0;
        scroll.setVisibility(noTiles ? GONE : VISIBLE);
        empty.setText(R.string.platform_empty_hint);
        empty.setVisibility(noTiles ? VISIBLE : GONE);
    }

    private void updateLabel(LinearLayout tile, int id) {
        ((TextView) tile.getChildAt(1)).setTextColor(AppPalette.color(getContext(), tile.isFocused()
                ? R.color.accent : populated[id] ? R.color.text_primary : R.color.text_secondary));
    }

    private int collectionCategory;
    int collectionCategory() { return collectionCategory; }

    void openCollection(int category) {
        collectionCategory = category;
        search.setHint(R.string.search);
        scroll.setVisibility(GONE);
        searchRow.setVisibility(VISIBLE);
        refresh();
    }

    void focusCollection() {
        if (!matches.isEmpty()) {
            results.setSelection(0);
            results.requestFocus();
        } else search.requestFocus();
    }

    boolean openSelectedResult() {
        if (!isSearching() || !results.hasFocus() || results.getSelectedItemPosition() < 0) return false;
        play.accept(matches.getItem(results.getSelectedItemPosition()));
        return true;
    }

    boolean isSearching() { return searchRow.getVisibility() == VISIBLE; }

    void setSearching(boolean enabled) {
        collectionCategory = AppsListAdapter.CATEGORY_LIBRARY;
        search.setHint(R.string.search_all_games);
        scroll.setVisibility(enabled ? GONE : VISIBLE);
        searchRow.setVisibility(enabled ? VISIBLE : GONE);
        if (!enabled) { selected.clear(); GenrePicker.label(genreButton,selected); }
        if (enabled) {
            refresh();
            search.requestFocus();
            search.post(() -> { if (isSearching() && search.hasFocus()) keyboard().showSoftInput(search, InputMethodManager.SHOW_IMPLICIT); });
        } else {
            if (search.hasFocus()) keyboard().hideSoftInputFromWindow(search.getWindowToken(), 0);
            search.setText("");
            results.setVisibility(GONE);
            showGrid();
        }
    }

    String query() { return search.getText().toString(); }

    void restoreSearch(String query, int category) {
        if (category == AppsListAdapter.CATEGORY_LIBRARY) setSearching(true);
        else openCollection(category);
        search.setText(query);
        search.setSelection(search.length());
    }

    private InputMethodManager keyboard() {
        return (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    private void refresh() {
        if (!isSearching()) return;
        matches.setNotifyOnChange(false);
        matches.clear();
        matches.addAll(LibraryQuery.select(games, collectionCategory, 0, 0, search.getText().toString(), GameGenres.get(getContext()), selected));
        matches.notifyDataSetChanged();
        results.setVisibility(matches.isEmpty() ? GONE : VISIBLE);
        empty.setText(selected.isEmpty() && collectionCategory == AppsListAdapter.CATEGORY_FAVORITES && search.length() == 0 && selected.isEmpty()
                ? R.string.library_no_favorites : R.string.platform_search_empty);
        empty.setVisibility(matches.isEmpty() ? VISIBLE : GONE);
    }

    boolean openFocusedHistory() {
        View tile = grid.getFocusedChild();
        return tile != null && tile.performLongClick();
    }

    boolean focusPlatform(int id) {
        View target = grid.findViewWithTag(id);
        if (target == null && grid.getChildCount() > 0) target = grid.getChildAt(0);
        return target != null && target.requestFocusFromTouch();
    }

    private void layoutStickers(int w, int h) {
        if (w <= 0 || h <= 0) return;
        int width = w - grid.getPaddingLeft() - grid.getPaddingRight();
        int count = grid.getChildCount();
        if (count == 0) return;
        int cols = Math.min(count, Math.max(1, width / dp(146)));
        if (cols == 4 && (count == 5 || count == 9)) cols = 3;
        int rows = (count + cols - 1) / cols;
        int height = Math.max(dp(136), Math.min(dp(234), (h - dp(16)) / rows));
        grid.setColumnCount(GridLayout.UNDEFINED);
        for (int i = 0; i < count; i++) {
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(i / cols), GridLayout.spec(i % cols));
            lp.setMargins(dp(5), dp(5), dp(5), dp(5));
            lp.width = width / cols - dp(10);
            lp.height = height - dp(10);
            View tile = grid.getChildAt(i);
            tile.setLayoutParams(lp);
            int rowSize = Math.min(cols, count - (i / cols) * cols);
            tile.setTranslationX((cols - rowSize) * (width / cols) / 2f);
        }
        grid.setColumnCount(cols);
    }

    static int stickerResource(Context context, int id) {
        return id < ART.length ? ART[id] : context.getResources().getIdentifier(
                id == 6 ? "sticker_dingoo" : id == 7 ? "sticker_gemei" : id == 8 ? "sticker_piece" : id == 9 ? "sticker_gp32" : id == 10 ? "sticker_supervision" : id == 11 ? "sticker_megaduck" : id == 12 ? "sticker_cybiko" : id == 13 ? "sticker_flash" : id == 14 ? "sticker_gamate" : id == 15 ? "sticker_gameking" : id == 16 ? "sticker_palm" : id == 17 ? "sticker_mre" : id == 18 ? "sticker_webos" : id == 19 ? "sticker_firefox" : id == 20 ? "sticker_kaios" : id == 21 ? "sticker_portfolio" : id == 22 ? "sticker_pocketpc" : id == 90 ? "sticker_zune" : id == 89 ? "sticker_nspire" : id == 88 ? "sticker_motomagx" : id == 87 ? "sticker_motoezx" : id == 86 ? "sticker_prizm" : id == 85 ? "sticker_casio" : id == 84 ? "sticker_adobeflash" : id == 83 ? "sticker_tinyarcade" : id == 82 ? "sticker_gamebuinometa" : id == 81 ? "sticker_bb10" : id == 80 ? "sticker_explorer" : id == 79 ? "sticker_didj" : id == 78 ? "sticker_zaurus" : id == 77 ? "sticker_wqx" : id == 76 ? "sticker_bbk" : id == 75 ? "sticker_lavax" : id == 74 ? "sticker_spmp8000" : id == 73 ? "sticker_exen" : id == 72 ? "sticker_coolbar" : id == 71 ? "sticker_mrp" : id == 70 ? "sticker_snowfish" : id == 69 ? "sticker_picosystem" : id == 68 ? "sticker_danger" : id == 67 ? "sticker_bada" : id == 66 ? "sticker_wp7" : id == 65 ? "sticker_sailfish" : id == 63 ? "sticker_maemo" : id == 64 ? "sticker_meego" : id == 62 ? "sticker_nokiageos" : id == 61 ? "sticker_pmb887x" : id == 60 ? "sticker_blackberry" : id == 59 ? "sticker_gnex" : id == 58 ? "sticker_caanoo" : id == 57 ? "sticker_wiz" : id == 56 ? "sticker_gp2x" : id == 55 ? "sticker_zeebo" : id == 54 ? "sticker_brew" : id == 53 ? "sticker_leapster" : id == 52 ? "sticker_vsmile" : id == 51 ? "sticker_ezplus" : id == 50 ? "sticker_star" : id == 49 ? "sticker_zodiac" : id == 48 ? "sticker_newton" : id == 47 ? "sticker_psion3" : id == 46 ? "sticker_picopad" : id == 45 ? "sticker_pewpew" : id == 44 ? "sticker_playdate" : id == 43 ? "sticker_gamecom" : id == 42 ? "sticker_rzone" : id == 41 ? "sticker_tigerlcd" : id == 40 ? "sticker_gamewatch" : id == 39 ? "sticker_tamagotchi" : id == 38 ? "sticker_brick_e23" : id == 37 ? "sticker_microvision" : id == 36 ? "sticker_makecode" : id == 35 ? "sticker_tizen" : id == 34 ? "doja" : id == 33 ? "jsky" : id == 32 ? "sticker_espboy" : id == 31 ? "sticker_thumby_color" : id == 30 ? "sticker_thumby" : id == 29 ? "sticker_epoch" : id == 28 ? "sticker_hartung" : id == 27 ? "sticker_pokitto" : id == 26 ? "sticker_gamebuino" : id == 25 ? "sticker_arduboy" : id == 24 ? "sticker_iphone" : "sticker_gizmondo", "drawable", context.getPackageName());
    }

    private View sticker(int id) {
        Context context = getContext();
        LinearLayout tile = new LinearLayout(context);
        tile.setTag(id);
        tile.setOrientation(VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(10), dp(8), dp(10), dp(8));
        tile.setDefaultFocusHighlightEnabled(false);
        tile.setFocusable(true);
        tile.setContentDescription(LibraryQuery.PLATFORMS[id]);
        tile.setOnClickListener(v -> (populated[id] ? openPlatform : setupPlatform).accept(id));
        StickerImage image = new StickerImage(context);
        image.setPadding(dp(6), dp(6), dp(6), dp(6));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int art = stickerResource(context, id);
        image.setImageResource(art);
        if (art != 0 && PlatformHistoryActivity.cardId(id) != null) {
            tile.setTooltipText(context.getString(R.string.platform_history_shortcut));
            tile.setOnLongClickListener(v -> {
                tile.requestFocusFromTouch();
                context.startActivity(new android.content.Intent(context, PlatformHistoryActivity.class)
                        .putExtra("art", art).putExtra("shelf", id));
                return true;
            });
        }
        image.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(image, new LayoutParams(-1, 0, 1));
        TextView label = new TextView(context);
        label.setText(id == 8 ? "Aquaplus\nP/ECE" : id == 29 ? "Epoch Game\nPocket Computer" : LibraryQuery.PLATFORMS[id]);
        label.setTextSize(id == 29 ? 14 : 17);
        label.setTextColor(AppPalette.color(context, R.color.text_primary));
        label.setGravity(Gravity.CENTER);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        label.setPadding(0, dp(5), 0, 0);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        tile.addView(label, new LayoutParams(-1, -2));
        tile.setOnFocusChangeListener((v, focused) -> {
            image.highlight(focused);
            updateLabel(tile, id);
        });
        return tile;
    }

    /** Draw the accent around the actual silhouette, including irregular handheld shapes. */
    private static final class StickerImage extends androidx.appcompat.widget.AppCompatImageView {
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final int[] offset = new int[2];
        private Bitmap mask;
        private boolean highlighted;

        StickerImage(Context context) {
            super(context);
            glow.setColor(AppPalette.color(context, R.color.accent));
        }

        void highlight(boolean focused) {
            highlighted = focused;
            String lighting = AppPalette.lighting(getContext());
            glow.setAlpha("none".equals(lighting) ? 0 : "expressive".equals(lighting) ? 255 : 165);
            if (focused && glow.getAlpha() > 0 && mask == null && getDrawable() instanceof BitmapDrawable) {
                Bitmap source = ((BitmapDrawable) getDrawable()).getBitmap();
                Paint blur = new Paint(Paint.ANTI_ALIAS_FLAG);
                float radius = Math.max(source.getWidth(), source.getHeight()) * 0.035f;
                blur.setMaskFilter(new BlurMaskFilter(radius, BlurMaskFilter.Blur.SOLID));
                mask = source.extractAlpha(blur, offset);
            }
            float scale = focused ? 1.12f : 1f;
            animate().scaleX(scale).scaleY(scale).setDuration(150).start();
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (highlighted && mask != null) {
                int save = canvas.save();
                canvas.translate(getPaddingLeft(), getPaddingTop());
                canvas.concat(getImageMatrix());
                canvas.drawBitmap(mask, offset[0], offset[1], glow);
                canvas.restoreToCount(save);
            }
            super.onDraw(canvas);
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
