// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.app.Activity;
import android.app.Application;
import android.content.*;
import android.media.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.ArchiveActivity;
import ru.playsoftware.j2meloader.applist.PlatformHistoryActivity;
import ru.playsoftware.j2meloader.settings.SettingsActivity;

/** One menu soundtrack. Game activities never acquire it, including in secondary processes. */
public final class MenuAudio implements Application.ActivityLifecycleCallbacks,
        SharedPreferences.OnSharedPreferenceChangeListener, AudioManager.OnAudioFocusChangeListener {
    private static MenuAudio instance;
    private final Application app;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Activity active;
    private MediaPlayer music;
    private int loadedTrack;
    private String loadedSet;
    private static final int[] ORIGINAL = {R.raw.menu_focus, R.raw.menu_open, R.raw.menu_back, R.raw.menu_error};

    private int selectedTrack() {
        return trackResource(prefs.getString("menu_track", "exploration"));
    }
    private static int trackResource(String track) {
        switch (track) {
            case "orbit": return R.raw.menu_orbit;
            case "station": return R.raw.menu_station;
            case "pixel": return R.raw.menu_pixel;
            default: return R.raw.menu_exploration;
        }
    }

    private static int[] soundSet(String name) {
        switch (name) {
            case "glass": return new int[]{R.raw.menu_glass_focus, R.raw.menu_glass_open, R.raw.menu_glass_back, R.raw.menu_glass_error};
            case "wood": return new int[]{R.raw.menu_wood_focus, R.raw.menu_wood_open, R.raw.menu_wood_back, R.raw.menu_wood_error};
            case "arcade": return new int[]{R.raw.menu_arcade_focus, R.raw.menu_arcade_open, R.raw.menu_arcade_back, R.raw.menu_arcade_error};
            default: return ORIGINAL;
        }
    }
    private MediaPlayer sample;
    private final Runnable finishSample = MenuAudio::stopPreview;

    public static void stopPreview() {
        MenuAudio s = instance;
        if (s == null || s.sample == null) return;
        s.clearSample();
        s.update();
    }
    private void clearSample() {
        handler.removeCallbacks(finishSample);
        if (sample != null) { sample.release(); sample = null; }
    }
    public static void preview(String key, String value) {
        MenuAudio s = instance;
        if (s == null || !(s.active instanceof SettingsActivity) || s.interrupted
                || s.audio.getMode() != AudioManager.MODE_NORMAL) return;
        s.clearSample();
        if (!s.focus && s.audio.requestAudioFocus(s, AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return;
        s.focus = true;
        s.unplugged = false;
        try {
            if (!s.receiving) {
                ContextCompat.registerReceiver(s.app, s.noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                        ContextCompat.RECEIVER_NOT_EXPORTED);
                s.receiving = true;
            }
            s.pause();
            boolean track = "menu_track".equals(key);
            s.sample = MediaPlayer.create(s.app, track ? trackResource(value) : soundSet(value)[1]);
            if (s.sample == null) { s.update(); return; }
            float level = s.prefs.getInt(track ? "menu_music_volume" : "menu_effects_volume", track ? 25 : 35) / 100f;
            s.sample.setVolume(level, level);
            s.sample.setOnCompletionListener(player -> { if (s.sample == player) stopPreview(); });
            s.sample.start();
            s.handler.postDelayed(s.finishSample, 9000);
        } catch (RuntimeException e) { s.clearSample(); s.update(); }
    }

    private SoundPool effects;
    private final android.util.SparseIntArray samples = new android.util.SparseIntArray();
    private boolean focus, interrupted, unplugged, receiving;
    private long lastEffect, started;
    private final Runnable ramp = new Runnable() {
        @Override public void run() {
            if (music == null || !music.isPlaying() || active == null || interrupted) return;
            float t = Math.min(1f, (SystemClock.uptimeMillis() - started) / 240f);
            float level = volume("music", 25) * t;
            music.setVolume(level, level);
            if (t < 1f) handler.postDelayed(this, 24);
        }
    };
    private final Runnable cleanup = this::release;
    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            unplugged = true;
            release();
        }
    };

    private MenuAudio(Application app) {
        this.app = app;
        prefs = PreferenceManager.getDefaultSharedPreferences(app);
        audio = (AudioManager)app.getSystemService(Context.AUDIO_SERVICE);
        prefs.registerOnSharedPreferenceChangeListener(this);
    }
    public static void install(Application app) {
        instance = new MenuAudio(app);
        app.registerActivityLifecycleCallbacks(instance);
    }
    private static boolean menu(Activity a) {
        return a instanceof MainActivity || a instanceof SettingsActivity || a instanceof ArchiveActivity || a instanceof PlatformHistoryActivity;
    }
    private float volume(String channel, int defaultLevel) {
        if (!prefs.getBoolean("menu_" + channel, false)) return 0;
        return Math.min(100, Math.max(0, prefs.getInt("menu_" + channel + "_volume", defaultLevel))) / 100f;
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (key != null && key.startsWith("menu_")) {
            unplugged = false;
            update();
        }
    }
    private void update() {
        clearSample();
        float bg = volume("music", 25), fx = volume("effects", 35);
        if (active == null || unplugged || (bg == 0 && fx == 0)) { release(); return; }
        if (interrupted) return;
        if (bg == 0 && focus) { focus = false; audio.abandonAudioFocus(this); }
        if (bg > 0 && !focus) focus = audio.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if (bg > 0 && !focus) return;
        if (!receiving) {
            ContextCompat.registerReceiver(app, noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED);
            receiving = true;
        }
        try {
            int track = selectedTrack();
            if (music != null && loadedTrack != track) {
                handler.removeCallbacks(ramp);
                music.release();
                music = null;
            }
            if (bg > 0) {
                if (music == null) {
                    music = MediaPlayer.create(app, track);
                    loadedTrack = track;
                    if (music != null) music.setLooping(true);
                }
                if (music != null) {
                    if (!music.isPlaying()) {
                        music.setVolume(0,0);
                        music.start();
                        started = SystemClock.uptimeMillis();
                        handler.removeCallbacks(ramp);
                        ramp.run();
                    } else music.setVolume(bg,bg);
                }
            } else if (music != null) { music.release(); music = null; }
            String set = prefs.getString("menu_sound_set", "original");
            if (effects != null && (fx == 0 || !set.equals(loadedSet))) {
                effects.release();
                effects = null;
                samples.clear();
            }
            if (fx > 0 && effects == null) {
                loadedSet = set;
                effects = new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
                int[] sounds = soundSet(set);
                for (int i = 0; i < sounds.length; i++)
                    samples.put(ORIGINAL[i], effects.load(app, sounds[i], 1));
            }
        } catch (RuntimeException e) {
            android.util.Log.w("MenuAudio", "Menu audio unavailable", e);
            release();
        }
    }
    public static void play(int id) {
        MenuAudio s = instance;
        if (s == null || s.sample != null || s.active == null || s.effects == null || s.interrupted || s.unplugged) return;
        if (!s.focus && s.audio.getMode() != AudioManager.MODE_NORMAL) return;
        long now = SystemClock.uptimeMillis();
        if (now - s.lastEffect < (id == R.raw.menu_focus ? 120 : 50)) return;
        s.lastEffect = now;
        float v = s.volume("effects", 35);
        if (v > 0) s.effects.play(s.samples.get(id), v, v, 1, 0, 1);
    }
    private void pause() {
        handler.removeCallbacks(ramp);
        if (music != null && music.isPlaying()) music.pause();
        if (effects != null) effects.autoPause();
    }
    private void release() {
        clearSample();
        handler.removeCallbacks(ramp);
        if (music != null) { music.release(); music = null; }
        if (effects != null) { effects.release(); effects = null; samples.clear(); }
        if (receiving) { app.unregisterReceiver(noisy); receiving = false; }
        if (focus) { focus = false; audio.abandonAudioFocus(this); }
    }
    @Override public void onAudioFocusChange(int change) {
        if (!focus) return;
        if (change == AudioManager.AUDIOFOCUS_GAIN) {
            interrupted = false;
            if (active != null) update();
        } else {
            clearSample();
            interrupted = true;
            pause();
            if (change == AudioManager.AUDIOFOCUS_LOSS) release();
        }
    }
    @Override public void onActivityResumed(Activity a) {
        handler.removeCallbacks(cleanup);
        if (!menu(a)) { active = null; release(); return; }
        active = a;
        interrupted = false;
        update();
        Window w = a.getWindow();
        if (!(w.getCallback() instanceof Input)) w.setCallback(new Input(w.getCallback(), a));
    }
    @Override public void onActivityPaused(Activity a) {
        if (active != a) return;
        active = null;
        clearSample();
        pause();
        handler.postDelayed(cleanup, 300);
    }
    private static final class Input extends WindowCallbackWrapper {
        final Activity host;
        float x, y;
        Input(Window.Callback callback, Activity host) { super(callback); this.host = host; }
        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            int k = e.getKeyCode();
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                if (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT) play(R.raw.menu_focus);
                if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_BUTTON_B) play(R.raw.menu_back);
                if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_BUTTON_A) play(R.raw.menu_open);
            }
            return super.dispatchKeyEvent(e);
        }
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x = e.getX(); y = e.getY(); }
            if (e.getActionMasked() == MotionEvent.ACTION_UP && SystemClock.uptimeMillis() - e.getDownTime() < ViewConfiguration.getLongPressTimeout()
                    && Math.hypot(e.getX()-x, e.getY()-y) < ViewConfiguration.get(host).getScaledTouchSlop()) {
                View target = host.getWindow().getDecorView();
                if (actionAt(target, e.getRawX(), e.getRawY())) play(R.raw.menu_open);
            }
            return super.dispatchTouchEvent(e);
        }
        private boolean actionAt(View v, float px, float py) {
            android.graphics.Rect bounds = new android.graphics.Rect();
            if (!v.isShown() || !v.getGlobalVisibleRect(bounds) || !bounds.contains((int)px,(int)py)) return false;
            if (v instanceof android.webkit.WebView) return false;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup)v;
                for (int i=g.getChildCount()-1; i>=0; i--) if (actionAt(g.getChildAt(i),px,py)) return true;
            }
            return v.isClickable() && v.isEnabled();
        }
    }
    public void onActivityCreated(Activity a, Bundle b) {}
    public void onActivityStarted(Activity a) {}
    public void onActivityStopped(Activity a) {}
    public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    public void onActivityDestroyed(Activity a) {}
}
