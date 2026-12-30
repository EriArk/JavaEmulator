package ru.playsoftware.j2meloader.input;

import ru.playsoftware.j2meloader.config.GameEdits;
import ru.playsoftware.j2meloader.config.ProfileModel;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.ModernPopup;

/** A single controller- and touch-accessible entry point for in-game options. */
public final class GameMenuDialog extends Dialog {
    private GameEdits edits;
    private EditorSave exit;
    public String currentPage() { return pageTitle; }
    public void bindGame(GameEdits edits) { this.edits = edits; }
    String scopeTitle() {
        return android.text.TextUtils.isEmpty(game) ? text(R.string.edit_here) : game;
    }
    GameEdits editsFor(ProfileModel model) {
        return edits != null && edits.draft == model ? edits : null;
    }

    public void saveActions(GameEdits session, String testLabel, Runnable test, Runnable back) {
        bindGame(session);
        Runnable accept = new Runnable() {
            public void run() {
                if (session.protectedChange()) { test.run(); return; }
                if (EditorSave.result(GameMenuDialog.this, session.save(GameEdits.Scope.PAGE, session.draft), this))
                    back.run();
            }
        };
        decisionButtons(new String[]{text(R.string.save), text(R.string.layout_preview_only)}, new Runnable[]{accept, test});
        exit = new EditorSave(this, scopeTitle(), () -> session.dirty(GameEdits.Scope.PAGE, session.draft), accept);
        exit.setTestLabel(session::protectedChange, testLabel, (Button) decisions.getChildAt(0), decisions.getChildAt(1));
        exit.bind(decisions.getChildAt(0));
    }

    public void protectProfile(String name, java.util.function.BooleanSupplier dirty, Runnable save, Runnable back) {
        exit = new EditorSave(this, name, dirty, save);
        setBackAction(() -> leaveGameSettings(back));
    }

    public void leaveGameSettings(Runnable discard) {
        if (exit == null) discard.run(); else exit.leave(discard);
    }

    @Override public void cancel() {
        leaveGameSettings(super::cancel);
    }

    private final ModernPopup popup;
    private LinearLayout content, header;
    private boolean dock;
    private Button dockResume;
    private LinearLayout decisions;
    private TextView heading;
    private TextView subtitle;
    private ImageButton navigation;
    private ScrollView scroll;
    private View defaultAction;
    private View pendingDefaultFocus;
    private Runnable backAction;
    private final String game;
    private Dialog editor;
    private boolean edgePanel;
    private android.widget.ImageView artwork;
    private String pageTitle;
    private final java.util.Map<String, String> pageFocus = new java.util.HashMap<>();
    private final java.util.Map<String, Integer> pageScroll = new java.util.HashMap<>();
    private String restoreAction;
    private int restoreScroll;
    private Runnable pageCleanup;
    private boolean picturePreview;
    private boolean confirmation;
    private boolean cancelAllowed = true;
    private int layoutOrientation = -1;
    private int layoutWidth = -1;
    private int layoutHeight = -1;
    private float layoutDensity;
    private final androidx.lifecycle.Lifecycle hostLifecycle;
    private final androidx.lifecycle.LifecycleEventObserver hostObserver = (source, event) -> {
        if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) dismiss();
    };
    public void setPageCleanup(Runnable cleanup) {
        pageCleanup = cleanup; picturePreview = cleanup != null;
        if (isShowing()) { updateWindowLayout(); getWindow().getDecorView().requestLayout(); }
    }
    public void cancelPreviewPage() { if (pageCleanup != null) dismiss(); }
    public void finishPagePreview() {
        Runnable cleanup = pageCleanup; pageCleanup = null;
        if (cleanup != null) cleanup.run();
        picturePreview = false;
        if (isShowing()) updateWindowLayout();
    }
    /** Opt in screen by screen; does not change emulator pause/input ownership. */
    public void useEdgePanel() { edgePanel = true; if (isShowing()) updateWindowLayout(); }
    public void editTouchLayout(ru.playsoftware.j2meloader.config.ProfileModel draft, Runnable done) {
        editTouchLayout(draft, done, false, null);
    }
    public void editGameHandle(ru.playsoftware.j2meloader.config.ProfileModel draft, Runnable done) {
        editTouchLayout(draft, done, true, null);
    }
    public void editTouchLayout(ru.playsoftware.j2meloader.config.ProfileModel draft, Runnable done, boolean handle, android.graphics.Bitmap frame) {
        if (editor != null) editor.dismiss();
        TouchLayoutEditor layout = new TouchLayoutEditor(getContext(), draft, done, handle, frame);
        layout.bind(editsFor(draft), scopeTitle());
        editor = layout;
        editor.setOnDismissListener(d -> { if (editor == layout) editor = null; });
        editor.show();
    }
    public void editZones(ru.playsoftware.j2meloader.config.ProfileModel draft, android.graphics.Bitmap frame, Runnable done) {
        if (editor != null) editor.dismiss();
        Dialog zones = TouchZoneEditor.open(getContext(), draft, frame, done, editsFor(draft), scopeTitle());
        editor = zones;
        if (zones != null) zones.setOnDismissListener(d -> { if (editor == zones) editor = null; });
    }

    public void editKeypad(ProfileModel draft, Runnable done) {
        LegacyKeypadEditor keypad = new LegacyKeypadEditor(getContext(), draft, done);
        keypad.bind(editsFor(draft), scopeTitle());
        editor = keypad;
        keypad.setOnDismissListener(d -> { if (editor == keypad) editor = null; });
        keypad.show();
    }

    public void editPhysicalMapping(ru.playsoftware.j2meloader.config.ProfileModel draft, Runnable done) {
        if (editor != null) editor.dismiss();
        draft.ensureKeyMappingProfiles();
        GameEdits session = editsFor(draft);
        EditorSave[] guard = new EditorSave[1];
        final ControllerMapperView[] mapper = new ControllerMapperView[1];
        Dialog dialog = new Dialog(getContext()) {
            @Override public Bundle onSaveInstanceState() {
                Bundle state = new Bundle();
                mapper[0].snapshot(state);
                return state;
            }
            @Override public void onRestoreInstanceState(Bundle state) { mapper[0].restoreDraft(state); }
            @Override public void cancel() {
                if (guard[0] == null) super.cancel(); else guard[0].leave(this::dismiss);
            }
            @Override public boolean dispatchKeyEvent(KeyEvent event) {
                return mapper[0].handleKey(event) || super.dispatchKeyEvent(event);
            }
            @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
                if ((event.getSource() & android.view.InputDevice.SOURCE_JOYSTICK) == android.view.InputDevice.SOURCE_JOYSTICK) {
                    mapper[0].captureAxes(event); return true;
                }
                return super.dispatchGenericMotionEvent(event);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        mapper[0] = new ControllerMapperView(getContext(), session == null ? text(R.string.game_controller_mapping) : scopeTitle(),
                draft.keyMappingProfiles, draft.activeKeyMappingProfile, new ControllerMapperView.Listener() {
            public void save(java.util.ArrayList<ru.playsoftware.j2meloader.config.ProfileModel.KeyMappingProfile> profiles, int active) {
                if (session != null) { mapper[0].acceptChanges(); return; }
                draft.keyMappingProfiles = profiles; draft.setActiveKeyMappingProfile(active);
                dialog.dismiss(); done.run();
            }
            public void cancel() { dialog.cancel(); }
        });
        if (modern()) mapper[0].useQuickPicker(draft.controllerTouchZones);
        mapper[0].setPlatform(draft.platformControls);
        if (session == null) mapper[0].setSaveLabel(text(R.string.controls_use_mapping));
        else guard[0] = mapper[0].bindSave(dialog, session, scopeTitle(), done);
        editor=dialog;
        dialog.setContentView(mapper[0]);
        dialog.setOnDismissListener(d -> { if(editor==dialog) editor=null; });
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
        ru.playsoftware.j2meloader.ui.MenuLayout.watchDialog(dialog);
    }
    Dialog activeEditor() { return editor; }
    public Bundle savePageState() {
        Bundle state = new Bundle();
        state.putInt("scroll", scroll.getScrollY());
        View focus = getCurrentFocus();
        CharSequence label = focus instanceof Button ? ((Button) focus).getText()
                : focus == null ? null : focus.getContentDescription();
        if (label != null) state.putString("focus", label.toString());
        if (editor != null && editor.isShowing()) state.putBundle("editor", editor.onSaveInstanceState());
        return state;
    }

    public void restorePosition(Bundle state, String title) {
        pageScroll.put(title, state.getInt("scroll"));
        pageFocus.put(title, state.getString("focus"));
    }

    public void restoreGameEditor(Bundle state, ru.playsoftware.j2meloader.config.ProfileModel draft, Runnable done) {
        if (state == null) return;
        if (state.containsKey("mappings")) editPhysicalMapping(draft, done);
        else if (state.containsKey("touchDraft")) editTouchLayout(draft, done, state.getBoolean("handleMode"), null);
        else return;
        editor.onRestoreInstanceState(state);
    }
    @Override public void dismiss() {
        finishPagePreview();
        if (editor != null) { editor.dismiss(); editor = null; }
        super.dismiss();
    }
    public GameMenuDialog(Context context, String game) {
        super(context); this.game = game;
        Context host = context;
        while (host instanceof android.content.ContextWrapper
                && !(host instanceof androidx.lifecycle.LifecycleOwner)) {
            host = ((android.content.ContextWrapper) host).getBaseContext();
        }
        hostLifecycle = host instanceof androidx.lifecycle.LifecycleOwner
                ? ((androidx.lifecycle.LifecycleOwner) host).getLifecycle() : null;
        ru.playsoftware.j2meloader.ui.AppPalette.apply(getContext());
        popup = ModernPopup.forContext(getContext());
        requestWindowFeature(Window.FEATURE_NO_TITLE);
    }
    @Override protected void onStart() {
        super.onStart();
        if (hostLifecycle != null) hostLifecycle.addObserver(hostObserver);
    }
    @Override protected void onStop() {
        if (hostLifecycle != null) hostLifecycle.removeObserver(hostObserver);
        super.onStop();
    }
    public String text(@androidx.annotation.StringRes int id, Object... args) {
        return getContext().getString(id, args);
    }
    public String[] labels(@androidx.annotation.ArrayRes int id) {
        return getContext().getResources().getStringArray(id);
    }
    @Override public void show() {
        // Avoid a resize before attaching the game menu.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        super.show();
        ru.playsoftware.j2meloader.ui.Immersive.hide(getWindow());
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ru.playsoftware.j2meloader.ui.Immersive.install(getWindow());
        LinearLayout panel = new LinearLayout(getContext()) {
            @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                super.onLayout(changed, left, top, right, bottom);
                // Configuration callbacks can precede updated dialog resources.
                // Reconcile once at traversal, without requesting another unchanged layout.
                android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
                if (layoutOrientation != getResources().getConfiguration().orientation
                        || layoutWidth != metrics.widthPixels || layoutHeight != metrics.heightPixels
                        || layoutDensity != metrics.density) updateWindowLayout();
                focusPendingAction();
            }
            @Override public void onWindowFocusChanged(boolean hasFocus) {
                super.onWindowFocusChanged(hasFocus);
                if (hasFocus) focusPendingAction();
            }
            @Override protected void onConfigurationChanged(android.content.res.Configuration config) {
                super.onConfigurationChanged(config);
                updateWindowLayout();
            }
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                int max = getContext().getResources().getDisplayMetrics().heightPixels-dp(24)-ru.playsoftware.j2meloader.ui.MenuLayout.inset(getContext());
                android.util.DisplayMetrics metrics = getResources().getDisplayMetrics();
                if (picturePreview && MenuPlacement.resolve(metrics.widthPixels / metrics.density,
                        metrics.heightPixels / metrics.density, DeviceControls.connected(getContext()),
                        confirmation, true) == MenuPlacement.Position.BOTTOM)
                    max = Math.min(max, Math.round(getResources().getDisplayMetrics().heightPixels * .62f));
                if (View.MeasureSpec.getMode(heightSpec) != View.MeasureSpec.UNSPECIFIED) {
                    max = Math.min(max, View.MeasureSpec.getSize(heightSpec));
                }
                super.onMeasure(widthSpec,View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST));
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.menu_surface));
        if (popup != null) {
            panel.setBackground(popup.panel());
            panel.setClipToOutline(true);
            panel.setPadding(dp(1), dp(1), dp(1), dp(1));
        } else if (edgePanel) {
            panel.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(getContext(),
                    ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.PANEL));
            panel.setPadding(dp(3), dp(4), dp(3), dp(4));
        }
        header = new LinearLayout(getContext());
        if (modern()) header.setPaddingRelative(dp(23), dp(10), dp(10), dp(9));
        else header.setPadding(dp(16),dp(6),dp(8),dp(6));
        header.setGravity(Gravity.CENTER_VERTICAL);
        artwork = new android.widget.ImageView(getContext());
        artwork.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        artwork.setVisibility(View.GONE);
        LinearLayout.LayoutParams artParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        artParams.rightMargin = dp(10);
        header.addView(artwork, artParams);
        LinearLayout titles = new LinearLayout(getContext());
        titles.setOrientation(LinearLayout.VERTICAL);
        heading = new TextView(getContext());
        heading.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.accent)); heading.setTextSize(modern() ? 19 : 18);
        if (popup != null) popup.heading(heading);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heading.setAccessibilityHeading(true);
        heading.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
        heading.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        titles.addView(heading);
        subtitle = new TextView(getContext());
        subtitle.setText(game); subtitle.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_secondary)); subtitle.setTextSize(13);
        subtitle.setSingleLine(true); subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(subtitle);
        header.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        navigation = new ImageButton(getContext());
        navigation.setBackgroundResource(R.drawable.bg_quick_setting_button);
        navigation.setBackgroundTintList(null);
        if (edgePanel && popup == null) {
            navigation.setDefaultFocusHighlightEnabled(false);
            navigation.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(getContext(),
                    ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY));
        }
        navigation.setImageTintList(android.content.res.ColorStateList.valueOf(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.accent)));
        if (popup != null) popup.navigation(navigation);
        navigation.setPadding(dp(12),dp(12),dp(12),dp(12));
        navigation.setOnClickListener(v -> navigateBack());
        header.addView(navigation,new LinearLayout.LayoutParams(dp(48),dp(48)));
        panel.addView(header,new LinearLayout.LayoutParams(-1,-2));
        scroll = new ScrollView(getContext());
        content = new LinearLayout(getContext());
        int gutter = dp(modern() ? 10 : 12);
        content.setPadding(gutter, 0, gutter, gutter);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        decisions = new LinearLayout(getContext()); decisions.setPadding(dp(12), dp(4), dp(12), dp(8));
        decisions.setVisibility(View.GONE);
        panel.addView(decisions, new LinearLayout.LayoutParams(-1, -2));
        setContentView(panel);
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(edgePanel ? .4f : .75f);
        updateWindowLayout();
        setOnKeyListener((d,key,event) -> {
            if (key == KeyEvent.KEYCODE_BUTTON_B || key == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                    navigateBack();
                }
                return true;
            }
            if (key == KeyEvent.KEYCODE_BUTTON_A) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                    View focus = getCurrentFocus();
                    if (focus instanceof android.widget.SeekBar) return true;
                    if (focus == null || focus == scroll || (pendingDefaultFocus != null && focus == navigation))
                        focus = defaultAction;
                    // A focused slider owns D-pad left/right. A must not activate an unrelated row.
                    if (focus != null && !focus.isClickable()) return true;
                    if (focus != null && focus.isShown() && focus.isEnabled()) focus.performClick();
                }
                return true;
            }
            return false;
        });
    }
    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateWindowLayout();
    }
    private void updateWindowLayout() {
        // Keep pending geometry, but do not resize a detached window during Activity recreation.
        Window current = getWindow();
        if (current == null) return;
        android.util.DisplayMetrics metrics = getContext().getResources().getDisplayMetrics();
        layoutOrientation = getContext().getResources().getConfiguration().orientation;
        layoutWidth = metrics.widthPixels; layoutHeight = metrics.heightPixels; layoutDensity = metrics.density;
        boolean canApply = !isShowing() || current.getDecorView().isAttachedToWindow();
        if (edgePanel || confirmation || dock) {
            Window window = getWindow();
            WindowManager.LayoutParams attributes = window.getAttributes();
            int width = getContext().getResources().getDisplayMetrics().widthPixels;
            int height = getContext().getResources().getDisplayMetrics().heightPixels;
            float density = getContext().getResources().getDisplayMetrics().density;
            MenuPlacement.Position position = MenuPlacement.resolve(width / density, height / density,
                    DeviceControls.connected(getContext()), confirmation, picturePreview);
            if (dock && position != MenuPlacement.Position.SIDE) position = MenuPlacement.Position.BOTTOM;
            attributes.gravity = position == MenuPlacement.Position.SIDE ? Gravity.END | Gravity.CENTER_VERTICAL
                    : position == MenuPlacement.Position.BOTTOM ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.CENTER;
            int limit = confirmation ? 380 : position == MenuPlacement.Position.SIDE ? (picturePreview ? 300 : 380)
                    : picturePreview ? 380 : 440;
            attributes.width = position == MenuPlacement.Position.BOTTOM ? Math.min(dp(600), width)
                    : Math.min(dp(limit), width - dp(24));
            attributes.dimAmount = picturePreview ? 0 : dock ? .17f : .4f;
            attributes.height = WindowManager.LayoutParams.WRAP_CONTENT;
            int inset = ru.playsoftware.j2meloader.ui.MenuLayout.inset(getContext());
            attributes.y = position == MenuPlacement.Position.BOTTOM ? inset : -inset / 2;
            if (canApply) window.setAttributes(attributes);
            return;
        }
        boolean bottom = !ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE
                && getContext().getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        Window window = getWindow();
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.gravity = bottom ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.CENTER;
        int inset = ru.playsoftware.j2meloader.ui.MenuLayout.inset(getContext());
        attributes.y = bottom ? dp(12) + inset : -inset / 2;
        attributes.width = Math.min(dp(440), getContext().getResources().getDisplayMetrics().widthPixels-dp(24));
        attributes.height = WindowManager.LayoutParams.WRAP_CONTENT;
        if (canApply) window.setAttributes(attributes);
    }
    public void page(String title) {
        exit = null;
        finishPagePreview();
        confirmation = false;
        if (pageTitle != null) {
            View focus = getCurrentFocus();
            if (focus instanceof Button) pageFocus.put(pageTitle, ((Button) focus).getText().toString());
            else if (focus instanceof android.widget.Spinner || focus instanceof android.widget.SeekBar) {
                if (focus.getContentDescription() != null) pageFocus.put(pageTitle, focus.getContentDescription().toString());
            }
            pageScroll.put(pageTitle, scroll.getScrollY());
        }
        dock = false;
        dockResume = null;
        header.setVisibility(View.VISIBLE);
        pageTitle = title;
        restoreAction = pageFocus.get(title);
        restoreScroll = pageScroll.getOrDefault(title, 0);
        content.removeAllViews();
        decisions.removeAllViews(); decisions.setVisibility(View.GONE);
        defaultAction = null;
        pendingDefaultFocus = null;
        setBackAction(null);
        heading.setText(title);
        subtitle.setVisibility(game == null || game.isEmpty() || game.equals(title) ? View.GONE : View.VISIBLE);
        scroll.scrollTo(0,0);
        if (isShowing()) updateWindowLayout();
    }
    public boolean modern() { return popup != null; }

    void beginDock() {
        dock = true;
        header.setVisibility(View.GONE);
        updateWindowLayout();
        LinearLayout row = dockRow();
        LinearLayout titles = new LinearLayout(getContext());
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(4), 0, dp(4), 0);
        TextView name = new TextView(getContext());
        name.setText(android.text.TextUtils.isEmpty(game) ? text(R.string.game_menu_title) : game);
        popup.heading(name);
        name.setTextSize(17);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setAccessibilityHeading(true);
        titles.addView(name);
        TextView state = new TextView(getContext());
        state.setText(R.string.pause_paused);
        state.setTextSize(12);
        state.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.text_secondary));
        titles.addView(state);
        row.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        Button resume = dockAction(row, R.string.game_resume, android.R.drawable.ic_media_play, this::dismiss);
        resume.setId(View.generateViewId());
        dockResume = resume;
    }

    LinearLayout dockRow() {
        LinearLayout row = new LinearLayout(getContext());
        row.setBaselineAligned(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, 0);
        content.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    ViewGroup dockTiles() {
        DockTiles grid = new DockTiles(getContext());
        content.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        return grid;
    }

    /** Use one row when captions fit, otherwise two columns. No cached grid indices across rotations. */
    private final class DockTiles extends ViewGroup {
        private int columns, rowHeight;

        DockTiles(Context context) { super(context); }

        private int minimum(Button b) {
            return (int) Math.ceil(b.getPaint().measureText(b.getText().toString())) + dp(8);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int available = MeasureSpec.getSize(widthSpec);
            int count = getChildCount();
            int required = 0, longest = 0;
            for (int i = 0; i < count; i++) {
                int width = minimum((Button) getChildAt(i));
                required += width;
                longest = Math.max(longest, width);
            }
            columns = required > available ? 2 : Math.max(1, count);
            boolean equal = columns < count || longest * columns <= available;
            int spare = equal ? available : available - required;
            rowHeight = 0;
            for (int i = 0; i < count; i++) {
                Button b = (Button) getChildAt(i);
                int width = spare / columns + (equal ? 0 : minimum(b));
                b.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                rowHeight = Math.max(rowHeight, b.getMeasuredHeight());
            }
            setMeasuredDimension(available, dp(5) + rowHeight * ((count + columns - 1) / columns));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int x = 0;
            for (int i = 0; i < getChildCount(); i++) {
                if (i % columns == 0) x = 0;
                View tile = getChildAt(i);
                int y = dp(5) + i / columns * rowHeight;
                tile.layout(x, y, x + tile.getMeasuredWidth(), y + rowHeight);
                x += tile.getMeasuredWidth();
            }
        }
    }

    Button dockAction(ViewGroup row, int res, int icon, Runnable run) {
        boolean tile = row instanceof DockTiles;
        String label = text(res);
        Button b = new Button(getContext());
        b.setAllCaps(false);
        if (res == R.string.game_display) {
            b.setId(View.generateViewId());
            dockResume.setNextFocusDownId(b.getId());
        }
        b.setText(label);
        boolean primary = res == R.string.game_resume;
        boolean shortcut = res == R.string.pause_pad || res == R.string.pause_zones
                || res == R.string.controls_layout || res == R.string.game_orientation || res == R.string.pause_crank;
        if (primary) popup.primary(b);
        else {
            popup.action(b, false);
            popup.control(b, false, !shortcut);
        }
        b.setGravity(Gravity.CENTER);
        b.setTextSize(primary ? 14 : 12);
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setMinimumHeight(dp(tile ? 70 : 48));
        b.setMinHeight(dp(tile ? 70 : 48));
        b.setPadding(dp(3), dp(6), dp(3), dp(6));
        android.graphics.drawable.Drawable glyph = popup.icon(getContext(), icon);
        glyph.setBounds(0, 0, dp(tile ? 24 : 16), dp(tile ? 24 : 16));
        if (tile) {
            if (res == R.string.game_controls) glyph.setTint(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.accent));
            b.setCompoundDrawablesRelative(null, glyph, null, null);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        } else {
            // Inline icons stay beside the caption instead of hugging the edge of a wide cell.
            if (primary) glyph.setTint(b.getCurrentTextColor());
            android.text.SpannableString caption = new android.text.SpannableString("\uFFFC\u00A0" + label);
            caption.setSpan(new android.text.style.ImageSpan(glyph, android.text.style.ImageSpan.ALIGN_CENTER),
                    0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.setText(caption);
            b.setContentDescription(label);
        }
        b.setCompoundDrawablePadding(dp(4));
        b.setOnClickListener(v -> run.run());
        if (tile) {
            row.addView(b, new ViewGroup.LayoutParams(-2, -2));
        } else {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, primary ? .84f : 1f);
            params.setMarginStart(dp(2));
            params.setMarginEnd(dp(2));
            row.addView(b, params);
        }
        focusRow(b, b.getText().toString());
        return b;
    }

    public void confirmationPage(String title) {
        page(title);
        confirmation = true;
        if (isShowing()) updateWindowLayout();
    }
    public void artwork(String... paths) {
        artwork.setImageDrawable(null);
        artwork.setVisibility(View.GONE);
        for (String path : paths) {
            if (path == null || path.isEmpty()) continue;
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(path, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) continue;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > dp(88)) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(path, options);
            if (bitmap == null) continue;
            artwork.setImageBitmap(bitmap);
            artwork.setVisibility(View.VISIBLE);
            return;
        }
    }
    public void setBackAction(Runnable action) {
        backAction = action;
        navigation.setEnabled(action != null || cancelAllowed);
        if (popup != null) navigation.setImageResource(action == null ? R.drawable.ic_popup_close : R.drawable.ic_popup_back);
        else navigation.setImageResource(action == null ? android.R.drawable.ic_menu_close_clear_cancel
                : androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        navigation.setContentDescription(getContext().getString(action == null ? R.string.menu_close : R.string.menu_back));
        navigation.setTooltipText(navigation.getContentDescription());
    }
    public void presetTiles(String[] names, int[] swatches, int selected, java.util.function.IntConsumer change) {
        if (names.length != swatches.length) throw new IllegalArgumentException("Preset labels/styles mismatch");
        LinearLayout row = null;
        java.util.ArrayList<Button> buttons = new java.util.ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(getContext());
                row.setBaselineAligned(false);
                content.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            final int index = i;
            Button tile = new Button(getContext());
            tile.setText(names[i]); tile.setAllCaps(false); tile.setTextSize(14);
            tile.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.text_primary));
            tile.setMinHeight(dp(88)); tile.setMinimumWidth(0); tile.setMinWidth(0);
            tile.setPadding(dp(6), dp(8), dp(6), dp(8));
            if (popup != null) popup.control(tile, false, false);
            else tile.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(getContext(),
                    ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY));
            tile.setSelected(i == selected); tile.setFocusable(true);
            tile.setDefaultFocusHighlightEnabled(false); tile.setStateListAnimator(null);
            tile.setCompoundDrawablesWithIntrinsicBounds(null,
                    new PresetSwatch(getContext(), swatches[i]), null, null);
            tile.setContentDescription(getContext().getString(R.string.menu_picture_preset, names[i]));
            tile.setOnClickListener(v -> {
                tile.requestFocusFromTouch();
                change.accept(index);
                for (int n = 0; n < buttons.size(); n++) buttons.get(n).setSelected(n == index);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3)); row.addView(tile, lp);
            buttons.add(tile);
            focusRow(tile, names[i]);
        }
        if (names.length % 2 != 0) {
            LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, 1, 1);
            space.setMargins(dp(3), 0, dp(3), 0);
            row.addView(new View(getContext()), space);
        }
    }
    public void pictureActions(java.util.function.BooleanSupplier dirty, java.util.function.BooleanSupplier keep,
                               Runnable back, Runnable undo) {
        Runnable save = new Runnable() {
            public void run() {
                if (EditorSave.result(GameMenuDialog.this, keep.getAsBoolean(), this)) back.run();
            }
        };
        decisionButtons(new String[]{text(R.string.save), text(R.string.menu_undo)}, new Runnable[]{save, undo});
        exit = new EditorSave(this, scopeTitle(), dirty, save);
        exit.bind(decisions.getChildAt(0));
        decisions.getChildAt(1).setEnabled(dirty.getAsBoolean());
    }

    public void previewDecisions(Runnable keep, Runnable undo) {
        decisionButtons(new String[]{getContext().getString(R.string.menu_keep), getContext().getString(R.string.menu_undo)}, new Runnable[]{keep, undo});
    }
    public void trialDecision(String label, Runnable action) {
        if (edgePanel) decisionButtons(new String[]{label}, new Runnable[]{action});
        else action(label, android.R.drawable.ic_media_play, action);
    }
    private void decisionButtons(String[] names, Runnable[] actions) {
        decisions.removeAllViews(); decisions.setVisibility(View.VISIBLE);
        decisions.setBaselineAligned(false);
        for (int i = 0; i < names.length; i++) {
            Button button = new Button(getContext()); button.setText(names[i]);
            button.setAllCaps(false); button.setTextSize(15); button.setMinHeight(dp(48));
            button.setMinWidth(0); button.setMinimumWidth(0); button.setPadding(dp(8), dp(6), dp(8), dp(6));
            button.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.text_primary));
            if (popup != null) popup.action(button, i == 0);
            else button.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(getContext(),
                    ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY));
            button.setDefaultFocusHighlightEnabled(false); button.setStateListAnimator(null);
            final Runnable action = actions[i]; button.setOnClickListener(v -> action.run());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(dp(3), 0, dp(3), 0); decisions.addView(button, lp);
        }
    }
    @Override public void setCancelable(boolean cancelable) {
        super.setCancelable(cancelable);
        cancelAllowed = cancelable;
        if (navigation != null) navigation.setEnabled(backAction != null || cancelAllowed);
    }
    @Override public void onBackPressed() { navigateBack(); }
    private void navigateBack() {
        if (backAction != null) backAction.run();
        else if (cancelAllowed) cancel();
    }
    public android.widget.EditText textInput(String label, String value) {
        android.widget.EditText input = new android.widget.EditText(getContext());
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
        input.setHint(label); input.setContentDescription(label); input.setText(value);
        input.setTextSize(16);
        input.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.text_primary));
        input.setHintTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.text_secondary));
        if (popup != null) popup.field(input);
        else input.setBackgroundResource(R.drawable.bg_phone_input);
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(8); input.setMinHeight(dp(48));
        content.addView(input, params);
        return input;
    }
    public void focusPageHeader() {
        focusDefault(navigation);
    }

    public void addSection(View section) {
        content.addView(section, new LinearLayout.LayoutParams(-1, -2));
    }

    public void message(String value) {
        statusMessage(value);
    }
    /** Allows progress changes without rebuilding a focused action or resetting scroll. */
    public TextView statusMessage(String value) {
        TextView text = new TextView(getContext());
        text.setText(value); text.setTextSize(14); text.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_secondary));
        text.setPadding(dp(4), dp(6), dp(4), dp(10));
        content.addView(text, new LinearLayout.LayoutParams(-1, -2));
        return text;
    }
    public void divider() {
        if (popup == null || content.getChildCount() == 0) return;
        View rule = new View(getContext());
        rule.setBackgroundColor(popup.dividerColor());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
        lp.setMargins(dp(14), dp(6), dp(14), dp(6));
        content.addView(rule, lp);
    }

    public Button action(String label, int icon, Runnable run) {
        return action(label, icon, run, false);
    }
    public Button primaryAction(String label, int icon, Runnable run) {
        return action(label, icon, run, true);
    }
    public Button selectionAction(String label, boolean selected, Runnable run) {
        Button button = action(label, R.drawable.ic_check, run);
        button.getCompoundDrawablesRelative()[0].setAlpha(selected ? 255 : 0);
        button.setSelected(selected);
        androidx.core.view.ViewCompat.setAccessibilityDelegate(button, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.RadioButton.class.getName());
                info.setCheckable(true); info.setChecked(host.isSelected());
            }
        });
        return button;
    }
    private Button action(String label, int icon, Runnable run, boolean primary) {
        Button button = new Button(getContext());
        button.setText(label); button.setTextSize(15); button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        button.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_primary));
        button.setBackgroundResource(R.drawable.bg_quick_setting_button);
        button.setBackgroundTintList(null);
        if (popup != null) popup.listAction(button, primary || icon == android.R.drawable.ic_media_play);
        else if (edgePanel) {
            button.setStateListAnimator(null);
            button.setDefaultFocusHighlightEnabled(false);
            button.setElevation(0);
            button.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(getContext(),
                    primary ? ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY
                            : ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.ROW));
        }
        button.setPadding(dp(14),dp(8),dp(14),dp(8));
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        if (icon != 0) {
            android.graphics.drawable.Drawable drawable;
            if (popup != null) drawable = popup.icon(getContext(), icon);
            else {
                drawable = getContext().getDrawable(icon).mutate();
                drawable.setTint(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), R.color.accent));
                drawable.setBounds(0, 0, dp(22), dp(22));
            }
            button.setCompoundDrawablesRelative(drawable,null,null,null); button.setCompoundDrawablePadding(dp(modern() ? 15 : 12));
        }
        button.setOnClickListener(v -> run.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin = modern() ? 0 : dp(4); content.addView(button,lp);
        focusRow(button, label);
        return button;
    }
    public void focusSetting(String label) {
        restoreAction = label;
        restoreScroll = 0;
    }

    private void focusRow(View view, String label) {
        focusDefault(view);
        if (label.equals(restoreAction)) {
            defaultAction = view;
            pendingDefaultFocus = view;
            view.post(this::focusPendingAction);
        }
    }
    private void focusDefault(View view) {
        if (defaultAction != null) return;
        defaultAction = view;
        pendingDefaultFocus = view;
        view.requestFocusFromTouch();
        view.post(this::focusPendingAction);
    }
    private void focusPendingAction() {
        // Wait for both layout and window focus, then leave subsequent navigation alone.
        View view = pendingDefaultFocus;
        if (view != null && view.isLaidOut() && view.hasWindowFocus()) {
            pendingDefaultFocus = null;
            view.requestFocusFromTouch();
            if (restoreScroll > 0) scroll.scrollTo(0, restoreScroll);
            restoreScroll = 0;
        }
    }
    public static void styleChoices(android.widget.Spinner spinner, String[] options, boolean edgePanel) {
        Context context = spinner.getContext();
        ModernPopup popup = ModernPopup.forContext(context);
        float density = context.getResources().getDisplayMetrics().density;
        spinner.setForeground(context.getDrawable(R.drawable.bg_settings_focus));
        spinner.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.accent)));
        if (popup != null) {
            spinner.setForeground(null);
            popup.control(spinner, false, false);
            spinner.setPopupBackgroundDrawable(popup.panel());
        } else if (edgePanel) {
            spinner.setBackgroundTintList(null);
            spinner.setBackground(new ru.playsoftware.j2meloader.ui.ConsoleSurface(context,
                    ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY));
            spinner.setForeground(null);
            spinner.setDefaultFocusHighlightEnabled(false);
            spinner.setPadding(Math.round(4 * density), Math.round(2 * density), Math.round(4 * density), Math.round(4 * density));
        }
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                context,android.R.layout.simple_spinner_item,options) {
            private View label(int position, boolean dropdown) {
                TextView text = new TextView(context);
                text.setText(getItem(position)); text.setTextSize(15); text.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(context, ru.playsoftware.j2meloader.R.color.accent));
                if (!edgePanel || dropdown) text.setBackgroundColor(ru.playsoftware.j2meloader.ui.AppPalette.color(context,
                        edgePanel ? R.color.background : R.color.phone_panel_alt));
                text.setGravity(Gravity.CENTER_VERTICAL);
                text.setPadding(Math.round(12 * density),Math.round(6 * density),Math.round(12 * density),Math.round(6 * density)); text.setMinHeight(Math.round(48 * density));
                if (popup != null) popup.choice(text, dropdown);
                if ((edgePanel || popup != null) && !dropdown) {
                    android.graphics.drawable.Drawable arrow = context.getDrawable(R.drawable.ic_arrow_down).mutate();
                    arrow.setTint(popup != null ? popup.accent() :
                            ru.playsoftware.j2meloader.ui.AppPalette.color(context, R.color.accent));
                    arrow.setBounds(0, 0, Math.round(20 * density), Math.round(20 * density));
                    text.setCompoundDrawablesRelative(null, null, arrow, null);
                    text.setCompoundDrawablePadding(Math.round(4 * density));
                }
                return text;
            }
            @Override public View getView(int p,View v,android.view.ViewGroup parent) { return label(p, false); }
            @Override public View getDropDownView(int p,View v,android.view.ViewGroup parent) {
                View row = label(p, true);
                ru.playsoftware.j2meloader.ui.Immersive.dropdown(row);
                return row;
            }
        };
        spinner.setAdapter(adapter);
    }

    public void choice(String label, String[] options, int selected, java.util.function.IntConsumer change) {
        LinearLayout row = new LinearLayout(getContext()) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                TextView name = (TextView) getChildAt(0);
                android.content.res.Configuration config = getResources().getConfiguration();
                java.text.BreakIterator breaks = java.text.BreakIterator.getLineInstance(config.getLocales().get(0));
                breaks.setText(label);
                float longest = 0;
                for (int start = breaks.first(), end = breaks.next(); end != java.text.BreakIterator.DONE;
                        start = end, end = breaks.next()) {
                    longest = Math.max(longest, name.getPaint().measureText(label.substring(start, end).trim()));
                }
                int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
                // Side panels are often much narrower than the display itself.
                boolean vertical = config.fontScale >= 1.3f || (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED
                        && (width < dp(324) || longest + dp(12) > width / 2.3f));
                int orientation = vertical ? VERTICAL : HORIZONTAL;
                if (getOrientation() != orientation) {
                    setOrientation(orientation);
                    for (int i = 0; i < getChildCount(); i++) {
                        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) getChildAt(i).getLayoutParams();
                        params.width = vertical ? LayoutParams.MATCH_PARENT : 0;
                        params.weight = vertical ? 0 : i == 0 ? 1 : 1.3f;
                    }
                }
                name.setMinHeight(dp(vertical ? 30 : 48));
                name.setPaddingRelative(dp(4), dp(4), dp(vertical ? 4 : 8), dp(4));
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        android.content.res.Configuration configuration = getContext().getResources().getConfiguration();
        boolean stacked = configuration.fontScale >= 1.3f;
        row.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(getContext());
        name.setText(label); name.setTextSize(15); name.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_primary));
        name.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        name.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NORMAL);
        row.addView(name, stacked ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0,-2,1));
        name.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.Spinner spinner = new android.widget.Spinner(getContext());
        spinner.setContentDescription(label);
        styleChoices(spinner, options, edgePanel);
        spinner.setSelection(selected);
        name.setOnClickListener(v -> spinner.performClick());
        name.setFocusable(false);
        int[] current = {selected};
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
            public void onItemSelected(android.widget.AdapterView<?> parent,View v,int index,long id) {
                if (current[0] != index) { current[0]=index; change.accept(index); }
            }
        });
        row.addView(spinner, stacked ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0,-2,1.3f));
        row.setPadding(0,dp(3),0,dp(3));
        content.addView(row,new LinearLayout.LayoutParams(-1,-2));
        focusRow(spinner, label);
    }
    public void toggle(String label, boolean checked, java.util.function.Consumer<Boolean> change) {
        android.widget.Switch toggle = new android.widget.Switch(getContext());
        toggle.setForeground(getContext().getDrawable(R.drawable.bg_settings_focus));
        toggle.setContentDescription(label); toggle.setText(label); toggle.setTextSize(15); toggle.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_primary));
        toggle.setSwitchPadding(dp(12));
        toggle.setPaddingRelative(dp(6), dp(6), dp(8), dp(6));
        toggle.setChecked(checked);
        toggle.setThumbTintList(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.accent), ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_secondary)}));
        toggle.setTrackTintList(android.content.res.ColorStateList.valueOf(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.phone_line)));
        if (popup != null) popup.toggle(toggle);
        toggle.setOnCheckedChangeListener((button, value) -> change.accept(value));
        toggle.setMinHeight(dp(52));
        content.addView(toggle, new LinearLayout.LayoutParams(-1, -2));
        focusRow(toggle, label);
    }
    public void opacity(int value, java.util.function.IntConsumer change) {
        percentage(getContext().getString(R.string.menu_opacity), value, 80, change);
    }
    public void percentage(String title, int value, int minimum, java.util.function.IntConsumer change) {
        TextView label = new TextView(getContext());
        label.setText(getContext().getString(R.string.menu_percentage, title, value)); label.setTextSize(15); label.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.text_primary));
        label.setPadding(dp(4),dp(12),dp(4),0); content.addView(label);
        android.widget.SeekBar slider = new android.widget.SeekBar(getContext());
        slider.setForeground(getContext().getDrawable(R.drawable.bg_settings_focus));
        slider.setContentDescription(title);
        slider.setMax(100-minimum); slider.setProgress(value-minimum);
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.accent)));
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(ru.playsoftware.j2meloader.ui.AppPalette.color(getContext(), ru.playsoftware.j2meloader.R.color.accent)));
        if (popup != null) popup.slider(slider);
        content.addView(slider,new LinearLayout.LayoutParams(-1,dp(48)));
        focusRow(slider, title);
        slider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(android.widget.SeekBar view) { }
            public void onStopTrackingTouch(android.widget.SeekBar view) { change.accept(view.getProgress()+minimum); }
            public void onProgressChanged(android.widget.SeekBar view,int progress,boolean fromUser) {
                label.setText(getContext().getString(R.string.menu_percentage, title, progress+minimum));
                if (fromUser && !view.isPressed()) change.accept(progress+minimum);
            }
        });
    }
    private int dp(int value) { return Math.round(value*getContext().getResources().getDisplayMetrics().density); }
}
