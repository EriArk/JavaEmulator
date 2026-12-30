// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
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
            current.pad.clear();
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
            ImageButton menu = new ImageButton(a);
            menu.setContentDescription(a.getString(R.string.game_menu_title));
            menu.setImageResource(R.drawable.ic_baseline_tune_24);
            menu.setBackgroundResource(R.drawable.bg_quick_setting_button);
            int size = Math.round(44 * a.getResources().getDisplayMetrics().density);
            root.addView(menu, new FrameLayout.LayoutParams(size,size,Gravity.TOP | Gravity.END));
            menu.setOnClickListener(v -> settings());
            a.getWindow().setCallback(new WindowCallbackWrapper(a.getWindow().getCallback()) {
                @Override public boolean dispatchKeyEvent(KeyEvent e) {
                    int key = e.getKeyCode();
                    if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_MENU) {
                        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) settings();
                        return true;
                    }
                    if (pad.hasTouchButton(key) || touchMapping(key) != 0) {
                        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
                        if (down || e.getAction() == KeyEvent.ACTION_UP)
                            pad.key(e.getDeviceId(), key, down, down && e.getRepeatCount() > 0);
                        return true;
                    }
                    return super.dispatchKeyEvent(e);
                }
                @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                    if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && profile.controllerTouchZones != null) {
                        ControllerMotion.update(pad,event);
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
            fps.active(profile.showFps);
        }
        void center(int action) {
            if (surface != null) contacts.send(surface, 32, action, surface.getWidth()/2f, surface.getHeight()/2f);
        }
        void save() {
            if (!ProfilesManager.saveConfig(profile)) Toast.makeText(a, "Could not save controls", Toast.LENGTH_SHORT).show();
        }
        void settings() {
            pad.clear();
            String[] actions = {profile.showFps ? "Hide FPS" : "Show FPS", a.getString(R.string.controller_touch_zones),
                    "Physical button mapping", "Return to library"};
            new AlertDialog.Builder(a).setTitle(R.string.game_menu_title).setItems(actions, (d,i) -> {
                if (i == 0) { profile.showFps = !profile.showFps; fps.active(profile.showFps); save(); }
                else if (i == 1) editZones();
                else if (i == 2) {
                    GameMenuDialog editor = new GameMenuDialog(a, "Windows Phone 7");
                    editor.editPhysicalMapping(profile, () -> {
                        refreshMappings();
                        save();
                    });
                } else a.finish();
            }).show();
        }
        void editZones() {
            if (surface == null || surface.getWidth() == 0 || surface.getHeight() == 0) return;
            Bitmap image = Bitmap.createBitmap(surface.getWidth(), surface.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(surface, image, result -> TouchZoneEditor.show(a, profile,
                    result == PixelCopy.SUCCESS ? image : null, this::save), new Handler(Looper.getMainLooper()));
        }
    }
}
