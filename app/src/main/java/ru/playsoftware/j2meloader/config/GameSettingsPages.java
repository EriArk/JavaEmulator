/* Copyright 2026. Licensed under the Apache License, Version 2.0. */
package ru.playsoftware.j2meloader.config;

import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.input.TouchDeck;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** Shared library/runtime editor. Game edits and optional tests share one draft. */
public final class GameSettingsPages {
    public interface Host {
        void preview(ProfileModel draft);
        default void saved() {}
        void mapping(ProfileModel draft, Runnable back);
        default boolean touchZonesAvailable() { return false; }
        default android.graphics.Bitmap touchZoneFrame() { return null; }
        void advanced();
        void back();
        default void legacyControls() { advanced(); }
        default boolean supportsCompactBar() { return false; }
        default boolean mophunTuning() { return true; }
    }
    private final GameMenuDialog menu;
    private final ProfileModel draft;
    private final Host host;
    private final boolean live;
    private final boolean javaGame;
    private final ProfileModel original;
    private final GameEdits edits;
    private final boolean legacyActive;
    private Runnable controlsBack;
    private Runnable homeAction;
    public void setHomeAction(Runnable action) { homeAction = action; }

    public GameSettingsPages(GameMenuDialog menu, ProfileModel current, boolean live, Host host) {
        this(menu, current, live, true, host);
    }
    public GameSettingsPages(GameMenuDialog menu, ProfileModel current, boolean live, boolean javaGame, Host host) {
        this.menu = menu; this.draft = ProfilesManager.copy(current); this.host = host; this.live = live;
        this.javaGame = javaGame;
        this.original = current;
        if (draft.touchLayout == null) draft.touchLayout = draft.dir != null
                && new java.io.File(draft.dir + Config.MIDLET_KEY_LAYOUT_FILE).exists() ? 2 : 0;
        legacyActive = draft.touchLayout == 2;
        draft.ensureKeyMappingProfiles();
        edits = new GameEdits(current, draft, host::saved);
        menu.bindGame(edits);
    }

    static void stickChoices(GameMenuDialog menu, ProfileModel draft, Runnable refresh) {
        menu.choice(menu.text(R.string.edit_direction), new String[]{menu.text(R.string.controls_dpad), menu.text(R.string.edit_round)}, draft.touchLeftStick ? 1 : 0,
                i -> { draft.touchLeftStick = i == 1; refresh.run(); });
        menu.toggle(menu.text(R.string.edit_virtual_right), draft.touchRightStick, enabled -> draft.touchRightStick = enabled);
        menu.choice(menu.text(R.string.game_keypad_placement), menu.labels(R.array.game_keypad_placements),
                draft.touchGamepadOverlay ? 1 : 0, i -> draft.touchGamepadOverlay = i == 1);
    }

    public void home() {
        if (homeAction != null) { homeAction.run(); return; }
        if (live) { host.back(); return; }
        menu.page(menu.text(R.string.game_settings_title));
        menu.action(menu.text(R.string.game_display), R.drawable.ic_quick_size, this::display);
        menu.action(menu.text(R.string.game_controls), R.drawable.ic_action_keyboard, this::controls);
        if (javaGame) menu.action(menu.text(R.string.game_advanced), R.drawable.ic_baseline_tune_24, this::advanced);
        trialAction();
    }

    public void display() {
        menu.page(menu.text(R.string.game_display));
        profileAction(this::display, SharedProfiles.GRAPHICS);

        if (javaGame && !live) GameRecovery.offer(menu, original, host::preview, this::display);
        if (javaGame) SharedProfileDialog.background(menu, draft, this::display);
        if (draft.platformControls == ru.playsoftware.j2meloader.input.PlatformControls.forEngine("pewpew"))
            menu.choice(menu.text(R.string.edit_matrix), new String[]{menu.text(R.string.edit_matrix_color), menu.text(R.string.edit_matrix_red)}, draft.pewStandalone ? 1 : 0,
                    i -> draft.pewStandalone = i == 1);
        menu.choice(menu.text(R.string.game_picture_size), menu.labels(R.array.game_picture_sizes), clamp(draft.screenScaleType, 4),
                i -> { draft.screenScaleType = i; draft.screenScaleRatio = 100; });
        menu.choice(menu.text(R.string.game_rotation), menu.labels(R.array.game_rotations),
                Math.floorMod(draft.screenRotation / 90, 4), i -> draft.screenRotation = i * 90);
        if (!BuildConfig.HANDHELD_MODE) menu.choice(menu.text(R.string.game_orientation), menu.labels(R.array.game_orientations),
                Math.max(0, clamp(draft.orientation, 4) - 1), i -> draft.orientation = i + 1);
        if (javaGame) resolutionChoice(this::display);
        if (javaGame) menu.choice(menu.text(R.string.pref_screen_gravity), menu.labels(R.array.pref_screen_gravity_entries),
                clamp(draft.screenGravity, 5), i -> draft.screenGravity = i);
        if (!enhancementGpuAvailable() || draft.getRetroShader() == 0) {
            menu.toggle(menu.text(R.string.game_smoothing), draft.screenFilter, value -> draft.screenFilter = value);
            screenEffectChoice(menu, draft);
        }
        menu.action(menu.text(R.string.game_enhancements), R.drawable.ic_quick_quality, this::enhancements);
        frameRateChoice();
        if (speedAvailable()) speedChoice(menu, draft);
        if (javaGame) menu.action(menu.text(R.string.game_advanced), R.drawable.ic_baseline_tune_24, this::advanced);
        footer();
    }

    /** Native phone renderer capabilities, shared by pre-game and in-game panels. */
    public void nativePhoneDisplay() { nativePhoneDisplay(1); }

    public void nativePhoneDisplay(int supportedModes) {
        menu.page(menu.text(R.string.game_display));
        profileAction(() -> nativePhoneDisplay(supportedModes), SharedProfiles.GRAPHICS);
        int mask = supportedModes >= 1 && supportedModes <= 7 && (supportedModes & 1) != 0 ? supportedModes : 1;
        if ((mask & (1 << draft.getSymbianScreenPreset())) == 0) draft.symbianScreenPreset = 0;
        if (mask != 1) {
            String[] all = menu.labels(R.array.symbian_screen_presets);
            String[] labels = new String[Integer.bitCount(mask)];
            int[] presets = new int[labels.length];
            int selected = 0, count = 0;
            for (int preset = 0; preset < 3; preset++) if ((mask & (1 << preset)) != 0) {
                presets[count] = preset; labels[count] = all[preset];
                if (preset == draft.getSymbianScreenPreset()) selected = count;
                count++;
            }
            menu.choice(menu.text(R.string.symbian_screen_title), labels,
                    selected, i -> draft.symbianScreenPreset = presets[i]);
            menu.message(menu.text(R.string.symbian_screen_hint));
        } else {
            menu.message(menu.text(supportedModes == -1 ? R.string.symbian_screen_pending : R.string.symbian_screen_legacy));
        }
        frameRateChoice(menu, draft, false);
        speedChoice(menu, draft);
        menu.choice(menu.text(R.string.game_picture_size), menu.labels(R.array.game_native_picture_sizes), clamp(draft.screenScaleType, 3),
                i -> draft.screenScaleType = i);
        menu.choice(menu.text(R.string.game_rotation), menu.labels(R.array.game_rotations),
                Math.floorMod(draft.screenRotation / 90, 4), i -> draft.screenRotation = i * 90);
        if (!BuildConfig.HANDHELD_MODE) menu.choice(menu.text(R.string.game_orientation), menu.labels(R.array.game_orientations),
                Math.max(0, clamp(draft.orientation, 4) - 1), i -> draft.orientation = i + 1);
        screenEffectChoice(menu, draft);
        footer();
    }

    static void crankStickChoice(GameMenuDialog menu, ProfileModel draft) {
        if (draft.platformControls == ru.playsoftware.j2meloader.input.PlatformControls.forEngine("playdate"))
            menu.choice(menu.text(R.string.edit_crank), new String[]{menu.text(R.string.controls_right_stick), menu.text(R.string.controls_left_stick), menu.text(R.string.edit_buttons_only)},
                    clamp(draft.playdateCrankStick, 3), i -> draft.playdateCrankStick = i);
    }

    static void toolbarChoice(GameMenuDialog menu, ProfileModel draft) {
        int placement = draft.compactGameBar ? (draft.dockGameBar ? 2 : 1) : 0;
        menu.choice(menu.text(R.string.compact_game_bar), menu.labels(R.array.compact_game_bar_modes), placement, index -> {
            draft.compactGameBar = index != 0;
            draft.dockGameBar = index == 2;
        });
    }

    public boolean hasOrientation() { return !BuildConfig.HANDHELD_MODE; }

    public boolean hasCrank() {
        return draft.platformControls == ru.playsoftware.j2meloader.input.PlatformControls.forEngine("playdate");
    }

    public void quickDevice(Runnable back) {
        menu.page(menu.text(hasCrank() ? R.string.edit_crank : R.string.game_orientation));
        if (hasCrank()) crankStickChoice(menu, draft);
        if (hasOrientation()) menu.choice(menu.text(R.string.game_orientation), menu.labels(R.array.game_orientations),
                Math.max(0, clamp(draft.orientation, 4) - 1), i -> draft.orientation = i + 1);
        trialAction();
        menu.setBackAction(() -> menu.leaveGameSettings(back));
    }

    public boolean canEditLayout() {
        return !BuildConfig.HANDHELD_MODE && (!javaGame || draft.touchLayout != TouchDeck.LEGACY || legacyActive);
    }

    public void quickMapping() {
        menu.bindGame(edits);
        menu.editPhysicalMapping(draft, menu::dismiss);
    }

    public boolean hasZones() { return host.touchZonesAvailable(); }

    public void quickZones() {
        menu.bindGame(edits);
        menu.editZones(draft, host.touchZoneFrame(), menu::dismiss);
    }

    public void quickLayout() {
        menu.bindGame(edits);
        editLayout(menu::dismiss);
    }

    private void editLayout(Runnable done) {
        if (draft.usesSharedKeypad() && (draft.platformControls == null || draft.platformControls.phoneKeypad())) {
            menu.editKeypad(draft, done);
        } else if (javaGame && draft.touchLayout == TouchDeck.LEGACY) {
            host.legacyControls();
        } else {
            android.graphics.Bitmap frame = live && menu.modern() ? host.touchZoneFrame() : null;
            menu.editTouchLayout(draft, done, false, frame);
        }
    }

    private void layoutChoice() {
        int layout = draft.touchLayout == null ? 0 : draft.touchLayout;
        String[] layouts = javaGame ? menu.labels(R.array.game_touch_layouts) : ru.playsoftware.j2meloader.input.PlatformControls.layoutNames(draft, menu.getContext());
        boolean phone = draft.platformControls == null || draft.platformControls.phoneKeypad();
        int sharedIndex = layouts.length;
        if (phone) {
            layouts = java.util.Arrays.copyOf(layouts, sharedIndex + 1);
            layouts[sharedIndex] = menu.text(R.string.edit_legacy);
        }
        menu.choice(menu.text(R.string.game_touch_layout), layouts, phone && draft.usesSharedKeypad() ? sharedIndex : javaGame && draft.platformControls == null ? layout : ru.playsoftware.j2meloader.input.PlatformControls.layoutChoice(draft), i -> {
            if (phone && i == sharedIndex) ru.playsoftware.j2meloader.input.LegacyKeypadEditor.select(draft);
            else if (javaGame && draft.platformControls == null) draft.touchLayout = i;
            else ru.playsoftware.j2meloader.input.PlatformControls.selectLayout(draft, i);
            controls();
        });
    }

    private void feedback() {
        menu.toggle(menu.text(R.string.game_feedback), draft.vkFeedback, value -> {
            boolean standalone = !edits.dirty(GameEdits.Scope.PAGE, draft);
            draft.vkFeedback = value;
            if (standalone && !edits.save(GameEdits.Scope.FEEDBACK, draft))
                android.widget.Toast.makeText(menu.getContext(), R.string.game_save_settings_failed,
                        android.widget.Toast.LENGTH_LONG).show();
        });
    }

    public void controls() {
        menu.page(menu.text(R.string.game_controls));
        if (menu.modern()) {
            if (!BuildConfig.HANDHELD_MODE) layoutChoice();
            if (canEditLayout()) menu.action(menu.text(R.string.game_touch_editor), R.drawable.ic_baseline_tune_24,
                    () -> editLayout(this::controls));
        } else {
            profileAction(this::controls);
            profileAction(this::controls, SharedProfiles.PHYSICAL);
        }
        menu.choice(menu.text(R.string.game_control_mode), menu.labels(R.array.game_control_modes), clamp(draft.controlMode, 3),
                i -> draft.controlMode = i);
        menu.choice(menu.text(R.string.game_touch_visibility), menu.labels(R.array.game_touch_visibility_modes), draft.getTouchVisibility(),
                i -> draft.touchVisibility = i);
        mappingActions();
        if (menu.modern()) {
            if (!BuildConfig.HANDHELD_MODE) {
                feedback();
                if (draft.touchLayout == TouchDeck.PHONE || draft.touchLayout == TouchDeck.SPLIT)
                    menu.choice(menu.text(R.string.game_keypad_placement), menu.labels(R.array.game_keypad_placements),
                            draft.touchKeypadOverlay ? 1 : 0, i -> draft.touchKeypadOverlay = i == 1);
                menu.action(menu.text(R.string.setup_buttons), R.drawable.ic_action_keyboard, this::touchAppearance);
                if (java.util.Objects.equals(draft.touchLayout, TouchDeck.GAMEPAD)) stickChoices(menu, draft, this::controls);
            }
            menu.action(menu.text(R.string.game_advanced), R.drawable.ic_baseline_tune_24, this::controlOptions);
            controlsFooter();
        } else {
            controlOptions();
            touchAppearance();
        }
    }

    private void controlOptions() {
        advancedControls = true;
        if (menu.modern()) menu.page(menu.text(R.string.game_advanced));
        if (!BuildConfig.HANDHELD_MODE && (javaGame || host.supportsCompactBar()))
            toolbarChoice(menu, draft);
        if (javaGame && BuildConfig.ASHA_PROBE)
            menu.toggle(menu.text(R.string.game_nokia_gesture_keys), draft.nokiaGestureKeys, value -> draft.nokiaGestureKeys = value);
        menu.action(menu.text(R.string.game_fast_forward), android.R.drawable.ic_media_ff, () -> fastForward(this::controlOptionsBack, true));
        if (!BuildConfig.HANDHELD_MODE) {
            if (javaGame) menu.action(menu.getContext().getString(R.string.game_shortcut_appearance), R.drawable.ic_baseline_tune_24,
                    () -> gameShortcuts(this::controlOptionsBack, true));
        }
        if (menu.modern()) {
            trialAction();
            menu.setBackAction(this::controls);
        }
    }

    private void controlOptionsBack() {
        if (menu.modern()) controlOptions(); else controls();
    }

    private void touchAppearance() {
        if (menu.modern()) menu.page(menu.text(R.string.setup_buttons));
        if (!BuildConfig.HANDHELD_MODE) {
            int layout = draft.touchLayout == null ? 0 : draft.touchLayout;
            boolean phone = draft.platformControls == null || draft.platformControls.phoneKeypad();
            if (!menu.modern()) {
                layoutChoice();
                feedback();
            }
            if (!menu.modern() && layout == TouchDeck.GAMEPAD) stickChoices(menu, draft, this::controls);
            if (!menu.modern() && (layout == 0 || layout == TouchDeck.SPLIT)) menu.choice(menu.text(R.string.game_keypad_placement), menu.labels(R.array.game_keypad_placements),
                    draft.touchKeypadOverlay ? 1 : 0, i -> { draft.touchKeypadOverlay = i == 1; touchAppearanceBack(); });
            if (layout == TouchDeck.SPLIT)
                menu.toggle(menu.text(R.string.split_dpad_left), draft.splitDpadLeft, enabled -> draft.splitDpadLeft = enabled);
            if (draft.usesSharedKeypad() && phone) {
                if (!menu.modern()) menu.action(menu.text(R.string.game_legacy_editor), R.drawable.ic_action_keyboard, () ->
                        menu.editKeypad(draft, this::controls));
                if (!javaGame) menu.message(menu.text(R.string.edit_legacy_help));
                appearanceFooter(); return;
            }
            if (draft.usesSharedKeypad()) menu.message(menu.text(R.string.edit_own_keys));
            if (layout == 2 && javaGame) {
                if (!menu.modern() && (!live || legacyActive)) menu.action(menu.text(R.string.game_legacy_editor), R.drawable.ic_action_keyboard, host::legacyControls);
                appearanceFooter(); return;
            }
            if (!menu.modern()) menu.action(menu.text(R.string.game_touch_editor), R.drawable.ic_action_keyboard, () ->
                    menu.editTouchLayout(draft, this::controls));
            menu.choice(menu.text(R.string.game_button_theme), menu.labels(R.array.game_button_themes), clamp(draft.touchTheme, 3), i -> draft.touchTheme = i);
            menu.choice(menu.text(R.string.game_button_size), menu.labels(R.array.game_button_sizes), clamp(draft.touchSize, 3), i -> draft.touchSize = i);
            menu.percentage(menu.getContext().getString(R.string.touch_button_opacity), Math.max(20, Math.min(100, draft.touchOpacity)), 20,
                    v -> draft.touchOpacity = v);
            contrastOpacityNotice();
            menu.choice(menu.text(R.string.game_portrait_position), menu.labels(R.array.game_touch_positions), draft.touchPortraitReach > 0 ? 1 : 0,
                    i -> draft.touchPortraitReach = i);
            menu.choice(menu.text(R.string.game_landscape_position), menu.labels(R.array.game_touch_positions), draft.touchLandscapeReach > 0 ? 1 : 0,
                    i -> draft.touchLandscapeReach = i);
        }
        appearanceFooter();
    }

    private void touchAppearanceBack() {
        if (menu.modern()) touchAppearance(); else controls();
    }

    private void appearanceFooter() {
        if (!menu.modern()) { controlsFooter(); return; }
        if (canEditLayout()) menu.action(menu.text(R.string.game_touch_editor), R.drawable.ic_baseline_tune_24,
                () -> editLayout(this::touchAppearance));
        trialAction();
        menu.setBackAction(this::controls);
    }

    private void mappingActions() {
        menu.action(menu.text(R.string.game_controller_mapping), R.drawable.ic_action_keyboard, () -> menu.editPhysicalMapping(draft, this::controls));
        crankStickChoice(menu, draft);
        if (host.touchZonesAvailable()) menu.action(menu.text(R.string.controller_touch_zones), R.drawable.ic_baseline_tune_24,
                () -> menu.editZones(draft, host.touchZoneFrame(), this::controls));
    }

    public void profileAction(Runnable back) {
        profileAction(back, SharedProfiles.CONTROLS);
    }
    private void profileAction(Runnable back, SharedProfiles.Store store) {
        menu.action(menu.text(SharedProfileDialog.titleFor(store)), R.drawable.ic_baseline_tune_24, () ->
                SharedProfileDialog.show(menu.getContext(), draft, back, store,
                        store.physical ? () -> menu.editPhysicalMapping(draft, back)
                                : !store.graphics && canEditLayout() ? () -> editLayout(back) : back));
    }

    public void gameShortcuts(Runnable back) { gameShortcuts(back, false); }
    private void gameShortcuts(Runnable back, boolean nested) {
        menu.page(menu.getContext().getString(R.string.game_shortcut_appearance));
        menu.toggle(menu.getContext().getString(R.string.game_handle_visible), draft.gameHandleVisible, value -> {
            draft.gameHandleVisible = value; gameShortcuts(back, nested);
        });
        if (!draft.gameHandleVisible) menu.message(menu.getContext().getString(R.string.game_handle_back_hint));
        menu.action(menu.getContext().getString(R.string.game_handle_move), R.drawable.ic_baseline_tune_24, () ->
                menu.editGameHandle(draft, () -> gameShortcuts(back, nested)));
        menu.percentage(menu.getContext().getString(R.string.game_shortcut_opacity), Math.max(20, Math.min(100, draft.gameShortcutOpacity)), 20,
                value -> draft.gameShortcutOpacity = value);
        contrastOpacityNotice();
        trialAction(); menu.setBackAction(nested ? back : () -> menu.leaveGameSettings(back));
    }

    private void contrastOpacityNotice() {
        if ("contrast".equals(AppPalette.selected(menu.getContext())))
            menu.message(menu.getContext().getString(R.string.touch_contrast_opacity));
    }

    public void enhancements() {
        menu.page(menu.text(R.string.game_enhancements_experimental));
        boolean gpu = enhancementGpuAvailable();
        String[] presets = menu.labels(gpu ? R.array.game_image_presets : R.array.game_software_image_presets);
        menu.choice(menu.text(R.string.game_image_preset), presets, ImagePresets.selected(draft, gpu), i -> {
            if (i == presets.length - 1) { draft.retroShader = 0; enhancementTuning(); return; }
            int oldShader = draft.getRetroShader();
            ImagePresets.apply(draft, i, gpu);
            if (oldShader != draft.getRetroShader()) enhancements();
        });
        if (gpu && draft.getRetroShader() == 0) {
            menu.toggle(menu.text(R.string.game_interpolation), draft.frameInterpolation, v -> draft.frameInterpolation = v);
        }
        if (draft.getRetroShader() == 0) menu.action(menu.text(R.string.game_fine_tuning), R.drawable.ic_baseline_tune_24, this::enhancementTuning);
        if (!javaGame && host.mophunTuning()) {
            menu.choice(menu.text(R.string.game_capture_image), menu.labels(R.array.game_capture_modes),
                    draft.mophunCaptureEnhanced ? 0 : 1, i -> draft.mophunCaptureEnhanced = i == 0);
            int[] budgets = {100, 150, 200, 300};
            int selected = 0;
            for (int i=0;i<budgets.length;i++) if (budgets[i]==draft.mophunCpuBudget) selected=i;
            menu.choice(menu.text(R.string.game_cpu_budget), menu.labels(R.array.game_cpu_budgets),
                    selected, i -> draft.mophunCpuBudget=budgets[i]);
        }
        trialAction(); menu.setBackAction(this::display);
    }

    private boolean enhancementGpuAvailable() {
        return !javaGame || (draft.graphicsMode == 1 && draft.shader == null);
    }

    private void enhancementTuning() {
        menu.page(menu.text(R.string.game_image_fine_tuning));
        menu.toggle(menu.text(R.string.game_smoothing), draft.screenFilter, value -> draft.screenFilter = value);
        if (enhancementGpuAvailable()) {
            menu.toggle(menu.text(R.string.game_fsr), draft.fsrUpscaling, v -> draft.fsrUpscaling = v);
            menu.percentage(menu.text(R.string.game_sharpness), Math.max(0, Math.min(100, draft.fsrSharpness)), 0, v -> draft.fsrSharpness = v);
        } else {
            menu.message(menu.text(R.string.game_gpu_required));
        }
        trialAction(); menu.setBackAction(this::enhancements);
    }

    /** Embed controls without exposing another engine's display options. */
    public void controls(Runnable back) { controlsBack = back; controls(); }
    private void controlsFooter() {
        if (menu.modern()) {
            profileAction(this::controls);
            profileAction(this::controls, SharedProfiles.PHYSICAL);
        }
        footer();
        if (controlsBack != null) menu.setBackAction(() -> menu.leaveGameSettings(controlsBack));
    }

    public void advanced() {
        advancedControls = false;
        menu.page(menu.text(R.string.game_advanced));
        if (javaGame) resolutionChoice(this::advanced);
        if (!live) menu.action(menu.text(R.string.game_compatibility_settings), R.drawable.ic_baseline_tune_24, () -> menu.leaveGameSettings(host::advanced));
        footer();
    }

    public void screenPresets(Runnable back) {
        menu.page(menu.text(R.string.game_screen_presets));
        resolutionChoice(() -> screenPresets(back));
        trialAction();
        menu.setBackAction(() -> menu.leaveGameSettings(back));
    }

    public static String frameRateLabel(android.content.Context context, int fps) {
        return fps <= 0 ? context.getString(R.string.game_fps_unlimited) : context.getString(R.string.game_fps_value, fps);
    }

    public static void screenEffectChoice(GameMenuDialog menu, ProfileModel draft) {
        menu.choice(menu.text(R.string.game_screen_effect), menu.labels(R.array.game_lcd_effects),
                ru.playsoftware.j2meloader.ui.LcdEffect.mode(draft.screenEffect), i -> draft.screenEffect = i);
        menu.percentage(menu.text(R.string.game_effect_intensity), ru.playsoftware.j2meloader.ui.LcdEffect.intensity(draft.screenEffectIntensity),
                0, i -> draft.screenEffectIntensity = i);
        menu.choice(menu.text(R.string.game_screenshot_image), menu.labels(R.array.game_screenshot_modes),
                draft.screenshotWithEffect ? 1 : 0, i -> draft.screenshotWithEffect = i == 1);
    }

    public void speed(Runnable back) {
        menu.page(menu.text(R.string.game_speed));
        if (speedAvailable()) { speedChoice(menu, draft); trialAction(); }
        else menu.message(menu.text(R.string.game_speed_needs_jar));
        menu.setBackAction(() -> menu.leaveGameSettings(back));
    }

    public boolean speedAvailable() { return !live || !javaGame || javax.microedition.shell.GuestTime.available(); }

    public void fastForward(Runnable back) { fastForward(back, false); }
    private void fastForward(Runnable back, boolean nested) {
        menu.page(menu.text(R.string.game_fast_forward));
        if (speedAvailable()) {
            int[] rates = {150, 200, 300, 400};
            int selected = 1;
            for (int i = 0; i < rates.length; i++) if (rates[i] == draft.fastForwardSpeed) selected = i;
            menu.choice(menu.text(R.string.game_target_speed), menu.labels(R.array.game_forward_rates),
                    selected, i -> draft.fastForwardSpeed = rates[i]);
            int[] keys = ru.playsoftware.j2meloader.input.FastForwardControl.BUTTONS;
            int binding = 0;
            for (int i = 0; i < keys.length; i++) if (keys[i] == draft.fastForwardButton) binding = i;
            menu.choice(menu.text(R.string.game_controller_button), menu.labels(R.array.game_forward_buttons),
                    binding, i -> draft.fastForwardButton = keys[i]);
            menu.choice(menu.text(R.string.game_controller_mode), menu.labels(R.array.game_forward_modes), draft.fastForwardToggle ? 1 : 0,
                    i -> draft.fastForwardToggle = i == 1);
            menu.toggle(menu.text(R.string.game_screen_shortcut), draft.fastForwardOnScreen, v -> draft.fastForwardOnScreen = v);
            trialAction();
        } else menu.message(menu.text(R.string.game_speed_needs_jar));
        menu.setBackAction(nested ? back : () -> menu.leaveGameSettings(back));
    }

    public static void speedChoice(GameMenuDialog menu, ProfileModel draft) {
        java.util.ArrayList<Integer> values = new java.util.ArrayList<>();
        java.util.Collections.addAll(values, 50, 75, 100, 125, 150, 200);
        int current = draft.getEmulationSpeed();
        if (!values.contains(current)) { values.add(current); java.util.Collections.sort(values); }
        String[] labels = new String[values.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = menu.text(values.get(i) == 100
                ? R.string.game_speed_normal : R.string.game_percent_value, values.get(i));
        menu.choice(menu.text(R.string.game_speed), labels, values.indexOf(current), i -> draft.emulationSpeed = values.get(i));
    }

    public void frameRate(Runnable back) {
        menu.page(menu.text(R.string.game_fps_limit));
        frameRateChoice();
        trialAction();
        menu.setBackAction(() -> menu.leaveGameSettings(back));
    }

    private void frameRateChoice() {
        frameRateChoice(menu, draft, javaGame);
    }

    public static void frameRateChoice(GameMenuDialog menu, ProfileModel draft, boolean javaGame) {
        java.util.ArrayList<Integer> values = new java.util.ArrayList<>();
        java.util.Collections.addAll(values, 0, 15, 20, 25, 30, 50, 60);
        menu.toggle(menu.text(R.string.PREF_SHOW_FPS), draft.showFps, value -> draft.showFps = value);
        int current = javaGame ? Math.max(0, draft.fpsLimit) : draft.getNativeFpsLimit();
        if (!values.contains(current)) values.add(current);
        String[] labels = new String[values.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = frameRateLabel(menu.getContext(), values.get(i));
        menu.choice(menu.text(R.string.game_fps_limit), labels, values.indexOf(current), i -> {
            if (javaGame) draft.fpsLimit = values.get(i);
            else draft.nativeFpsLimit = values.get(i);
        });
    }

    public void phonePresets(Runnable back, java.util.function.Consumer<ProfileModel> restart) {
        menu.page(menu.text(R.string.game_phone_profile));
        ProfileModel original = ProfilesManager.copy(draft);
        java.util.ArrayList<String> names = new java.util.ArrayList<>();
        String automatic = GamePresets.automaticPhone(draft);
        names.add(menu.text(R.string.game_current_settings));
        names.add(menu.text(R.string.game_auto_value, automatic));
        String[] phoneIds = GamePresets.phoneNames();
        java.util.Collections.addAll(names, phoneIds);
        // Opening this page must not replace a custom or imported property set.
        menu.choice(menu.text(R.string.game_profile), names.toArray(new String[0]), 0, i -> {
            if (i == 0) {
                draft.systemProperties = original.systemProperties;
                draft.compatibilityProfile = original.compatibilityProfile;
                return;
            }
            GamePresets.phone(draft, i == 1 ? automatic : phoneIds[i - 2]);
        });
        menu.message(menu.text(R.string.game_phone_restart_warning));
        menu.action(menu.text(R.string.game_restart_try), android.R.drawable.ic_media_play, () -> restart.accept(draft));
        menu.setBackAction(() -> menu.leaveGameSettings(back));
    }

    private void resolutionChoice(Runnable back) {
        menu.action(menu.text(R.string.game_phone_resolution) + " · " + JavaScreen.size(draft.screenWidth, draft.screenHeight),
                R.drawable.ic_quick_size, () -> JavaScreen.pick(menu.getContext(), draft, draft.screenWidth, draft.screenHeight,
                        (w, h) -> {
                            draft.screenWidth = w;
                            draft.screenHeight = h;
                            back.run();
                            return true;
                        }));
    }

    private void footer() {
        if (edits.hasPrevious()) {
            menu.action(menu.text(R.string.edit_undo_last), R.drawable.ic_restore, () ->
                    menu.leaveGameSettings(() -> {
                        edits.discard();
                        ru.playsoftware.j2meloader.ui.MenuPrompt.confirm(menu.getContext(),
                                menu.text(R.string.edit_undo_last), menu.text(R.string.edit_here), () -> {
                                    if (edits.undoLast()) home();
                                    else menu.message(menu.text(R.string.game_save_settings_failed));
                                });
                    }));
        }
        trialAction();
        menu.setBackAction(() -> menu.leaveGameSettings(() -> {
            edits.discard();
            home();
        }));
    }
    private boolean advancedControls;
    private static final int[] RESTORABLE = {
            R.string.game_display, R.string.game_controls, R.string.setup_buttons, R.string.game_advanced,
            R.string.game_fast_forward, R.string.game_shortcut_appearance, R.string.game_enhancements_experimental,
            R.string.game_image_fine_tuning
    };

    public android.os.Bundle snapshot() {
        if (!menu.isShowing()) return null;
        for (int page : RESTORABLE) {
            if (!menu.text(page).equals(menu.currentPage())) continue;
            android.os.Bundle state = menu.savePageState();
            state.putInt("page", page);
            state.putBoolean("advancedControls", advancedControls);
            state.putString("pending", edits.snapshot());
            return state;
        }
        return null;
    }

    public void restore(android.os.Bundle state, Runnable openDisplay) {
        int page = state.getInt("page");
        edits.restore(state.getString("pending"));
        menu.restorePosition(state, menu.text(page));
        Runnable open = this::controls;
        if (page == R.string.game_display) open = openDisplay;
        else if (page == R.string.setup_buttons) open = this::touchAppearance;
        else if (page == R.string.game_advanced) open = state.getBoolean("advancedControls") ? this::controlOptionsBack : this::advanced;
        else if (page == R.string.game_fast_forward) open = () -> fastForward(this::controlOptionsBack, true);
        else if (page == R.string.game_shortcut_appearance) open = () -> gameShortcuts(this::controlOptionsBack, true);
        else if (page == R.string.game_enhancements_experimental) open = this::enhancements;
        else if (page == R.string.game_image_fine_tuning) open = this::enhancementTuning;
        open.run();
        menu.restoreGameEditor(state.getBundle("editor"), draft, open);
    }

    public ProfileModel draft() { return draft; }
    private void trialAction() {
        menu.saveActions(edits, menu.text(live ? R.string.game_try_changes : R.string.game_try_in_game),
                () -> host.preview(draft), () -> {
                    if (controlsBack != null) controlsBack.run(); else home();
                });
    }
    private static int clamp(int value, int length) { return Math.max(0, Math.min(length - 1, value)); }
}
