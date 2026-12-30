package ru.playsoftware.j2meloader.input;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.ModernPopup;

/** Edits a detached draft. No preview touch can reach a running guest. */
public final class TouchLayoutEditor extends Dialog {
    private final ProfileModel target, draft;
    private final Runnable done;
    private final boolean handleMode;
    private Preview preview;
    private LinearLayout controls, body;
    private LinearLayout tabs;
    private ScrollView settings;
    private SeekBar scale;
    private TextView scaleLabel;
    private boolean landscape;
    private int selected;
    private int tab;
    private String selectedButton = "up";
    private String selectedExtra, geometryKey;
    private boolean individual;
    private ImageButton reset;
    private final ModernPopup modern;
    private final android.graphics.Bitmap frame;
    private boolean quick;
    private View stripView;
    private ImageButton tools, grid;
    private static final String GRID_PREF = "snap_to_grid";
    private static final int FREE_NUDGE = 8;
    private static final int STEP = 16; // Logical dp, independent of preview zoom.
    private boolean snap;

    public TouchLayoutEditor(Context context, ProfileModel target, Runnable done) {
        this(context, target, done, false);
    }
    public TouchLayoutEditor(Context context, ProfileModel target, Runnable done, boolean handleMode) {
        this(context, target, done, handleMode, null);
    }

    TouchLayoutEditor(Context context, ProfileModel target, Runnable done, boolean handleMode,
                      android.graphics.Bitmap frame) {
        super(context, R.style.AppTheme_NoActionBar);
        modern = handleMode ? null : ModernPopup.forContext(context);
        this.frame = frame;
        if (modern != null) {
            quick = individual = true;
            tab = 1;
            if (target.platformControls == PlatformControls.forEngine("playdate")) geometryKey = "dial";
        }
        this.target = target; this.draft = ProfilesManager.copy(target); this.done = done;
        this.handleMode = handleMode;
        landscape = context.getResources().getConfiguration().orientation == 2;
        AppPalette.apply(getContext());
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ru.playsoftware.j2meloader.ui.Immersive.install(getWindow());
        LinearLayout root = new LinearLayout(getContext()) {
            @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
                super.onSizeChanged(w,h,oldw,oldh);
                float font=Math.max(1,getResources().getConfiguration().fontScale);
                post(() -> {
                    if (quick && oldw > 0 && (oldw > oldh) != (w > h)) {
                        landscape = w > h;
                        preview.rebuild();
                        buildControls();
                    }
                    arrange(assigning && w >= dp(420)*font && w >= h || (modern == null || w > h * 1.25f) &&
                            (w >= dp(480)*font || w > h * 1.4f && w >= dp(360)*font));
                });
            }
        };
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(color(R.color.background));
        LinearLayout header = new LinearLayout(getContext()); header.setGravity(Gravity.CENTER_VERTICAL);
        icon(header, getContext().getString(R.string.game_cancel), modern == null ? androidx.appcompat.R.drawable.abc_ic_ab_back_material : R.drawable.ic_popup_close, this::cancel);
        TextView title = label(handleMode ? getContext().getString(R.string.game_handle_editor) : getContext().getString(modern == null ? R.string.game_touch_layout : R.string.controls_layout), 18); title.setTypeface(null, android.graphics.Typeface.BOLD);
        if (edits != null) title.setText(title.getText() + " · " + scope);
        title.setPadding(dp(8), dp(4), dp(6), dp(4));
        title.setMaxLines(2); title.setTextSize(16); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (assigning) {
            title.setMaxLines(1);
            title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            title.setPaddingRelative(dp(4), 0, dp(4), 0);
            title.setAutoSizeTextTypeUniformWithConfiguration(12, 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        header.addView(title, new LinearLayout.LayoutParams(0, assigning ? dp(48) : -2, 1));
        if (modern != null) {
            header.setPadding(dp(6),dp(4),dp(8),dp(4));
            header.setBackgroundColor(color(R.color.config_card));
            tools = icon(header, getContext().getString(R.string.game_more), R.drawable.ic_baseline_tune_24, () -> {
                quick = !quick;
                tab = quick ? 1 : 0;
                individual = quick;
                settings.scrollTo(0, 0);
                buildControls();
                preview.invalidate();
            });
        }
        android.content.SharedPreferences prefs = getContext().getSharedPreferences("touch_editor", Context.MODE_PRIVATE);
        snap = prefs.getBoolean(GRID_PREF, false);
        grid = icon(header, getContext().getString(R.string.edit_snap_grid), R.drawable.ic_snap_grid, () -> {
            snap = !snap;
            prefs.edit().putBoolean(GRID_PREF, snap).apply();
            updateGrid();
            preview.invalidate();
        });
        updateGrid();
        reset = icon(header, getContext().getString(R.string.controls_reset_layout), R.drawable.ic_restore, () -> {
            if (handleMode) {
                if (landscape) draft.gameHandleLandscape = null; else draft.gameHandlePortrait = null;
                preview.invalidate(); return;
            }
            if (tab == 1 && individual && geometryKey != null) {
                preview.deck.resetGeometry(geometryKey); buildControls(); return;
            }
            if (tab == 4) {
                if (draft.touchChords!=null) draft.touchChords.keySet().removeIf(id -> id.startsWith("extra:"));
                draft.extraTouchButtons = null; selectedExtra = null;
                preview.rebuild(); buildControls(); return;
            }
            if (tab == 3) {
                if (draft.touchChords!=null) draft.touchChords.keySet().removeIf(id -> preview.deck.platformLayout()
                        ? id.startsWith(draft.platformControls.prefix) : !id.startsWith("platform:") && !id.startsWith("extra:"));
                if (preview.deck.platformLayout()) {
                    if (draft.platformTouchMappings != null)
                        draft.platformTouchMappings.keySet().removeIf(id -> id.startsWith(draft.platformControls.prefix));
                } else draft.touchGamepadMappings = null;
                preview.rebuild(); buildControls(); return;
            }
            if (draft.touchPlacements != null) for (int i=0;i<2;i++) draft.touchPlacements.remove(preview.deck.placementId(i));
            draft.touchSize = 0;
            if (landscape) draft.touchLandscapeReach = 0; else draft.touchPortraitReach = 0;
            preview.rebuild(); buildControls();
        });
        Runnable apply = () -> {
            if (handleMode) copyHandle(draft, target); else copyLayout(draft, target);
            dismiss(); done.run();
        };
        if (modern == null && edits == null && acceptLabel == 0) icon(header, getContext().getString(R.string.controls_use_layout), R.drawable.ic_check, apply);
        else {
            TextView doneButton = label(getContext().getString(R.string.pause_done), 14);
            doneButton.setContentDescription(getContext().getString(R.string.controls_use_layout));
            if (acceptLabel != 0) {
                doneButton.setText(acceptLabel);
                doneButton.setContentDescription(getContext().getString(acceptLabel));
            }
            doneButton.setGravity(Gravity.CENTER);
            doneButton.setPadding(dp(12), 0, dp(12), 0);
            if (modern != null) modern.primary(doneButton);
            doneButton.setFocusable(true);
            if (edits == null) doneButton.setOnClickListener(v -> apply.run());
            else {
                doneButton.setText(R.string.save);
                doneButton.setContentDescription(getContext().getString(R.string.save));
                ru.playsoftware.j2meloader.config.GameEdits.Scope part = handleMode
                        ? ru.playsoftware.j2meloader.config.GameEdits.Scope.HANDLE
                        : ru.playsoftware.j2meloader.config.GameEdits.Scope.LAYOUT;
                guard = new EditorSave(this, scope, () -> edits.dirty(part, draft), new Runnable() {
                    public void run() {
                        if (EditorSave.result(TouchLayoutEditor.this, edits.save(part, draft), this)) {
                            dismiss(); done.run();
                        }
                    }
                });
                guard.bind(doneButton);
            }
            LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-2, dp(48));
            doneParams.setMarginStart(dp(4));
            header.addView(doneButton, doneParams);
        }
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));
        tabs = new LinearLayout(getContext());
        if (!handleMode) {
            android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(getContext());
            stripView = strip;
            strip.setFillViewport(true);
            strip.setFocusable(false);
            strip.setHorizontalScrollBarEnabled(false);
            strip.addView(tabs);
            root.addView(strip, new LinearLayout.LayoutParams(-1, dp(48)));
        }
        body = new LinearLayout(getContext()); body.setOrientation(LinearLayout.VERTICAL);
        preview = new Preview(getContext()); body.addView(preview, new LinearLayout.LayoutParams(-1, 0, 2));
        settings = new ScrollView(getContext()); controls = new LinearLayout(getContext());
        controls.setOrientation(LinearLayout.VERTICAL); controls.setPadding(dp(12), dp(4), dp(12), dp(12));
        if (modern != null) settings.setBackgroundColor(color(R.color.config_card));
        settings.addView(controls); body.addView(settings, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(body, new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root); buildControls();
    }
    private ru.playsoftware.j2meloader.config.GameEdits edits;
    private String scope;
    private EditorSave guard;

    void bind(ru.playsoftware.j2meloader.config.GameEdits session, String game) {
        edits = session;
        scope = game;
    }

    @Override public void cancel() {
        if (guard == null) super.cancel(); else guard.leave(this::dismiss);
    }

    private void arrange(boolean side) {
        body.setOrientation(side ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        float font=Math.max(1,getContext().getResources().getConfiguration().fontScale);
        // Leave room for the preview selector and first action even with larger captions.
        int height = body.getHeight();
        int options = Math.min(height / 2, Math.max(height / 3, Math.round(dp(142) * font)));
        if (modern != null) options = Math.min(height / 2, Math.round(dp(assigning ? 200 : 164) * font));
        preview.setLayoutParams(new LinearLayout.LayoutParams(side ? 0 : -1, side ? -1 : 0, 1));
        int panel=Math.min(Math.round(dp(280)*font),Math.max(Math.round(dp(192)*font),body.getWidth()/2));
        settings.setLayoutParams(new LinearLayout.LayoutParams(side ? panel : -1, side ? -1 : options));
    }
    public static void copyLayout(ProfileModel from, ProfileModel to) {
        ProfileModel copy = ProfilesManager.copy(from);
        to.touchLayout = copy.touchLayout; to.touchSize = copy.touchSize;
        to.splitDpadLeft = copy.splitDpadLeft;
        to.touchLeftStick = copy.touchLeftStick;
        to.touchRightStick = copy.touchRightStick;
        to.touchGamepadOverlay = copy.touchGamepadOverlay;
        to.touchLeftDeadZone = copy.touchLeftDeadZone;
        to.touchRightDeadZone = copy.touchRightDeadZone;
        to.touchKeypadOverlay = copy.touchKeypadOverlay; to.forcePhoneKeypad = copy.forcePhoneKeypad;
        to.minimalTouchStyle = copy.minimalTouchStyle;
        to.touchTheme = copy.touchTheme; to.touchOpacity = copy.touchOpacity;
        to.touchPortraitReach = copy.touchPortraitReach; to.touchLandscapeReach = copy.touchLandscapeReach;
        to.touchPlacements = copy.touchPlacements; to.buttonGeometry = copy.buttonGeometry;
        to.touchGamepadMappings = copy.touchGamepadMappings;
        to.touchChords = copy.touchChords;
        to.touchVisibility = copy.touchVisibility;
        if (copy.usesSharedKeypad()) to.legacyKeypad = copy.legacyKeypad;
        to.platformTouchMappings = copy.platformTouchMappings;
        to.extraTouchButtons = copy.extraTouchButtons;
    }
    public static void copyHandle(ProfileModel from, ProfileModel to) {
        ProfileModel copy = ProfilesManager.copy(from);
        to.gameHandlePortrait = copy.gameHandlePortrait;
        to.gameHandleLandscape = copy.gameHandleLandscape;
    }
    @Override public void show() {
        super.show(); getWindow().setLayout(-1,-1);
        androidx.core.view.WindowInsetsControllerCompat bars = androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
    }
    @Override public Bundle onSaveInstanceState() {
        Bundle state=super.onSaveInstanceState();
        state.putBoolean("quick", quick);
        state.putBoolean("assigning", assigning);
        state.putBoolean("adapting", adapting);
        state.putString("touchDraft",new com.google.gson.Gson().toJson(draft));
        state.putBoolean("digitsOpen", preview.deck.digitsOpen());
        state.putBoolean("landscape",landscape); state.putInt("tab",tab); state.putInt("block",selected);
        state.putBoolean("handleMode", handleMode);
        state.putString("touchButton", selectedButton);
        state.putString("extraButton", selectedExtra); state.putBoolean("individual",individual); state.putString("geometryKey",geometryKey);
        return state;
    }
    @Override public void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        String json=state.getString("touchDraft");
        if(json!=null) {
            try { ProfileModel restored=new com.google.gson.Gson().fromJson(json,ProfileModel.class);
                if (restored != null) {
                    if (!handleMode && edits != null) edits.restoreLayoutDraft(restored, draft);
                    else copyLayout(restored, draft);
                    copyHandle(restored, draft);
                }
            } catch(RuntimeException ignored) { }
        }
        preview.deck.previewLayer(state.getBoolean("digitsOpen", preview.deck.digitsOpen()));
        landscape=state.getBoolean("landscape",landscape); tab=Math.max(0,Math.min(4,state.getInt("tab")));
        quick = modern != null && state.getBoolean("quick", quick);
        assigning = state.getBoolean("assigning", assigning);
        adapting = state.getBoolean("adapting", adapting);
        selectedExtra = state.getString("extraButton");
        individual = state.getBoolean("individual"); geometryKey = state.getString("geometryKey");
        String button = state.getString("touchButton", "up");
        selectedButton = assigning || TouchMappings.index(button) >= 0 || draft.platformControls != null && button.startsWith(draft.platformControls.prefix) ? button : "up";
        preview.rebuild(); selected=Math.max(0,Math.min(preview.deck.groupCount()-1,state.getInt("block")));
        buildControls();
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_BUTTON_B) {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) cancel(); return true;
        }
        if (event.getKeyCode() == android.view.KeyEvent.KEYCODE_BUTTON_A && getCurrentFocus()!=null && getCurrentFocus().isClickable()) {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) getCurrentFocus().performClick(); return true;
        }
        return super.dispatchKeyEvent(event);
    }
    private void updateGrid() {
        grid.setSelected(snap);
        String state = getContext().getString(snap ? R.string.edit_on : R.string.edit_off);
        androidx.core.view.ViewCompat.setStateDescription(grid, state);
        grid.setTooltipText(grid.getContentDescription() + " · " + state);
    }

    private void buildControls() {
        grid.setVisibility(tab == 3 && modern==null && !assigning ? View.GONE : View.VISIBLE);
        int scroll = settings.getScrollY();
        settings.post(() -> settings.scrollTo(0, scroll));
        controls.removeAllViews();
        scale = null;
        if (!handleMode && preview.deck.compactMode()) {
            // Compact mode moves the 123 switch out of the deck and into the game toolbar.
            int label = preview.deck.compactKeypadOpen() ? R.string.nokia_close_keypad : R.string.nokia_open_keypad;
            controls.addView(mappingButton(getContext().getString(label), false, () -> {
                preview.deck.setCompactKeypad(!preview.deck.compactKeypadOpen());
                preview.rebuild();
                buildControls();
            }), new LinearLayout.LayoutParams(-1, dp(48)));
        }
        if (!handleMode && (quick || tab == 3 && (assigning || modern!=null))) {
            LinearLayout actions = new LinearLayout(getContext());
            String add = getContext().getString(R.string.template_add);
            TextView plus = mappingButton("＋ "+add,false,this::addControl);
            plus.setContentDescription(add);
            plus.setMaxLines(2);
            plus.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            actions.addView(plus,new LinearLayout.LayoutParams(0,dp(48),1));
            TextView layouts = mappingButton(getContext().getString(R.string.template_layouts),false,this::layouts);
            layouts.setMaxLines(2);
            layouts.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            actions.addView(layouts,new LinearLayout.LayoutParams(0,dp(48),1));
            controls.addView(actions);
            controls.addView(label(getContext().getString(R.string.template_tip),13));
        }
        if (handleMode) {
            if (draft.touchLayout != null && draft.touchLayout == TouchDeck.SPLIT) {
            androidx.appcompat.widget.SwitchCompat mirror = new androidx.appcompat.widget.SwitchCompat(getContext());
            mirror.setText(R.string.split_dpad_left);
            mirror.setChecked(draft.splitDpadLeft);
            mirror.setOnCheckedChangeListener((button, checked) -> {
                draft.splitDpadLeft = checked;
                preview.rebuild();
            });
            controls.addView(mirror, new LinearLayout.LayoutParams(-1, dp(48)));
        }
        choice(getContext().getString(R.string.controls_preview), getContext().getResources().getStringArray(R.array.controls_preview_orientations), landscape ? 1 : 0, i -> {
                landscape = i == 1; preview.rebuild(); buildControls();
            });
            addMoveButtons();
            return;
        }
        if (modern != null) {
            stripView.setVisibility(quick ? View.GONE : View.VISIBLE);
            tools.setSelected(!quick);
            tools.setContentDescription(getContext().getString(quick ? R.string.game_more : R.string.controls_position));
            tools.setTooltipText(tools.getContentDescription());
            reset.setVisibility(quick ? View.GONE : View.VISIBLE);
            if (quick) {
                quickControls();
                return;
            }
        }
        boolean tabFocused = tabs.hasFocus();
        tabs.removeAllViews();
        String resetLabel = getContext().getString(tab == 3 ? R.string.touch_mapping_reset : R.string.touch_positions_reset);
        reset.setContentDescription(resetLabel); reset.setTooltipText(resetLabel);
        String[] names = {getContext().getString(R.string.controls_layout), getContext().getString(R.string.controls_position), getContext().getString(R.string.controls_style), getContext().getString(R.string.touch_mapping_tab), getContext().getString(R.string.edit_extra)};
        for (int i=0;i<names.length;i++) {
            final int index=i;
            TextView button=label(names[i],14); button.setGravity(Gravity.CENTER);
            button.setSingleLine(true);
            button.setMinWidth(dp(56));
            button.setPadding(dp(12), 0, dp(12), 0);
            ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(button, ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.TAB);
            button.setSelected(tab==i);
            button.setFocusable(true); button.setClickable(true); button.setContentDescription(getContext().getString(R.string.controls_tab, names[i]));
            button.setOnClickListener(v -> {
                if (tab == index) return;
                tab = index;
                settings.scrollTo(0, 0);
                buildControls();
                preview.invalidate();
            });
            tabs.addView(button, new LinearLayout.LayoutParams(-2, dp(48), 1));
            if (tab == i) androidx.core.view.OneShotPreDrawListener.add(button, () -> {
                if (button.getParent() != tabs) return;
                if (tabFocused) button.requestFocus();
                android.widget.HorizontalScrollView strip = (android.widget.HorizontalScrollView) tabs.getParent();
                int x = strip.getScrollX();
                if (button.getLeft() < x) strip.scrollTo(button.getLeft(), 0);
                else if (button.getRight() > x + strip.getWidth())
                    strip.scrollTo(button.getRight() - strip.getWidth(), 0);
            });
        }
        if (tab == 0) {
        choice(getContext().getString(R.string.controls_layout), PlatformControls.layoutNames(draft, getContext()), PlatformControls.layoutChoice(draft), i -> {
            PlatformControls.selectLayout(draft,i); selected=0; preview.rebuild(); buildControls();
        });
        if (java.util.Objects.equals(draft.touchLayout, TouchDeck.GAMEPAD)) {
            choice(getContext().getString(R.string.edit_direction), new String[]{getContext().getString(R.string.controls_dpad), getContext().getString(R.string.edit_round)}, draft.touchLeftStick ? 1 : 0,
                    i -> { draft.touchLeftStick = i == 1; preview.rebuild(); buildControls(); });
            choice(getContext().getString(R.string.edit_virtual_right), new String[]{getContext().getString(R.string.edit_off), getContext().getString(R.string.edit_on)}, draft.touchRightStick ? 1 : 0,
                    i -> { draft.touchRightStick = i == 1; preview.rebuild(); buildControls(); });
            if (draft.touchLeftStick) stickDeadZone(false);
            if (draft.touchRightStick) stickDeadZone(true);
            choice(getContext().getString(R.string.game_keypad_placement), getContext().getResources().getStringArray(R.array.game_keypad_placements),
                    draft.touchGamepadOverlay ? 1 : 0, i -> { draft.touchGamepadOverlay = i == 1; preview.rebuild(); });
        }
        if (draft.touchLayout == null || draft.touchLayout == TouchDeck.PHONE || draft.touchLayout == TouchDeck.SPLIT)
            choice(getContext().getString(R.string.game_keypad_placement), getContext().getResources().getStringArray(R.array.game_keypad_placements), draft.touchKeypadOverlay ? 1 : 0,
                    i -> { draft.touchKeypadOverlay = i == 1; preview.rebuild(); buildControls(); });
        choice(getContext().getString(R.string.controls_preview), getContext().getResources().getStringArray(R.array.controls_preview_orientations), landscape ? 1 : 0, i -> {
            landscape=i==1; selected=0; preview.rebuild(); buildControls();
        });
        choice(getContext().getString(R.string.game_button_size), getContext().getResources().getStringArray(R.array.game_button_sizes), Math.max(0,Math.min(2,draft.touchSize)), i -> {
            draft.touchSize=i; preview.rebuild(); updateScale();
        });
        extraAction(getContext().getString(R.string.template_layouts), this::layouts);
        extraAction(getContext().getString(R.string.template_export), () -> exportDraft(false));
        extraAction(getContext().getString(R.string.template_share), () -> exportDraft(true));
        } else if (tab == 1) {
        choice(getContext().getString(R.string.edit_target), new String[]{getContext().getString(R.string.edit_group), getContext().getString(R.string.edit_single)}, individual ? 1 : 0,
                i -> { individual = i == 1; buildControls(); preview.invalidate(); });
        if (individual) { individualControls(); return; }
        String[] blocks = getContext().getResources().getStringArray(preview.deck.groupCount() == 1
                ? R.array.controls_phone_blocks : R.array.controls_gamepad_blocks);
        if (preview.deck.groupCount() == 2 && draft.touchLayout != null && draft.touchLayout == TouchDeck.SPLIT)
            blocks = draft.splitDpadLeft ? new String[]{"↑ ↓ ← →", "123"} : new String[]{"123", "↑ ↓ ← →"};
        choice(getContext().getString(R.string.controls_block), blocks, selected, i -> {
            selected=i; preview.invalidate(); updateScale();
        });
        scaleLabel=label(getContext().getString(R.string.controls_block_size),14); controls.addView(scaleLabel);
        scale = slider(getContext().getString(R.string.controls_block_size), 50, 30, value -> {
            preview.deck.placement(selected).scale = (value+70)/100f;
            preview.rebuild(); scaleLabel.setText(getContext().getString(R.string.controls_block_size_value, value + 70));
        }); updateScale();
        addMoveButtons();
        } else if (tab == 4) {
            buildExtra();
        } else if (tab == 3) {
            buildMapping();
        } else {
        choice(getContext().getString(R.string.game_button_style), getContext().getResources().getStringArray(R.array.game_button_styles),
                draft.minimalTouchStyle ? 1 : 0, i -> { draft.minimalTouchStyle = i == 1; preview.invalidate(); });
        choice(getContext().getString(R.string.game_button_theme),getContext().getResources().getStringArray(R.array.game_button_themes),Math.max(0,Math.min(2,draft.touchTheme)), i->{draft.touchTheme=i; preview.rebuild();});
        TextView opacity=label(getContext().getString(R.string.touch_button_opacity_value, draft.touchOpacity),14); controls.addView(opacity);
        int minimum = 20;
        slider(getContext().getString(R.string.touch_button_opacity),100-minimum,Math.max(0,Math.min(100-minimum,draft.touchOpacity-minimum)),v->{draft.touchOpacity=v+minimum; opacity.setText(getContext().getString(R.string.touch_button_opacity_value,v+minimum)); preview.invalidate();});
        if ("contrast".equals(AppPalette.selected(getContext()))) controls.addView(label(getContext().getString(R.string.touch_contrast_opacity),14));
        }
    }
    private void extraAction(String text, Runnable action) {
        TextView b = mappingButton(text,false,action);
        controls.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));
    }
    private void layouts() {
        ru.playsoftware.j2meloader.config.SharedProfileDialog.layouts(getContext(),draft,() -> {
            preview.rebuild();
            buildControls();
        });
    }
    private void exportDraft(boolean share) {
        ru.playsoftware.j2meloader.config.LayoutExchange.export(getContext(),
                new ru.playsoftware.j2meloader.config.TouchTemplate(getContext().getString(R.string.controls_layout),draft),share);
    }

    private void addControl() {
        if (draft.extraTouchButtons!=null && draft.extraTouchButtons.size()>=ExtraTouchButton.LIMIT) {
            android.widget.Toast.makeText(getContext(),R.string.template_limit,android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        new TouchElementDialog(getContext()).add(draft.platformControls,
                Integer.valueOf(TouchDeck.GAMEPAD).equals(draft.touchLayout) ? right -> {
                    if (right) draft.touchRightStick=true; else draft.touchLeftStick=true;
                    geometryKey=right ? "stick:right" : "stick:left";
                    preview.deck.geometry(geometryKey).hidden=false;
                    preview.rebuild();
                    buildControls();
                } : null,(button,keys)->{
            if (draft.extraTouchButtons==null) draft.extraTouchButtons=new java.util.ArrayList<>();
            for (int i=0;i<=ExtraTouchButton.LIMIT;i++) {
                float x=.5f+(i%3==1 ? -.27f : i%3==2 ? .27f : 0);
                float y=.18f+(i/3)*.16f;
                button.portrait.x=button.landscape.x=x;
                button.portrait.y=button.landscape.y=y;
                if (draft.extraTouchButtons.stream().noneMatch(b->Math.abs(b.position(landscape).x-x)<.16f
                        && Math.abs(b.position(landscape).y-y)<.12f)) break;
            }
            draft.extraTouchButtons.add(button);
            selectedButton=geometryKey=selectedExtra="extra:"+button.id;
            TouchChord.set(draft,selectedExtra,keys);
            preview.rebuild();
            buildControls();
        });
    }

    private void properties(TouchDeck.Key key) {
        new TouchElementDialog(getContext()).edit(preview.deck,key.id,landscape,
                selectable(key) && !key.id.startsWith("stick:"), remove -> {
            if (remove) {
                draft.extraTouchButtons.remove(preview.deck.extra(key.id));
                TouchChord.set(draft,key.id,new int[0]);
                selectedExtra=null;
            }
            preview.rebuild();
            buildControls();
        });
    }

    private void buildExtra() {
        choice(getContext().getString(R.string.controls_preview), getContext().getResources().getStringArray(R.array.controls_preview_orientations), landscape ? 1 : 0,
                i -> { landscape = i == 1; preview.rebuild(); buildControls(); });
        extraAction(getContext().getString(R.string.template_add),this::addControl);
        if (draft.extraTouchButtons == null || draft.extraTouchButtons.isEmpty()) return;
        java.util.ArrayList<ExtraTouchButton> list = draft.extraTouchButtons;
        String[] names = new String[list.size()]; int selectedIndex = 0;
        for (int i=0;i<list.size();i++) { names[i]=(i+1)+" · "+list.get(i).title(); if (("extra:"+list.get(i).id).equals(selectedExtra)) selectedIndex=i; }
        selectedExtra = "extra:"+list.get(selectedIndex).id;
        choice(getContext().getString(R.string.edit_extra_button),names,selectedIndex,i->{selectedExtra="extra:"+list.get(i).id; buildControls(); preview.invalidate();});
        ExtraTouchButton b = preview.deck.extra(selectedExtra);
        if (b == null) return;
        bindingAction(selectedExtra,TouchChord.resolve(draft,selectedExtra,
                b.code==ControllerInput.UNBOUND ? new int[0] : new int[]{b.code}));
        extraAction(getContext().getString(R.string.edit_label, b.title()),()->{
            android.widget.EditText input=new android.widget.EditText(getContext());input.setSingleLine(true);
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
            input.setText(b.label);
            input.setSelectAllOnFocus(true);
            ru.playsoftware.j2meloader.ui.MenuPrompt.show(getContext(),
                    getContext().getString(R.string.edit_label_hint), input,
                    getContext().getString(R.string.library_save), () -> {
                        b.label = input.getText().toString();
                        preview.rebuild();
                        buildControls();
                        return true;
                    });
        });
        controls.addView(label(getContext().getString(R.string.game_button_size) + " (70–120%)",14));
        slider(getContext().getString(R.string.game_button_size),50,Math.round(b.position(landscape).scale()*100)-70,
                v->{b.position(landscape).scale=(v+70)/100f;preview.rebuild();});
        controls.addView(label(getContext().getString(R.string.menu_opacity) + " (20–100%)",14));
        slider(getContext().getString(R.string.menu_opacity),80,Math.max(0,Math.min(80,b.opacity-20)),v->{b.opacity=v+20;preview.rebuild();});
        addMoveButtons();
        extraAction(getContext().getString(R.string.edit_remove),()->{TouchChord.set(draft,selectedExtra,new int[0]);list.remove(b);selectedExtra=null;preview.rebuild();buildControls();});
        controls.addView(label(getContext().getString(R.string.edit_drag, ExtraTouchButton.LIMIT),14));
    }

    private void stickDeadZone(boolean right) {
        String stickName = getContext().getString(right ? R.string.controls_right_stick : R.string.controls_left_stick);
        String id = right ? "stick:right/analog" : "stick:left/analog";
        if (draft.platformControls != null && draft.platformControls.analogSticks() > (right ? 1 : 0)) {
            boolean analog = draft.touchGamepadMappings != null && Integer.valueOf(1).equals(draft.touchGamepadMappings.get(id));
            choice(getContext().getString(R.string.edit_output, stickName), new String[]{getContext().getString(R.string.edit_mapped), getContext().getString(R.string.edit_axes)}, analog ? 1 : 0, i -> {
                if (draft.touchGamepadMappings == null) draft.touchGamepadMappings = new java.util.HashMap<>();
                if (i == 1) draft.touchGamepadMappings.put(id, 1); else draft.touchGamepadMappings.remove(id);
                preview.rebuild();
            });
        }
        String name = getContext().getString(R.string.edit_dead, stickName);
        int value = Math.max(10, Math.min(50, right ? draft.touchRightDeadZone : draft.touchLeftDeadZone));
        TextView caption = label(name + " · " + value + "%", 14);
        controls.addView(caption);
        slider(name, 40, value - 10, n -> {
            if (right) draft.touchRightDeadZone = n + 10; else draft.touchLeftDeadZone = n + 10;
            caption.setText(name + " · " + (n + 10) + "%");
        });
    }

    private int acceptLabel;
    public TouchLayoutEditor acceptLabel(int label) {
        acceptLabel = label;
        return this;
    }

    private boolean assigning, adapting;
    private final java.util.ArrayList<String> templateKeys = new java.util.ArrayList<>();

    /** Start in assignment mode without affecting the usual quick editor. */
    public TouchLayoutEditor assignButtons(boolean differentControls) {
        adapting = differentControls;
        quick = false;
        assigning = true;
        tab = 3;
        selectedButton = "";
        return this;
    }

    private boolean selectable(TouchDeck.Key key) {
        return !key.isLayoutSwitch() && !key.id.equals("dial")
                && !(preview.deck.platformLayout() && key.id.startsWith("literal:"));
    }

    private void assignAction(String id, int code) {
        if (id.startsWith("extra:")) preview.deck.extra(id).code = code;
        else if (id.startsWith("platform:")) {
            if (draft.platformTouchMappings == null) draft.platformTouchMappings = new java.util.HashMap<>();
            draft.platformTouchMappings.put(id, code);
        } else {
            if (draft.touchGamepadMappings == null) draft.touchGamepadMappings = new java.util.HashMap<>();
            draft.touchGamepadMappings.put(id,code);
        }
        preview.rebuild();
        buildControls();
    }

    private boolean isStickSlot(String key, String slot) {
        if (!key.startsWith("stick:")) return false;
        String prefix = key.equals("stick:right") ? "stick2/" : "";
        for (String direction : VirtualStick.DIRECTIONS) if ((prefix + direction).equals(slot)) return true;
        return false;
    }

    private void bind(String id,int[] current) {
        new TouchKeyPicker(getContext(),draft.platformControls).show(current,keys->{
            TouchChord.set(draft,id,keys);
            assignAction(id,keys.length==0 ? ControllerInput.UNBOUND : keys[0]);
        });
    }

    private void bindingAction(String id,int[] keys) {
        String title=keys.length==0 ? getContext().getString(R.string.mapper_unbound)
                : TouchChord.label(draft.platformControls,keys);
        TextView action=mappingButton(getContext().getString(R.string.edit_sends)+" · "+title,false,()->bind(id,keys));
        action.setMaxLines(2);
        action.setEllipsize(android.text.TextUtils.TruncateAt.END);
        controls.addView(action,new LinearLayout.LayoutParams(-1,dp(48)));
    }

    private int[] directionKeys(String id) {
        return TouchChord.resolve(draft,id,TouchMappings.resolve(draft.touchGamepadMappings,id,
                code -> draft.platformControls==null ? TouchMappings.validCode(code) : draft.platformControls.hasKey(code)));
    }

    private void templateMapping() {
        templateKeys.clear();
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<int[]> outputs = new java.util.ArrayList<>();
        String[] slots = getContext().getResources().getStringArray(R.array.touch_mapping_buttons);
        for (TouchDeck.Key k : preview.deck.getKeys()) {
            if (!selectable(k)) continue;
            if (k.id.startsWith("stick:")) {
                boolean right = k.id.equals("stick:right");
                if (draft.touchGamepadMappings != null && Integer.valueOf(1).equals(
                        draft.touchGamepadMappings.get(k.id+"/analog"))) continue;
                for (String direction : VirtualStick.DIRECTIONS) {
                    String id = (right ? "stick2/" : "") + direction;
                    templateKeys.add(id);
                    names.add(getContext().getString(right ? R.string.controls_right_stick :
                            R.string.controls_left_stick) + " · " + slots[TouchMappings.index(direction)]);
                    outputs.add(directionKeys(id));
                }
                continue;
            }
            templateKeys.add(k.id);
            int at = TouchMappings.index(k.id);
            String label = at >= 0 ? slots[at] : k.label;
            if (k.isExtra()) label = getContext().getString(R.string.edit_extra) + " " +
                    (draft.extraTouchButtons.indexOf(preview.deck.extra(k.id))+1) + " · " + k.label;
            if (k.id.startsWith("platform:")) label = draft.platformControls.find(
                    Integer.parseInt(k.id.substring(draft.platformControls.slotPrefix().length()))).name;
            names.add(label);
            outputs.add(k.codes);
        }
        for (TouchDeck.Key key : preview.deck.getKeys()) {
            if (preview.deck.at(key.bounds.centerX(),key.bounds.centerY()) != key) {
                controls.addView(label(getContext().getString(R.string.template_overlap), 14));
                break;
            }
        }
        if (!names.isEmpty()) {
            int index = Math.max(0,templateKeys.indexOf(selectedButton));
            selectedButton = templateKeys.get(index);
            String slot = selectedButton;
            String[] keys = names.toArray(new String[0]);
            for (int i=0; i<keys.length; i++) if (outputs.get(i).length==0) keys[i]="○  "+keys[i];
            choice(getContext().getString(R.string.edit_screen_button), keys, index, i -> {
                selectedButton = templateKeys.get(i); buildControls(); preview.invalidate();
            });
            bindingAction(slot,outputs.get(index));
        }
        choice(getContext().getString(R.string.controls_preview),
                getContext().getResources().getStringArray(R.array.controls_preview_orientations), landscape ? 1 : 0,
                i -> { landscape=i==1; preview.rebuild(); buildControls(); });
        if (adapting) controls.addView(label(getContext().getString(R.string.template_adapt), 14));
    }

    private void chooseSlot(TouchDeck.Key key, float x, float y) {
        String id = key.id;
        if (id.startsWith("stick:")) {
            if (draft.touchGamepadMappings!=null && Integer.valueOf(1).equals(
                    draft.touchGamepadMappings.get(id+"/analog"))) { properties(key); return; }
            VirtualStick stick = new VirtualStick();
            stick.sample(x-key.bounds.centerX(),y-key.bounds.centerY(),0);
            id = (id.equals("stick:right") ? "stick2/" : "") +
                    (stick.sector < 0 ? "up" : VirtualStick.DIRECTIONS[stick.sector]);
        }
        selectedButton=id;
        settings.scrollTo(0,0);
        buildControls();
        bind(id,key.id.startsWith("stick:") ? directionKeys(id) : key.codes);
    }

    private void platformMapping() {
        PlatformControls platform = draft.platformControls;
        java.util.List<PlatformControls.Button> buttons = platform.buttons();
        String[] names = new String[buttons.size()];
        int selected = 0;
        for (int i = 0; i < buttons.size(); i++) {
            names[i] = buttons.get(i).name;
            if ((platform.prefix + buttons.get(i).code).equals(selectedButton)) selected = i;
        }
        int source = buttons.get(selected).code;
        selectedButton = platform.prefix + source;
        choice(getContext().getString(R.string.edit_screen_button), names, selected, i -> {
            selectedButton = platform.prefix + buttons.get(i).code;
            buildControls(); preview.invalidate();
        });
        int target = platform.touchTarget(draft, source);
        int index = 0;
        while (buttons.get(index).code != target) index++;
        choice(getContext().getString(R.string.edit_sends), names, index, i -> {
            if (draft.platformTouchMappings == null) draft.platformTouchMappings = new java.util.HashMap<>();
            TouchChord.set(draft,selectedButton,new int[0]);
            if (buttons.get(i).code == source) draft.platformTouchMappings.remove(selectedButton);
            else draft.platformTouchMappings.put(selectedButton, buttons.get(i).code);
            preview.rebuild();
        });
    }
    private void mappingPreset() {
        int preset = draft.touchGamepadMappings == null || draft.touchGamepadMappings.isEmpty() ? 0
                : draft.touchGamepadMappings.equals(TouchMappings.template(true)) ? 1 : 2;
        choice(getContext().getString(R.string.touch_mapping_template),
                getContext().getResources().getStringArray(R.array.touch_mapping_templates), preset, i -> {
                    if (i == 2) return;
                    java.util.HashMap<String, Integer> next = TouchMappings.template(i == 1);
                    if (draft.touchGamepadMappings != null)
                        draft.touchGamepadMappings.forEach((id, code) -> { if (id.startsWith("stick2/") || id.endsWith("/analog")) next.put(id, code); });
                    if (draft.touchChords!=null) draft.touchChords.keySet().removeIf(id ->
                            id.startsWith("literal:") || TouchMappings.index(id)>=0 && !id.startsWith("stick2/"));
                    draft.touchGamepadMappings = next;
                    preview.rebuild(); buildControls();
                });
    }

    private void buildMapping() {
        if (modern!=null || assigning || draft.touchChords!=null && !draft.touchChords.isEmpty() || draft.touchGamepadMappings != null && draft.touchGamepadMappings.keySet()
                .stream().anyMatch(k -> k.startsWith("literal:"))
                || draft.platformTouchMappings != null && draft.platformTouchMappings.containsValue(ControllerInput.UNBOUND)) {
            if (modern==null) assigning=true;
            templateMapping();
            if (Integer.valueOf(TouchDeck.GAMEPAD).equals(draft.touchLayout)) mappingPreset();
            return;
        }
        if (preview.deck.platformLayout()) { platformMapping(); return; }
        if (draft.touchLayout == null || draft.touchLayout != TouchDeck.GAMEPAD) {
            choice(getContext().getString(R.string.controls_layout), PlatformControls.layoutNames(draft, getContext()), PlatformControls.layoutChoice(draft),
                    i -> { PlatformControls.selectLayout(draft,i); preview.rebuild(); buildControls(); });
            return;
        }
        mappingPreset();
        String[] names = getContext().getResources().getStringArray(R.array.touch_mapping_buttons);
        if (draft.touchRightStick) {
            int count = names.length;
            names = java.util.Arrays.copyOf(names, TouchMappings.IDS.length);
            String[] directions = getContext().getResources().getStringArray(R.array.controls_directions);
            for (int i = count; i < names.length; i++)
                names[i] = getContext().getString(R.string.controls_right_stick_direction, directions[i - count]);
        }
        if (TouchMappings.index(selectedButton) < 0 || TouchMappings.index(selectedButton) >= names.length) selectedButton = "up";
        String[] assignments = new String[names.length];
        for (int i = 0; i < names.length; i++) assignments[i] = names[i] + " : " + assignment(TouchMappings.IDS[i]);
        choice(getContext().getString(R.string.touch_mapping_button), assignments, TouchMappings.index(selectedButton),
                i -> { selectedButton = TouchMappings.IDS[i]; buildControls(); preview.invalidate(); });
        // Keep the digit keys in the familiar telephone order below the navigation pad.
        int[][] rows = {{-6,-1,-7}, {-3,-5,-4}, {-2}, {49,50,51}, {52,53,54}, {55,56,57}, {42,48,35}};
        Integer assigned = draft.touchGamepadMappings == null ? null : draft.touchGamepadMappings.get(selectedButton);
        extraAction(getContext().getString(R.string.mapper_unbound), () -> setMapping(ControllerInput.UNBOUND));
        if (draft.platformControls != null) {
            java.util.List<PlatformControls.Button> buttons = draft.platformControls.buttons();
            String[] options = new String[buttons.size() + 1];
            options[0] = getContext().getString(R.string.choose);
            int current = 0;
            for (int i = 0; i < buttons.size(); i++) {
                PlatformControls.Button b = buttons.get(i);
                options[i + 1] = b.name;
                if (assigned != null && b.code == assigned) current = i + 1;
            }
            choice(getContext().getString(R.string.edit_action), options, current, i -> { if (i > 0) setMapping(buttons.get(i - 1).code); });
        }
        for (int[] rowCodes : rows) {
            LinearLayout row = new LinearLayout(getContext()); row.setGravity(Gravity.CENTER);
            for (int code : rowCodes) {
                TextView key = mappingButton(TouchMappings.glyph(code), assigned != null && assigned == code, () -> setMapping(code));
                key.setContentDescription(TouchMappings.glyph(code) + " (" + code + ")");
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1);
                params.setMargins(dp(2), 0, dp(2), 0); row.addView(key, params);
            }
            if (rowCodes.length == 1) {
                TextView automatic = mappingButton(getContext().getString(R.string.touch_mapping_default),
                        assigned == null, () -> {
                            TouchChord.set(draft,selectedButton,new int[0]);
                            if (draft.touchGamepadMappings != null) draft.touchGamepadMappings.remove(selectedButton);
                            preview.rebuild(); buildControls();
                        });
                automatic.setContentDescription(getContext().getString(R.string.touch_mapping_default_description));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 2);
                params.setMargins(dp(2), 0, dp(2), 0); row.addView(automatic, params);
            }
            controls.addView(row);
        }
    }
    private void setMapping(int code) {
        TouchChord.set(draft,selectedButton,new int[0]);
        if (draft.touchGamepadMappings == null) draft.touchGamepadMappings = new java.util.HashMap<>();
        draft.touchGamepadMappings.put(selectedButton, code);
        preview.rebuild(); buildControls();
    }
    private String assignment(String id) {
        int[] codes = TouchMappings.resolve(draft.touchGamepadMappings, id, code -> TouchMappings.validCode(code)
                || draft.platformControls != null && draft.platformControls.hasKey(code));
        if (codes.length == 0) return getContext().getString(R.string.mapper_unbound);
        StringBuilder text = new StringBuilder();
        for (int code : codes) {
            if (text.length() > 0) text.append(" + ");
            PlatformControls.Button button = draft.platformControls == null ? null : draft.platformControls.find(code);
            text.append(button != null ? button.face : TouchMappings.glyph(code)).append(" (").append(code).append(")");
        }
        return text.toString();
    }
    private TextView mappingButton(String text, boolean selected, Runnable action) {
        TextView button = label(text, 16); button.setGravity(Gravity.CENTER);
        ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(button, ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY);
        button.setSelected(selected);
        button.setTextColor(color(selected ? R.color.accent : R.color.text_primary));
        button.setFocusable(true); button.setClickable(true); button.setOnClickListener(v -> action.run());
        return button;
    }
    private void addMoveButtons() {
        LinearLayout move = new LinearLayout(getContext()); move.setGravity(Gravity.CENTER);
        icon(move,getContext().getString(R.string.controls_move_left),androidx.appcompat.R.drawable.abc_ic_ab_back_material,()->nudge(-1,0));
        icon(move,getContext().getString(R.string.controls_move_up),R.drawable.ic_arrow_up,()->nudge(0,-1));
        icon(move,getContext().getString(R.string.controls_move_down),R.drawable.ic_arrow_down,()->nudge(0,1));
        icon(move,getContext().getString(R.string.controls_move_right),androidx.appcompat.R.drawable.abc_ic_ab_back_material,()->nudge(1,0));
        ((ImageButton) move.getChildAt(3)).setRotation(180);
        controls.addView(move);
    }
    private void quickControls() {
        java.util.List<TouchDeck.Key> keys = preview.deck.editableKeys();
        for (TouchDeck.Key key:preview.deck.getKeys()) if (key.isExtra()) keys.add(key);
        if (keys.isEmpty()) {
            extraAction(getContext().getString(R.string.controls_layout), tools::performClick);
            return;
        }
        String[] names = new String[keys.size()];
        int index = 0;
        for (int i = 0; i < keys.size(); i++) {
            TouchDeck.Key key = keys.get(i);
            names[i] = "dial".equals(key.id) ? getContext().getString(R.string.pause_crank) : key.displayLabel();
            if (key.id.equals(geometryKey)) index = i;
        }
        geometryKey = keys.get(index).id;
        ButtonGeometry g = preview.deck.readGeometry(geometryKey);
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(row, new LinearLayout.LayoutParams(-1, dp(48)));
        Spinner picker = new Spinner(getContext());
        picker.setContentDescription(getContext().getString(R.string.touch_mapping_button));
        GameMenuDialog.styleChoices(picker, names, true);
        picker.setSelection(index);
        picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> parent) { }
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int i, long id) {
                if (row.getParent() != controls || keys.get(i).id.equals(geometryKey)) return;
                geometryKey = keys.get(i).id;
                buildControls();
                controls.getChildAt(2).requestFocus();
                preview.invalidate();
            }
        });
        row.addView(picker, new LinearLayout.LayoutParams(0, -1, 1));
        TouchDeck.Key current=keys.get(index);
        if (current.isExtra()) {
            ExtraTouchButton extra=preview.deck.extra(current.id);
            TextView edit=mappingButton(getContext().getString(R.string.template_modify),false,()->properties(current));
            edit.setTextSize(13);
            row.addView(edit,new LinearLayout.LayoutParams(0,-1,1));
            bindingAction(current.id,current.codes);
            quickSlider(R.string.pause_size,70,120,Math.round(extra.position(landscape).scale()*100),
                    value -> extra.position(landscape).scale=value/100f);
            if (!"contrast".equals(AppPalette.selected(getContext())))
                quickSlider(R.string.pause_opacity,20,100,extra.opacity,value -> extra.opacity=value);
            addMoveButtons();
            return;
        }
        TextView visibility = label(getContext().getString(g.hidden ? R.string.pause_show : R.string.pause_hide), 14);
        visibility.setFocusable(true);
        visibility.setGravity(Gravity.CENTER);
        visibility.setPadding(dp(8), 0, dp(8), 0);
        modern.control(visibility, false, true);
        visibility.setOnClickListener(v -> {
            ButtonGeometry change = preview.deck.geometry(geometryKey);
            change.hidden = !change.hidden;
            visibility.setText(change.hidden ? R.string.pause_show : R.string.pause_hide);
            preview.rebuild();
        });
        row.addView(visibility, new LinearLayout.LayoutParams(-2, -1));
        icon(row, getContext().getString(R.string.pause_reset), R.drawable.ic_restore, () -> {
            preview.deck.resetGeometry(geometryKey);
            buildControls();
            controls.getChildAt(2).requestFocus();
        });
        float ratio = g.height / g.width;
        quickSlider(R.string.pause_size, 25, 300, Math.round(g.width * 100), value -> {
            ButtonGeometry change = preview.deck.geometry(geometryKey);
            change.width = value / 100f;
            change.height = Math.min(3f, Math.max(.25f, change.width * ratio));
        });
        if ("contrast".equals(AppPalette.selected(getContext())))
            controls.addView(label(getContext().getString(R.string.touch_contrast_opacity), 14));
        else quickSlider(R.string.pause_opacity, 20, 100, g.opacity > 0 ? g.opacity : 100, value -> preview.deck.geometry(geometryKey).opacity = value);
        addMoveButtons();
    }

    private void quickSlider(int title, int min, int max, int value, java.util.function.IntConsumer update) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        String name = getContext().getString(title);
        TextView number = label(value + "%", 13);
        number.setGravity(Gravity.END);
        TextView caption = label(name, 13);
        float longest = Math.max(caption.getPaint().measureText(getContext().getString(R.string.pause_size)),
                caption.getPaint().measureText(getContext().getString(R.string.pause_opacity)));
        row.addView(caption, new LinearLayout.LayoutParams((int) Math.ceil(longest) + dp(3), -2));
        number.setMinWidth((int) Math.ceil(number.getPaint().measureText("300%")));
        SeekBar slider = slider(name, max - min, value - min, n -> {
            update.accept(n + min);
            number.setText((n + min) + "%");
            preview.rebuild();
        });
        controls.removeView(slider);
        modern.slider(slider);
        row.addView(slider, new LinearLayout.LayoutParams(0, dp(48), 1));
        row.addView(number, new LinearLayout.LayoutParams(-2, -2));
        controls.addView(row);
    }

    private void individualControls() {
        java.util.List<TouchDeck.Key> keys = preview.deck.editableKeys();
        if (keys.isEmpty()) return;
        int index = 0;
        String[] labels = new String[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            labels[i] = keys.get(i).label;
            if (keys.get(i).id.equals(geometryKey)) index = i;
        }
        geometryKey = keys.get(index).id;
        choice(getContext().getString(R.string.touch_mapping_button), labels, index, i -> { geometryKey = keys.get(i).id; buildControls(); preview.invalidate(); });
        ButtonGeometry g = preview.deck.geometry(geometryKey);
        for (boolean horizontal : new boolean[]{true, false}) {
            String name = horizontal ? getContext().getString(R.string.PREF_WIDTH) : getContext().getString(R.string.PREF_HEIGHT);
            int value = Math.round((horizontal ? g.width : g.height) * 100);
            TextView caption = label(name + " · " + value + "%", 14);
            controls.addView(caption);
            slider(name, 275, value - 25, n -> {
                if (horizontal) g.width = (n + 25) / 100f; else g.height = (n + 25) / 100f;
                caption.setText(name + " · " + (n + 25) + "%"); preview.rebuild();
            });
        }
        android.widget.CheckBox shown = new android.widget.CheckBox(getContext());
        shown.setText(getContext().getString(R.string.edit_show)); shown.setChecked(!g.hidden);
        shown.setOnCheckedChangeListener((v, yes) -> { g.hidden = !yes; preview.rebuild(); });
        controls.addView(shown);
        addMoveButtons();
    }

    private RectF selectedBounds() {
        if (handleMode) return preview.handleBounds();
        if (preview.pressedKey!=null) {
            for (TouchDeck.Key k:preview.deck.getKeys()) if (k.id.equals(preview.pressedKey.id)) return k.bounds;
            return null;
        }
        if (tab == 4 || tab == 1 && individual) {
            String id = tab == 4 ? selectedExtra : geometryKey;
            for (TouchDeck.Key key : preview.deck.getKeys()) if (key.id.equals(id)) return key.bounds;
            return null;
        }
        return preview.deck.groupBounds(selected);
    }

    private void nudge(int dx, int dy) {
        RectF b = snap ? selectedBounds() : null;
        if (b == null) move(dx * FREE_NUDGE * preview.density, dy * FREE_NUDGE * preview.density);
        else move(gridDelta(b.centerX(), dx), gridDelta(b.centerY(), dy));
    }

    // An off-grid button advances to the next line in the requested direction.
    private float gridDelta(float center, int direction) {
        if (direction == 0) return 0;
        return direction * (float) (Math.floor(direction * center / preview.step + .001) + 1) * preview.step - center;
    }

    private void move(float x,float y) {
        if (handleMode) GameHandlePlacement.move(draft, landscape, preview.safeArea(), dp(48), x, y);
        else if (preview.pressedKey!=null) {
            String id=preview.pressedKey.id;
            if (preview.pressedKey.isExtra()) preview.deck.moveExtra(id,x,y);
            else preview.deck.moveButton(id,x,y);
        }
        else if (quick && geometryKey!=null && geometryKey.startsWith("extra:")) preview.deck.moveExtra(geometryKey,x,y);
        else if (tab == 1 && individual && geometryKey != null) preview.deck.moveButton(geometryKey, x, y);
        else if (tab == 4) preview.deck.moveExtra(selectedExtra,x,y);
        else preview.deck.moveGroup(selected,x,y);
        preview.invalidate();
    }
    private void updateScale() {
        if(scale==null) return;
        TouchPlacement p = draft.touchPlacements == null ? null : draft.touchPlacements.get(preview.deck.placementId(selected));
        int value = p == null ? 100 : Math.round(p.scale()*100);
        scale.setProgress(value-70); scaleLabel.setText(getContext().getString(R.string.controls_block_size_value, value));
    }
    private SeekBar slider(String name,int max,int value,java.util.function.IntConsumer changed) {
        SeekBar bar = new SeekBar(getContext()); bar.setContentDescription(name); bar.setMax(max); bar.setProgress(value);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color(R.color.accent)));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(color(R.color.accent)));
        controls.addView(bar,new LinearLayout.LayoutParams(-1,dp(48)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar v) { }
            public void onStopTrackingTouch(SeekBar v) { }
            public void onProgressChanged(SeekBar v,int n,boolean user) { if(user) changed.accept(n); }
        }); return bar;
    }
    private Spinner choice(String name,String[] values,int selected,java.util.function.IntConsumer change) {
        LinearLayout row = new LinearLayout(getContext()) {
            @Override protected void onMeasure(int w, int h) {
                TextView caption = (TextView) getChildAt(0);
                int available = MeasureSpec.getSize(w);
                boolean stack = available < dp(284) * getResources().getConfiguration().fontScale
                        || caption.getPaint().measureText(name) + dp(10) > available / 2.4f;
                int direction = stack ? VERTICAL : HORIZONTAL;
                if (getOrientation() != direction) {
                    setOrientation(direction);
                    for (int i = 0; i < 2; i++) {
                        LayoutParams lp = (LayoutParams) getChildAt(i).getLayoutParams();
                        lp.width = stack ? LayoutParams.MATCH_PARENT : 0;
                        lp.weight = stack ? 0 : i == 0 ? 1 : 1.4f;
                    }
                }
                super.onMeasure(w, h);
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption = label(name, 14);
        caption.setPadding(0, dp(6), dp(6), dp(4));
        row.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        Spinner spinner=new Spinner(getContext()); spinner.setContentDescription(name);
        GameMenuDialog.styleChoices(spinner, values, true);
        caption.setOnClickListener(v -> spinner.performClick());
        caption.setFocusable(false);
        spinner.setSelection(selected); int[] current={selected};
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> p) { }
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int index,long id) {
                if(current[0]!=index) {current[0]=index; change.accept(index);}
            }
        }); spinner.setMinimumHeight(dp(48)); row.addView(spinner,new LinearLayout.LayoutParams(0,-2,1.4f)); controls.addView(row);
        return spinner;
    }
    private ImageButton icon(LinearLayout parent,String name,int resource,Runnable action) {
        ImageButton button=new ImageButton(getContext()); button.setImageResource(resource);
        button.setImageTintList(android.content.res.ColorStateList.valueOf(color(R.color.accent)));
        button.setBackgroundResource(R.drawable.bg_library_tab); button.setPadding(dp(12),dp(12),dp(12),dp(12));
        if (modern != null) modern.navigation(button);
        button.setContentDescription(name); button.setTooltipText(name); button.setOnClickListener(v->action.run());
        parent.addView(button,new LinearLayout.LayoutParams(dp(48),dp(48)));
        return button;
    }
    private TextView label(String text,int size) {
        TextView label=new TextView(getContext()); label.setText(text); label.setTextSize(size);
        label.setTextColor(color(R.color.text_primary)); return label;
    }
    private int color(int id) { return AppPalette.color(getContext(),id); }
    private int dp(int value) { return Math.round(value*getContext().getResources().getDisplayMetrics().density); }

    final class Preview extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final TouchDeck deck;
        final TouchPreviewHost host;
        final float density = getResources().getDisplayMetrics().density;
        final float step = STEP * density;
        private float areaWidth, areaHeight;
        float zoom=1, offsetX,offsetY,lastX,lastY;
        private float grabX, grabY;
        private boolean dragging;
        private final int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        int pointer=-1;
        Preview(Context context) {
            super(context); setContentDescription(getContext().getString(R.string.controls_touch_preview));
            host = new TouchPreviewHost(context, TouchLayoutEditor.this.getWindow().getDecorView(), draft);
            deck=TouchDeck.forEditor(draft,density,new TouchDeck.Sink() {
                public void press(int key) { } public void release(int key) { } public void repeat(int key) { }
                public void feedback() { } public void invalidate() { Preview.this.invalidate(); }
            });
            host.configure(deck);
            rebuild();
        }
        void rebuild() {
            android.graphics.Rect area = host.measure(landscape, deck.compactMode());
            areaWidth = area.width();
            areaHeight = area.height();
            deck.setTheme(getContext());
            deck.layout(areaWidth, areaHeight);
            zoom = Math.max(.01f, Math.min((getWidth()-dp(16))/areaWidth,(getHeight()-dp(16))/areaHeight));
            offsetX = (getWidth()-areaWidth*zoom)/2;
            offsetY = (getHeight()-areaHeight*zoom)/2;
            invalidate();
        }
        private float[] gridDots;
        private int columns, rows;

        private void drawGrid(Canvas canvas, float width, float height) {
            int cols = (int) Math.ceil(width / step) - 1;
            int lines = (int) Math.ceil(height / step) - 1;
            if (cols <= 0 || lines <= 0) return;
            if (columns != cols || rows != lines) {
                columns = cols;
                rows = lines;
                gridDots = new float[2 * cols * lines];
                int i = 0;
                for (int y = 1; y <= lines; y++) for (int x = 1; x <= cols; x++) {
                    gridDots[i++] = x * step;
                    gridDots[i++] = y * step;
                }
            }
            // The deck paints its own background outside the game area.
            canvas.save();
            for (TouchDeck.Key key : deck.getKeys()) canvas.clipOutRect(key.bounds);
            paint.setColor(color(R.color.text_primary));
            paint.setAlpha(86);
            paint.setStrokeWidth(Math.min(step / 4f, Math.max(1.5f, dp(1)) / zoom));
            canvas.drawPoints(gridDots, paint);
            canvas.restore();
        }

        private RectF safeArea() { return new RectF(0, 0, areaWidth, areaHeight); }
        private RectF handleBounds() { return GameHandlePlacement.bounds(draft, landscape, safeArea(), dp(48)); }
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { super.onSizeChanged(w,h,oldw,oldh); rebuild(); }
        @Override protected void onDraw(Canvas canvas) {
            float w = areaWidth, h = areaHeight;
            canvas.save(); canvas.translate(offsetX,offsetY); canvas.scale(zoom,zoom);
            paint.setColor(color(R.color.background)); canvas.drawRect(0,0,w,h,paint);
            RectF game=deck.gameArea(w,h); paint.setColor(color(R.color.mapper_lcd)); canvas.drawRect(game,paint);
            paint.setColor(color(R.color.mapper_lcd_text)); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(20));
            if (frame != null && !frame.isRecycled() && !game.isEmpty()) {
                float fit = Math.min(game.width() / frame.getWidth(), game.height() / frame.getHeight());
                float dx = frame.getWidth() * fit / 2, dy = frame.getHeight() * fit / 2;
                canvas.drawBitmap(frame, null, new RectF(game.centerX()-dx, game.centerY()-dy,
                        game.centerX()+dx, game.centerY()+dy), null);
            } else if (!assigning) canvas.drawText("AbyssME",game.centerX(),game.centerY(),paint);
            deck.draw(canvas);
            if (snap && grid.getVisibility()==View.VISIBLE) drawGrid(canvas, w, h);
            if (handleMode) {
                RectF handle = handleBounds();
                android.graphics.drawable.Drawable icon = getContext().getDrawable(R.drawable.ic_arrow_down).mutate();
                paint.setColor(color(R.color.touch_button));
                canvas.drawRoundRect(handle, dp(6), dp(6), paint);
                icon.setTint(color(R.color.accent));
                icon.setBounds(Math.round(handle.left + dp(4)), Math.round(handle.top + dp(4)),
                        Math.round(handle.right - dp(4)), Math.round(handle.bottom - dp(4)));
                icon.draw(canvas);
            }
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2/zoom); paint.setColor(color(R.color.accent));
            if (!handleMode && tab == 1 && individual) {
                for (TouchDeck.Key key : deck.getKeys()) if (key.id.equals(geometryKey)) {
                    float radius = key.id.equals("dial") ? key.bounds.width()/2 : 5/zoom;
                    canvas.drawRoundRect(key.bounds, radius, radius, paint);
                }
            } else if (!handleMode && tab == 4) {
                for (TouchDeck.Key key : deck.getKeys()) if (key.id.equals(selectedExtra)) canvas.drawRoundRect(key.bounds,dp(5),dp(5),paint);
            } else if (!handleMode && tab == 3) {
                for (TouchDeck.Key key : deck.getKeys()) {
                    if (selectable(key) && key.codes.length == 0 && !key.id.startsWith("stick:")) {
                        paint.setColor(0xffffa740);
                        RectF marker = new RectF(key.bounds);
                        if (selectedButton.equals(key.id)) marker.inset(3 / zoom, 3 / zoom);
                        canvas.drawRoundRect(marker,dp(5),dp(5),paint);
                    }
                    if (selectedButton.equals(key.id) || isStickSlot(key.id,selectedButton)) {
                        paint.setColor(color(R.color.accent));
                        canvas.drawRoundRect(key.bounds,dp(5),dp(5),paint);
                    }
                }
            } else canvas.drawRoundRect(handleMode ? handleBounds() : deck.groupBounds(selected),dp(5),dp(5),paint);
            if (snap && dragging) {
                RectF b = selectedBounds();
                if (b != null) {
                    paint.setAlpha(200);
                    canvas.drawLine(0, b.centerY(), w, b.centerY(), paint);
                    canvas.drawLine(b.centerX(), 0, b.centerX(), h, paint);
                }
            }
            paint.setStyle(Paint.Style.FILL);
            canvas.restore();
        }
        private void beginDrag(MotionEvent event, float x, float y) {
            RectF b = selectedBounds();
            if (b == null) return;
            pointer = event.getPointerId(0);
            dragging = false;
            lastX = x;
            lastY = y;
            grabX = x - b.centerX();
            grabY = y - b.centerY();
            getParent().requestDisallowInterceptTouchEvent(true);
        }

        private void dragTo(float x, float y) {
            if (!snap) {
                move(x - lastX, y - lastY);
                lastX = x;
                lastY = y;
                return;
            }
            if (!dragging && Math.hypot(x - lastX, y - lastY) * zoom <= slop) return;
            RectF b = selectedBounds();
            if (b == null) return;
            // Quantize the absolute center. Small motion events must accumulate.
            float dx = Math.round((x - grabX) / step) * step - b.centerX();
            float dy = Math.round((y - grabY) / step) * step - b.centerY();
            if (!dragging) invalidate();
            dragging = true;
            if (Math.abs(dx) > .001f || Math.abs(dy) > .001f) move(dx, dy);
        }

        private TouchDeck.Key pressedKey;
        private void finishGesture() {
            removeCallbacks(hold);
            pressedKey=null;
            dragging=false;
            pointer=-1;
            getParent().requestDisallowInterceptTouchEvent(false);
            invalidate();
        }
        private final Runnable hold=()-> {
            TouchDeck.Key key=pressedKey;
            if (key!=null && !dragging) {
                finishGesture();
                properties(key);
            }
        };

        @Override public boolean onTouchEvent(MotionEvent event) {
            int index=event.findPointerIndex(pointer);
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN) {
                float x=(event.getX()-offsetX)/zoom,y=(event.getY()-offsetY)/zoom;
                if (x < 0 || y < 0 || x >= areaWidth || y >= areaHeight) return false;
                if (handleMode) {
                    if (!handleBounds().contains(x, y)) return false;
                    beginDrag(event, x, y);
                    return true;
                }
                if (tab==3 && (assigning || modern!=null) || modern!=null && (tab==1 && individual || tab==4)) {
                    TouchDeck.Key key=deck.at(x,y);
                    if (key==null || tab==4 && !key.isExtra()) return true;
                    pressedKey=key;
                    if (key.isExtra()) selectedExtra=key.id;
                    geometryKey=key.id;
                    selectedButton=key.id;
                    beginDrag(event,x,y);
                    postDelayed(hold,android.view.ViewConfiguration.getLongPressTimeout());
                    invalidate();
                    return true;
                }
                if (tab == 1 && individual) {
                    java.util.List<TouchDeck.Key> keys = deck.getKeys();
                    for (int i = keys.size()-1; i >= 0; i--) {
                        TouchDeck.Key key = keys.get(i);
                        if (key.isExtra() || !key.bounds.contains(x,y)) continue;
                        geometryKey=key.id; beginDrag(event, x, y);
                        buildControls(); invalidate(); break;
                    }
                    return true;
                }
                if (tab == 4) {
                    java.util.List<TouchDeck.Key> keys=deck.getKeys();
                    for(int i=keys.size()-1;i>=0;i--) { TouchDeck.Key key=keys.get(i);
                        if(key.isExtra() && key.bounds.contains(x,y)) {selectedExtra=key.id;beginDrag(event, x, y);
                            buildControls();invalidate();return true;}
                    } return true;
                }
                if (tab == 3) {
                    TouchDeck.Key key = deck.at(x,y);
                    if (key != null) {
                        if (key.isLayoutSwitch()) { deck.down(0,x,y); deck.up(0); if (assigning) buildControls(); }
                        else if (assigning) chooseSlot(key,x,y);
                        else if (key.isMappable()) { selectedButton = key.id; buildControls(); }
                        invalidate(); return true;
                    }
                    return true;
                }
                for(int i=0;i<deck.groupCount();i++) if(deck.groupBounds(i).contains(x,y)) {
                    boolean changed=selected!=i;
                    selected=i; beginDrag(event, x, y);
                    if(changed && tab==1) buildControls(); else updateScale();
                    invalidate();
                    return true;
                }
                return false;
            }
            if (pressedKey!=null) {
                int action=event.getActionMasked();
                if (action==MotionEvent.ACTION_CANCEL || index<0) { finishGesture(); return true; }
                boolean up=action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP && event.getActionIndex()==index;
                if (!up && action!=MotionEvent.ACTION_MOVE) return true;
                float x=(event.getX(index)-offsetX)/zoom,y=(event.getY(index)-offsetY)/zoom;
                if (dragging || Math.hypot(x-lastX,y-lastY)*zoom>slop) {
                    removeCallbacks(hold);
                    dragging=true;
                    dragTo(x,y);
                }
                if (up) {
                    TouchDeck.Key key=pressedKey;
                    boolean moved=dragging;
                    finishGesture();
                    if (!moved && key.isLayoutSwitch()) { deck.down(0,x,y); deck.up(0); }
                    else if (!moved && selectable(key)) { chooseSlot(key,x,y); return true; }
                    buildControls();
                }
                return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_MOVE && index>=0) {
                float x=(event.getX(index)-offsetX)/zoom,y=(event.getY(index)-offsetY)/zoom;
                dragTo(x, y); return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP || event.getActionMasked()==MotionEvent.ACTION_CANCEL
                    || event.getActionMasked()==MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex())==pointer) {
                if (snap && index >= 0 && event.getActionMasked() != MotionEvent.ACTION_CANCEL)
                    dragTo((event.getX(index)-offsetX)/zoom, (event.getY(index)-offsetY)/zoom);
                dragging = false;
                invalidate();
                pointer=-1; getParent().requestDisallowInterceptTouchEvent(false); performClick(); return true;
            }
            return pointer>=0;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
        @Override protected void onDetachedFromWindow() { removeCallbacks(hold); deck.cancel(); super.onDetachedFromWindow(); }
    }
}
