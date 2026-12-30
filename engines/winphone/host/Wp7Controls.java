// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseIntArray;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.Toast;
import androidx.appcompat.view.WindowCallbackWrapper;
import java.io.File;
import java.io.IOException;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.handheld.GuestTouchEvents;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.ui.AppPalette;

import static javax.microedition.lcdui.Canvas.KEY_FIRE;

public final class Wp7Controls implements Application.ActivityLifecycleCallbacks {
    static Activity active;
    private Session current;

    @Override public void onActivityCreated(Activity a, Bundle state) {
        active = a;
        if (!a.getClass().getName().endsWith("wp7.runtime.Player")) return;
        a.getWindow().getDecorView().post(() -> {
            String id = a.getIntent().getStringExtra("installed");
            if (a.isFinishing() || a.isDestroyed() || id == null || !id.matches("[a-f0-9]{64}")) return;
            try {
                current = new Session(a, id);
            } catch (IOException error) {
                settingsError(a, error);
            }
        });
    }
    private static void settingsError(Activity a, IOException error) {
        android.util.Log.e("AbyssXNA", "Cannot load game settings", error);
        Toast.makeText(a, R.string.library_settings_load_failed, Toast.LENGTH_LONG).show();
        a.finish();
    }
    @Override public void onActivityPaused(Activity a) {
        if (current != null && current.a == a) { current.pad.clear(); current.fps.active(false); }
    }
    @Override public void onActivityResumed(Activity a) {
        if (current == null || current.a != a) return;
        try {
            current.resume();
        } catch (IOException error) {
            settingsError(a, error);
        }
    }
    @Override public void onActivityDestroyed(Activity a) {
        if (active == a) active = null;
        if (current != null && current.a == a) {
            current.close();
            current = null;
            if (a.isFinishing()) android.os.Process.killProcess(android.os.Process.myPid());
        }
    }
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}

    private static SurfaceView findSurface(View view) {
        if (view instanceof SurfaceView) return (SurfaceView)view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i=0; i<group.getChildCount(); i++) {
                SurfaceView s = findSurface(group.getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }

    private static final class Session {
        final Activity a;
        final ProfileModel profile;
        final ControllerInput pad;
        final FpsCounter fps;
        final SurfaceView surface;
        final GuestTouchEvents contacts = new GuestTouchEvents();
        private SparseIntArray mappings;
        private final ImageButton menu;
        private GameMenuDialog dialog;

        Session(Activity activity, String id) throws IOException {
            a = activity;
            File config = new File(Config.getConfigsDir(), "wp7-" + id);
            profile = ProfilesManager.loadGameConfig(config);
            SharedProfiles.bindControls(profile, PlatformControls.forEngine("wp7"));
            FrameLayout root = a.findViewById(android.R.id.content);
            surface = findSurface(root);
            pad = new ControllerInput(this::touchMapping, new ControllerInput.Sink() {
                public void press(int key) { center(MotionEvent.ACTION_DOWN); }
                public void release(int key) { center(MotionEvent.ACTION_UP); }
                public void repeat(int key) {}
            });
            refreshMappings();
            if (surface != null) {
                pad.touchZones(new ControllerZones(() -> profile.controllerTouchZones, new ControllerZones.Surface() {
                    public int width() { return surface.getWidth(); }
                    public int height() { return surface.getHeight(); }
                    public int contacts() { return 8; }
                    public void pointer(int slot,int action,int x,int y) {
                        contacts.send(surface, slot, action, x, y);
                    }
                }));
            }
            fps = new FpsCounter(root, () -> Long.getLong("abyssme.wp7.frames", 0L));
            fps.active(profile.showFps);
            menu = new ImageButton(a);
            menu.setId(R.id.game_menu_button);
            menu.setImageResource(R.drawable.ic_baseline_tune_24);
            styleMenu();
            int size = Math.round(48 * a.getResources().getDisplayMetrics().density);
            root.addView(menu, new FrameLayout.LayoutParams(size,size,Gravity.TOP | Gravity.END));
            menu.setOnClickListener(v -> settings());
            a.getWindow().setCallback(new WindowCallbackWrapper(a.getWindow().getCallback()) {
                @Override public boolean dispatchKeyEvent(KeyEvent e) {
                    int key = e.getKeyCode();
                    if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_MENU) {
                        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) settings();
                        return true;
                    }
                    // An otherwise unused pair of directions can have a diagonal binding.
                    if (ControllerInput.direction(key) != 0 || pad.hasTouchButton(key) || touchMapping(key) != 0) {
                        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
                        if (down || e.getAction() == KeyEvent.ACTION_UP)
                            pad.key(e.getDeviceId(), key, down, down && e.getRepeatCount() > 0);
                        return true;
                    }
                    return super.dispatchKeyEvent(e);
                }
                @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                    // Sticks and analog triggers can map to Touch without any zones.
                    if (event.isFromSource(InputDevice.SOURCE_JOYSTICK)
                            && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                        ControllerMotion.update(pad, event);
                        return true;
                    }
                    return super.dispatchGenericMotionEvent(event);
                }
            });
        }
        private int touchMapping(int code) {
            // Only the WP7 Touch action maps to the screen center. Zones take priority.
            int key = mappings.get(code, 0);
            return key == KEY_FIRE || key == ControllerInput.UNBOUND ? key : 0;
        }
        private void refreshMappings() {
            pad.clear();
            mappings = PlatformControls.resolveMappings(profile.platformControls, profile.getActiveKeyMappings());
        }
        void resume() throws IOException {
            // The library can edit this game or its shared profile while Player is paused.
            ProfileModel saved = ProfilesManager.loadGameConfig(profile.dir);
            SharedProfiles.bindControls(saved, profile.platformControls);
            ProfilesManager.copyInto(saved, profile);
            refreshMappings();
            styleMenu();
            fps.active(profile.showFps);
        }
        private void styleMenu() {
            // Player uses a framework theme. Resolve the shortcut through the app palette.
            AppPalette.apply(a);
            Context palette = TouchAppearance.palette(a, profile);
            menu.setContentDescription(a.getString(R.string.game_menu_title));
            menu.setTooltipText(menu.getContentDescription());
            menu.setAlpha(TouchAppearance.opacity(a, profile.gameShortcutOpacity) / 100f);
            menu.setBackgroundTintList(null);
            menu.setBackground(palette.getDrawable(R.drawable.bg_touch_shortcut));
            menu.setImageTintList(ColorStateList.valueOf(AppPalette.color(palette, R.color.text_primary)));
        }
        void center(int action) {
            if (surface != null) contacts.send(surface, 32, action, surface.getWidth()/2f, surface.getHeight()/2f);
        }
        void save() {
            if (!ProfilesManager.saveConfig(profile))
                Toast.makeText(a, R.string.game_controls_save_failed, Toast.LENGTH_SHORT).show();
        }
        void settings() {
            if (dialog != null || a.isFinishing() || a.isDestroyed()) return;
            pad.clear();
            GameMenuDialog popup = new GameMenuDialog(a, "Windows Phone 7");
            dialog = popup;
            popup.useEdgePanel();
            popup.setOnDismissListener(d -> { if (dialog == popup) dialog = null; });
            popup.show();
            popup.page(popup.text(R.string.game_menu_title));
            popup.toggle(popup.text(R.string.PREF_SHOW_FPS), profile.showFps, enabled -> {
                profile.showFps = enabled;
                fps.active(enabled);
                save();
                popup.dismiss();
            });
            popup.action(popup.text(R.string.controller_touch_zones), R.drawable.ic_baseline_tune_24,
                    () -> editZones(popup));
            popup.action(popup.text(R.string.game_controller_mapping), R.drawable.ic_action_keyboard,
                    () -> popup.editPhysicalMapping(profile, () -> {
                        refreshMappings();
                        save();
                    }));
            popup.action(popup.text(R.string.system_back_library), android.R.drawable.ic_menu_close_clear_cancel, a::finish);
        }
        void editZones(GameMenuDialog popup) {
            if (surface == null || surface.getWidth() == 0 || surface.getHeight() == 0
                    || !surface.getHolder().getSurface().isValid()) return;
            Bitmap image = Bitmap.createBitmap(surface.getWidth(), surface.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(surface, image, result -> {
                if (dialog != popup || !popup.isShowing() || a.isFinishing() || a.isDestroyed()) return;
                popup.editZones(profile, result == PixelCopy.SUCCESS ? image : null, this::save);
            }, new Handler(Looper.getMainLooper()));
        }
        void close() {
            pad.clear();
            fps.active(false);
            if (dialog != null) dialog.dismiss();
        }
    }
}
