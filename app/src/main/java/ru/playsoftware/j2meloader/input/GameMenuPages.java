package ru.playsoftware.j2meloader.input;

import android.media.AudioManager;
import android.widget.LinearLayout;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.GameSettingsPages;

/** Shared navigation for Java, Mophun and Symbian; hosts retain engine lifecycle ownership. */
public final class GameMenuPages {
    public interface Host {
        void display();
        void controls();
        default GameSettingsPages settingsPage() { return null; }
        void more();
        void exit();
        default boolean autoSavesOnExit() { return false; }
        default boolean canSaveOnExit() { return false; }
        default void saveAndExit() { exit(); }
        void restart();
        boolean hasPreview();
        void keep();
        void undo();
        default void social() { }
        default boolean hasSocial() { return false; }
    }

    private final GameMenuDialog menu;
    private final Host host;
    private final Runnable screenshot;
    private final FastForwardControl fastForward;

    public GameMenuPages(GameMenuDialog menu, Host host, Runnable screenshot) {
        this(menu, host, screenshot, null);
    }
    public GameMenuPages(GameMenuDialog menu, Host host, Runnable screenshot, FastForwardControl fastForward) {
        this.menu = menu;
        this.host = host;
        this.screenshot = screenshot;
        this.fastForward = fastForward;
    }

    public void home() {
        menu.page(menu.text(R.string.game_menu_title));
        GameSettingsPages settings = menu.modern() ? host.settingsPage() : null;
        if (settings != null) {
            dock(settings);
            return;
        }
        menu.action(menu.text(R.string.game_resume), android.R.drawable.ic_media_play, menu::dismiss);
        menu.action(menu.text(R.string.game_display), R.drawable.ic_quick_size, host::display);
        menu.action(menu.text(R.string.game_controls), R.drawable.ic_action_keyboard, host::controls);
        if (host.hasSocial()) menu.action(menu.text(R.string.social_title), R.drawable.ic_library_messages_square, host::social);
        if (host.hasPreview()) {
            menu.action(menu.text(R.string.game_keep_changes), android.R.drawable.ic_menu_save, host::keep);
            menu.action(menu.text(R.string.game_undo_changes), android.R.drawable.ic_menu_revert, host::undo);
        }
        menu.action(menu.text(R.string.game_more), R.drawable.ic_library_ellipsis_vertical, this::more);
        menu.action(menu.text(R.string.game_exit), android.R.drawable.ic_menu_close_clear_cancel, this::confirmExit);
    }

    private void dock(GameSettingsPages settings) {
        menu.beginDock();
        if (host.hasPreview()) {
            menu.previewDecisions(host::keep, host::undo);
        }
        android.view.ViewGroup tiles = menu.dockTiles();
        menu.dockAction(tiles, R.string.game_display, R.drawable.ic_quick_size, host::display);
        menu.dockAction(tiles, R.string.game_controls, R.drawable.ic_modern_pad, host::controls);
        AudioManager audio = menu.getContext().getSystemService(AudioManager.class);
        if (audio != null && !audio.isVolumeFixed()) {
            menu.dockAction(tiles, R.string.pause_audio, R.drawable.ic_menu_audio,
                    () -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME,
                            AudioManager.FLAG_SHOW_UI)).setTooltipText(menu.text(R.string.pause_media));
        }
        if (settings.speedAvailable()) menu.dockAction(tiles, R.string.pause_speed,
                R.drawable.ic_pause_speed, () -> settings.speed(this::home));

        LinearLayout row;
        if (settings.canEditLayout() || settings.hasOrientation() || settings.hasCrank()) {
            row = menu.dockRow();
            if (settings.canEditLayout()) menu.dockAction(row, R.string.controls_layout,
                    R.drawable.ic_baseline_tune_24, settings::quickLayout);
            if (settings.hasCrank() || settings.hasOrientation()) menu.dockAction(row,
                    settings.hasCrank() ? R.string.pause_crank : R.string.game_orientation,
                    settings.hasCrank() ? R.drawable.ic_pause_crank : R.drawable.ic_quick_orientation, () -> settings.quickDevice(this::home));
        }
        row = menu.dockRow();
        menu.dockAction(row, R.string.pause_pad, R.drawable.ic_modern_pad, settings::quickMapping);
        if (settings.hasZones()) menu.dockAction(row, R.string.pause_zones,
                R.drawable.ic_pause_target, settings::quickZones);
        row = menu.dockRow();
        menu.dockAction(row, R.string.game_more, R.drawable.ic_library_ellipsis_vertical, this::more);
        menu.dockAction(row, R.string.game_exit, android.R.drawable.ic_menu_close_clear_cancel, this::confirmExit);
    }

    public void more() {
        menu.page(menu.text(R.string.game_more));
        if (menu.modern() && host.hasSocial()) menu.action(menu.text(R.string.social_title), R.drawable.ic_library_messages_square, host::social);
        if (fastForward != null) fastForward.menuAction(menu);
        if (screenshot != null) menu.action(menu.text(R.string.game_screenshot), R.drawable.ic_action_screenshot, () -> {
            menu.dismiss(); screenshot.run();
        });
        menu.action(menu.text(R.string.game_restart), android.R.drawable.ic_popup_sync, this::confirmRestart);
        host.more();
        menu.setBackAction(this::home);
    }

    public void confirmRestart() {
        menu.confirmationPage(menu.text(R.string.game_restart_question));
        menu.message(menu.text(host.hasPreview() ? R.string.game_restart_preview_warning : R.string.game_restart_warning));
        menu.action(menu.text(R.string.game_cancel), android.R.drawable.ic_media_previous, this::more);
        menu.action(menu.text(R.string.game_restart_confirm), android.R.drawable.ic_popup_sync, host::restart);
        menu.setBackAction(this::more);
    }

    public void confirmExit() {
        // Keep the same dialog alive so the engine stays paused until the user decides.
        menu.confirmationPage(menu.text(R.string.game_exit_question));
        if (!host.autoSavesOnExit()) menu.message(menu.text(R.string.game_exit_warning));
        menu.action(menu.text(R.string.game_resume), android.R.drawable.ic_media_play, menu::dismiss);
        if (host.canSaveOnExit()) menu.action(menu.text(R.string.game_save_and_exit), android.R.drawable.ic_menu_save, host::saveAndExit);
        menu.action(menu.text(host.autoSavesOnExit() ? R.string.game_save_and_exit : R.string.game_leave_without_saving), android.R.drawable.ic_menu_close_clear_cancel, host::exit);
        menu.setBackAction(this::home);
    }
}
