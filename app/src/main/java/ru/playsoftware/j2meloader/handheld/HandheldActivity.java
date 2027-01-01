/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.handheld;

import javax.microedition.lcdui.overlay.FpsCounter;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.SparseIntArray;
import android.view.*;
import android.widget.*;
import java.io.*;
import javax.microedition.lcdui.keyboard.KeyMapper;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.mophun.MophunGpuView;
import ru.playsoftware.j2meloader.ui.*;
import ru.playsoftware.j2meloader.util.AppearanceContext;

public abstract class HandheldActivity extends Activity {
    private FpsCounter fpsHud;
    private static HandheldActivity activeSession;
    private boolean started, resumed, failed, restarting;
    private Boolean corePaused;
    private ProfileModel profile;
    private FrameLayout root;
    private HandheldScreen screen;
    private ControllerInput physical;
    private SparseIntArray mappings;
    private DeviceControls devices;
    private GameMenuDialog menu;
    private SettingsPreviewBar preview;
    private FastForwardControl fast;
    private GameChrome chrome;


    protected abstract ControllerInput.Sink keys();
    protected boolean supportsFastForward() { return true; }
    protected abstract void setSpeed(int percent);
    protected abstract void pauseCore(boolean paused);
    protected abstract void stopCore();
    protected void more(GameMenuDialog dialog) {}
    protected boolean autoSavesOnExit() { return false; }
    protected boolean canSaveOnExit() { return false; }
    protected void saveAndExit() { finish(); }
    protected abstract boolean frame(int[] pixels);
    protected HandheldWebDisplay webFrameSource() { return null; }
    protected void setMovieRate(String rate) { if (fpsHud != null) fpsHud.setMovieRate(rate); }
    protected long presentedFrames() { return screen.presentationSerial(); }
    protected int artworkWarmupFrames() { return 240; }
    protected boolean artworkReady() { return true; }
    protected void configureProfile(ProfileModel profile) {}
    protected void usePlatformControls(String engine) { ru.playsoftware.j2meloader.config.SharedProfiles.bindControls(profile, PlatformControls.forEngine(engine)); }
    protected int framebufferGeometry() { return 0; } // Packed dimensions for cores that switch LCD modes.
    protected int nativeDisplayRotation() { return 0; }
    protected abstract int width();
    protected int displayWidth() { return width(); }
    protected abstract int height();
    protected abstract boolean exited();
    protected View guestSurface() { return null; }
    protected View sessionLayout(FrameLayout game) { return game; }
    protected boolean hasDevicePanel() { return false; }
    protected void refreshTouchControls() { screen.layoutControls(devices.connected()); }
    protected boolean directTouchFirst() { return false; }
    protected boolean multiTouch() { return false; }
    protected boolean useTouchHistory() { return false; }
    protected void guestTouch(int id, int action, float x, float y) {}
    protected boolean usesStylus() { return false; }
    protected void stylus(float x, float y, boolean down) {}
    protected TouchDeck.Dial crankDial() { return null; }
    final VirtualAxes axes = new VirtualAxes(this::guestAxes);
    protected void guestAxes(float lx, float ly, float rx, float ry) {}
    protected final void physicalAxes(float lx, float ly, float rx, float ry) { axes.physical(lx, ly, rx, ry); }
    protected void resetStick() {}
    protected void controllerMotion(ControllerInput input, MotionEvent event, ProfileModel settings) {
        ControllerMotion.update(input, event);
    }
    protected void guestHover(float x, float y) {}
    protected void gameTap(float x,float y) {}
    protected String error() { return null; }

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(AppearanceContext.wrap(base)); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        AppPalette.apply(this);
        getWindow().getDecorView().setSystemUiVisibility(5894);
    }
    protected void prepareSession(File config) throws IOException {
        profile = ProfilesManager.loadGameConfig(config);
        if (activeSession != null && activeSession != this) {
            HandheldActivity previous = activeSession;
            previous.closeSession();
            previous.finish();
        }
        usePlatformControls(config.getName().split("-", 2)[0]);
        configureProfile(profile);
        // Older builds left unused drafts on disk. Only an explicit trial can consume one.
        if (getIntent().getBooleanExtra("settings_trial", false)) {
            getIntent().removeExtra("settings_trial");
            SettingsTrial.claim(profile);
        }
        // Native runners can report readiness after another launch in this process.
        activeSession = this;
    }
    protected void sessionStarted(String title) {
        if (screen != null) return;
        if (activeSession != this || failed || restarting || isFinishing() || isDestroyed()) {
            stopCore();
            return;
        }
        started = true;
        setTitle(title);
        setup();
    }
    private void setup() {
        ControllerInput.Sink guest = keys();
        ControllerInput.Sink keys = new ControllerInput.Sink() {
            private final SparseIntArray counts = new SparseIntArray();
            public void press(int code) {
                int count = counts.get(code);
                counts.put(code, count + 1);
                if (count == 0) guest.press(code);
            }
            public void release(int code) {
                int count = counts.get(code);
                if (count > 1) counts.put(code, count - 1);
                else if (count == 1) { counts.delete(code); guest.release(code); }
            }
            public void repeat(int code) { guest.repeat(code); }
        };
        physical = new ControllerInput(code -> mappings.get(code, 0), keys);
        root = new FrameLayout(this);
        screen = new HandheldScreen(this, profile, keys);
        if (usesStylus() || multiTouch())
            physical.touchZones(new ControllerZones(() -> profile.controllerTouchZones, screen));
        View surface = guestSurface();
        if (surface != null) root.addView(surface, new FrameLayout.LayoutParams(width(), height()));
        // Keep focus on gameplay when Android leaves touch mode. Otherwise the
        // first direction can be consumed to focus the floating menu button.
        screen.setFocusableInTouchMode(true);
        screen.setDefaultFocusHighlightEnabled(false);
        root.addView(screen);
        screen.requestFocus();
        ImageButton button = new ImageButton(this);
        button.setId(R.id.game_menu_button);
        button.setImageResource(R.drawable.ic_baseline_tune_24);
        button.setContentDescription(getString(R.string.game_menu_title));
        button.setBackgroundResource(R.drawable.bg_quick_setting_button);
        button.setOnClickListener(v -> openMenu());
        int size = Math.round(48 * getResources().getDisplayMetrics().density);
        root.addView(button, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.END));
        fast = new FastForwardControl(root, profile, this::supportsFastForward, this::setSpeed, fps -> screen.fps = fps, false);
        physical.shortcut(fast::binding, fast::button);
        fpsHud = new FpsCounter(root, this::presentedFrames);
        chrome = new GameChrome(root, profile);
        fast.changed(chrome::render);
        preview = new SettingsPreviewBar(this, this::keep, this::undo);
        preview.attachTo(root);
        devices = new DeviceControls(this, this::releaseKeys, () -> screen.layoutControls(devices.connected()), this::openMenu);
        setContentView(GameArea.wrap(sessionLayout(root)));
        applySettings();
        if (ProfilesManager.isPreview(profile)) preview.test(profile, this::returnToEditor);
        syncPause();
    }

    private void applySettings() {
        releaseKeys();
        profile.ensureKeyMappingProfiles();
        SparseIntArray overrides = profile.getActiveKeyMappings();
        mappings = PlatformControls.resolveMappings(profile.platformControls, overrides);
        if (mappings.indexOfKey(KeyEvent.KEYCODE_DEL) < 0) mappings.put(KeyEvent.KEYCODE_DEL, javax.microedition.lcdui.Canvas.KEY_CLEAR);
        setRequestedOrientation(profile.orientation == 3 ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : profile.orientation == 2 ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        screen.layoutControls(devices.connected());
        fast.configure();
        setSpeed(profile.getEmulationSpeed());
        screen.fps = profile.getNativeFpsLimit();
        boolean enhanced = MophunGpuView.enabled(profile);
        if (enhanced && screen.gpu == null) {
            screen.gpu = new MophunGpuView(this, screen::invalidate, () -> {
                screen.invalidate();
                Toast.makeText(this, R.string.game_enhancements_unavailable, Toast.LENGTH_LONG).show();
            });
            if (guestSurface() != null) screen.gpu.setZOrderMediaOverlay(true);
            root.addView(screen.gpu, root.indexOfChild(screen), new FrameLayout.LayoutParams(-1, -1));
        }
        if (screen.gpu != null) {
            screen.gpu.active(enhanced && resumed);
            screen.gpu.setVisibility(enhanced ? View.VISIBLE : View.GONE);
        }
        // The in-game preview bar can undo a change without opening another window.
        updateFps();
        chrome.update(!screen.paused, false, false);
        screen.invalidate();
    }

    void openMenu() {
        if (!started || failed || restarting || menu != null || isFinishing()) return;
        menu = new GameMenuDialog(this, getTitle().toString());
        menu.useEdgePanel();
        menu.setOnDismissListener(d -> {
            menu = null;
            devices.resume();
            syncPause();
        });
        syncPause();
        menu.show();
        home();
    }
    private GameSettingsPages settings() {
        return new GameSettingsPages(menu, profile, true, false, new GameSettingsPages.Host() {
            public void saved() { applySettings(); }
            public void preview(ProfileModel draft) {
                ProfilesManager.beginPreview(profile);
                ProfilesManager.copyInto(draft, profile);
                applySettings();
                menu.dismiss();
                preview.stop();
                preview.test(profile, HandheldActivity.this::returnToEditor);
            }
            public void mapping(ProfileModel draft, Runnable back) { menu.editPhysicalMapping(draft, back); }
            public boolean touchZonesAvailable() { return usesStylus() || multiTouch(); }
            public android.graphics.Bitmap touchZoneFrame() { return screen.zoneFrame(); }
            public boolean mophunTuning() { return false; }
            public void advanced() { home(); }
            public void back() { home(); }
        });
    }
    private void home() {
        new GameMenuPages(menu, new GameMenuPages.Host() {
            public ru.playsoftware.j2meloader.config.GameSettingsPages settingsPage() { return HandheldActivity.this.settings(); }
            public void controls() { settings().controls(); }
            public void display() { new DisplayPanel(menu, profile, true, false,
                    HandheldActivity.this::applySettings, HandheldActivity.this::home, () -> settings().display()).show(); }
            public void more() { HandheldActivity.this.more(menu); }
            public void restart() { menu.dismiss(); recreate(); }
            public void exit() { finish(); }
            public boolean autoSavesOnExit() { return HandheldActivity.this.autoSavesOnExit(); }
            public boolean canSaveOnExit() { return HandheldActivity.this.canSaveOnExit(); }
            public void saveAndExit() { HandheldActivity.this.saveAndExit(); }
            public boolean hasPreview() { return ProfilesManager.isPreview(profile); }
            public void keep() { HandheldActivity.this.keep(); home(); }
            public void undo() { HandheldActivity.this.undo(); home(); }
        }, null, fast).home();
    }
    private void returnToEditor() {
        boolean controls = ru.playsoftware.j2meloader.config.GameEdits.testingControls(profile);
        ProfileModel pending = ProfilesManager.copy(profile);
        undo();
        openMenu();
        if (menu == null) return;
        GameSettingsPages pages = settings();
        ProfilesManager.copyInto(pending, pages.draft());
        if (controls) pages.controls(); else pages.display();
    }

    private void keep() {
        if (ProfilesManager.keepPreview(profile)) preview.stop();
        else Toast.makeText(this, R.string.game_save_settings_failed, Toast.LENGTH_LONG).show();
    }
    private void undo() {
        ProfilesManager.undoPreview(profile);
        applySettings();
        preview.stop();
    }

    protected void fail(String message) {
        if (isFinishing() || isDestroyed() || failed) return;
        failed = true;
        syncPause();
        android.util.Log.e("AbyssHandheld", message);
        new ru.playsoftware.j2meloader.ui.NativeMenuAlertBuilder(this).setMessage(message)
                .setPositiveButton("Close", (d, w) -> finish()).setOnCancelListener(d -> finish()).show();
    }
    private void releaseKeys() {
        if (profile != null && profile.platformControls != null && profile.platformControls.analogSticks() > 0 && started)
            physicalAxes(0, 0, 0, 0);
        resetStick();
        if (screen != null) screen.release();
        if (physical != null) physical.clear();
        if (fast != null) fast.stop();
    }
    private final ru.playsoftware.j2meloader.util.RecentSession recentSession = new ru.playsoftware.j2meloader.util.RecentSession();
    void positionFps(android.graphics.RectF picture, TouchDeck controls) {
        chrome.positionCounter(fpsHud, screen, picture, controls);
    }
    private void updateFps() {
        fpsHud.active(profile.showFps && !screen.paused, profile.frameInterpolation);
    }
    private void syncPause() {
        if (!started || screen == null || fpsHud == null) return;
        boolean leaving = activeSession != this || failed || restarting || !resumed || isFinishing();
        boolean paused = leaving || !hasWindowFocus() || menu != null;
        if (leaving) fast.cancel();
        // Some runners checkpoint on every pause command. Send the initial state
        // even for an already paused screen, then only actual transitions.
        if (corePaused == null || corePaused != paused) {
            corePaused = paused;
            if (paused) releaseKeys();
            screen.paused = paused;
            pauseCore(paused);
            recentSession.active(this, profile.dir == null ? null : profile.dir.getName(), !paused, screen::recentFrame);
        }
        updateFps();
        if (preview != null) { if (paused) preview.suspend(); else preview.resume(); }
        if (chrome != null) chrome.update(!paused, false, false);
        screen.invalidate();
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        syncPause();
    }
    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (started && screen != null) {
            releaseKeys();
            screen.requestLayout();
        }
    }
    @Override public void onResume() {
        super.onResume();
        resumed = true;
        if (started && screen != null && screen.gpu != null) screen.gpu.active(MophunGpuView.enabled(profile));
        syncPause();
    }
    @Override public void onPause() {
        resumed = false;
        if (menu != null) menu.cancelPreviewPage();
        syncPause();
        if (screen != null && screen.gpu != null) screen.gpu.active(false);
        super.onPause();
    }
    @Override public void finish() {
        super.finish();
        if (isFinishing()) syncPause();
    }
    @Override public void recreate() {
        // A queued dialog dismissal can arrive before the old activity pauses.
        restarting = true;
        syncPause();
        super.recreate();
    }
    private void closeSession() {
        if (activeSession != this) return;
        activeSession = null;
        if (!started) return;
        syncPause();
        if (menu != null) { menu.setOnDismissListener(null); menu.dismiss(); }
        if (preview != null) preview.stop();
        if (devices != null) devices.close();
        started = false;
        stopCore();
    }
    @Override public void onDestroy() {
        closeSession();
        super.onDestroy();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (screen == null || screen.paused) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_MENU) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) openMenu();
            return true;
        }
        if (physical.hasTouchButton(key) || mappings.get(key, 0) != 0 || key == fast.binding()) {
            boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
            if (down || event.getAction() == KeyEvent.ACTION_UP)
                physical.key(event.getDeviceId(), key, down, down && event.getRepeatCount() > 0);
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (screen != null && !screen.paused && event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            controllerMotion(physical, event, profile);
            return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }
}
