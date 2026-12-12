// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.lang.reflect.Field;
import java.util.Map;
import org.junit.Test;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import static org.junit.Assert.*;

public class MenuAudioTest {
    private static Object audio(String name) {
        try {
            Field singleton = MenuAudio.class.getDeclaredField("instance");
            singleton.setAccessible(true);
            Field f = MenuAudio.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(singleton.get(null));
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    @Test public void independentChannelsPauseResumeAndZeroVolume() {
        Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences p = PreferenceManager.getDefaultSharedPreferences(c);
        Map<String,?> original = p.getAll();
        String[] keys = {"menu_music","menu_effects","menu_music_volume","menu_effects_volume","menu_track","menu_sound_set"};
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(a -> {
                p.edit().putBoolean(keys[0],true).putBoolean(keys[1],false)
                        .putInt(keys[2],1).putInt(keys[3],1).commit();
                assertTrue(((MediaPlayer)audio("music")).isPlaying());
                assertNull(audio("effects"));
                p.edit().putBoolean(keys[1],true).commit();
                assertNotNull(audio("effects"));
                for (String track : new String[]{"orbit", "station", "pixel", "exploration"}) {
                    Object pool = audio("effects");
                    p.edit().putString("menu_track", track).commit();
                    MediaPlayer player = (MediaPlayer) audio("music");
                    assertTrue(player.isPlaying());
                    assertTrue(player.isLooping());
                    assertTrue(player.getDuration() > 60000);
                    assertSame(pool, audio("effects"));
                }
                for (String set : new String[]{"wood", "glass", "arcade", "original"}) {
                    Object player = audio("music");
                    p.edit().putString("menu_sound_set", set).commit();
                    assertEquals(set, audio("loadedSet"));
                    assertSame(player, audio("music"));
                    android.util.SparseIntArray ids = (android.util.SparseIntArray) audio("samples");
                    assertEquals(4, ids.size());
                    for (int i = 0; i < ids.size(); i++) assertTrue(ids.valueAt(i) > 0);
                }
                p.edit().putInt(keys[2],0).commit();
                assertNull(audio("music")); assertNotNull(audio("effects"));
                p.edit().putInt(keys[2],1).putInt(keys[3],0).commit();
                assertTrue(((MediaPlayer)audio("music")).isPlaying()); assertNull(audio("effects"));
            });
            screen.moveToState(Lifecycle.State.CREATED);
            MediaPlayer paused = (MediaPlayer)audio("music");
            assertTrue(paused == null || !paused.isPlaying());
            screen.moveToState(Lifecycle.State.RESUMED);
            screen.onActivity(a -> assertTrue(((MediaPlayer)audio("music")).isPlaying()));
        } finally {
            SharedPreferences.Editor restore = p.edit();
            for (String key : keys) {
                Object v = original.get(key);
                if (v instanceof Integer) restore.putInt(key,(Integer)v);
                else if (v instanceof Boolean) restore.putBoolean(key,(Boolean)v);
                else if (v instanceof String) restore.putString(key, (String)v);
                else restore.remove(key);
            }
            restore.commit();
        }
    }
}
