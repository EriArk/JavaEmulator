// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.util.SparseIntArray;
import android.view.KeyEvent;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.InterfaceLayout;
import ru.playsoftware.j2meloader.input.ControllerInput;
import static javax.microedition.lcdui.Canvas.KEY_FIRE;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;

/** Isolated APK only. Exercise the actual XAP installer, card, launcher and separate game process. */
public final class CardProbe extends Activity {
    static final String TAG = "Wp7CardProbe";
    static final String PONG = "4ac599c409710b9baa66d27d4cee3bb1b752f12127665472723366e91984e9bc";
    static final String SIGNAL = "b9acf2c9fb40ac438c1f5f64cf3876ad626406f968efbb0384776b67e9d748bd";
    private static final float[] ZONE = {0.60f, 0.82f, 0.04f};

    static void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        require((getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0, "test-only APK");
        // Do not open a second card when changing the test display during a cold start.
        if (state != null && state.getBoolean("launched")) {
            finish();
            return;
        }
        getWindow().getDecorView().post(() -> {
            if (!isDestroyed() && !isFinishing() && !isChangingConfigurations()) runPhase();
        });
    }

    private boolean launched;

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("launched", launched);
        super.onSaveInstanceState(state);
    }

    private void runPhase() {
        launched = true;
        String phase = getIntent().getStringExtra("phase");
        try {
            boolean pong = "pong".equals(phase), restore = "restore".equals(phase);
            boolean inspect = "open".equals(phase);
            boolean pad = "pad".equals(phase);
            require(pong || restore || inspect || pad || "zones".equals(phase), "unknown phase");
            if (inspect || pad) {
                String layout = getIntent().getStringExtra("layout");
                require("modern".equals(layout) || "classic".equals(layout), "layout");
                require(PreferenceManager.getDefaultSharedPreferences(this).edit()
                        .putString(InterfaceLayout.KEY, layout)
                        .putString(AppPalette.PREFERENCE, "classic".equals(layout) ? "classic" : "amoled")
                        .commit(), "interface choice");
            }
            String hash = pong ? PONG : SIGNAL;
            String title = pong ? "PongTwo" : "Signal Dock";
            Wp7Library library = new Wp7Library();
            ExternalLibrary.Item card = null;
            if (restore || inspect) {
                for (AppItem item : library.read(this))
                    if (hash.equals(item.getSourceHash())) card = (ExternalLibrary.Item) item;
            }
            if (!restore && card == null) {
                String asset = pong ? "PongTwo.xap" : "SignalDock.xap";
                File source = new File(getCacheDir(), asset);
                try (InputStream in = getAssets().open(asset)) {
                    Files.copy(in, source.toPath());
                }
                require(hash.equals(SourceIdentity.sha256(source)), "test XAP changed");
                card = library.install(this, Uri.fromFile(source));
                require(card.getLastPlayedAt() == 0, "history before first play");
            }
            require(card != null && card.platformId() == 66 && title.equals(card.getTitle()), "library card");
            if (!inspect) require(card.getPlayCount() == (restore ? 1 : 0), "play count");
            require(hash.equals(SourceIdentity.sha256(library.game(this, hash))), "installed bytes");
            if (pad || (inspect && getIntent().getBooleanExtra("verifyPad", false))) {
                ProfileModel profile = card.loadGameSettings();
                if (pad) {
                    profile.controllerTouchZones = null;
                    profile.ensureCustomKeyMappingProfile();
                    SparseIntArray custom = new SparseIntArray();
                    custom.put(KeyEvent.KEYCODE_BUTTON_B, '4'); // Legacy phone binding.
                    custom.put(KeyEvent.KEYCODE_BUTTON_Y, ControllerInput.UNBOUND);
                    custom.put(ControllerInput.DPAD_UR, KEY_FIRE);
                    custom.put(ControllerInput.STICK_RIGHT, KEY_FIRE);
                    profile.setActiveKeyMappings(custom);
                    require(ProfilesManager.saveConfig(profile), "write physical keys");
                } else {
                    SparseIntArray keys = profile.getActiveKeyMappings();
                    require(keys.get(KeyEvent.KEYCODE_BUTTON_A) == ControllerInput.UNBOUND, "new unbind");
                    require(keys.get(KeyEvent.KEYCODE_BUTTON_B) == '4', "legacy binding removed");
                    require(keys.get(KeyEvent.KEYCODE_BUTTON_Y) == ControllerInput.UNBOUND, "unbound changed");
                    require(keys.get(ControllerInput.DPAD_UR) == KEY_FIRE &&
                            keys.get(ControllerInput.STICK_RIGHT) == KEY_FIRE, "lost pad actions");
                    Log.i(TAG, "physical keys restored, including legacy digit and both unbinds");
                }
            } else if (!inspect && !pong) {
                ProfileModel profile = card.loadGameSettings();
                if (!restore) {
                    profile.showFps = false;
                    profile.controllerTouchZones = new LinkedHashMap<>();
                    profile.controllerTouchZones.put(KeyEvent.KEYCODE_BUTTON_X, ZONE.clone());
                    profile.controllerTouchZones.put(KeyEvent.KEYCODE_BUTTON_Y, ZONE.clone());
                    require(ProfilesManager.saveConfig(profile), "write zones");
                } else {
                    require(profile.showFps, "Show FPS not saved");
                    for (int code : new int[]{KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y})
                        require(Arrays.equals(ZONE, profile.controllerTouchZones.get(code)), "changed zone");
                }
            }
            Files.write(new File(getFilesDir(), "phase").toPath(), phase.getBytes(StandardCharsets.US_ASCII));
            Log.i(TAG, "launch " + phase + " title=" + title + " plays=" + card.getPlayCount());
            card.launch(this, false);
        } catch (Exception | AssertionError e) {
            Log.e(TAG, "failed " + phase, e);
        }
        finish();
    }
}
