// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.mre;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.List;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.input.DeviceControls;

/** Offline test-only card launcher. All inputs arrive separately after installation. */
public final class VxpCard extends Activity {
    private static final String TAG = "VxpCard";
    private static final String[] FILES = {"flappybird.vxp", "Calculator.vxp", "LittleDues.vxp"};
    private static final String[] HASHES = {
        "0b08a19277c18084c8ad9450872a9c374384906ff84fce39d6c331c600fbe6b6",
        "a768d24c21f06964d75879d3744e298a6855bebd98583c40b6979435c16d2f30",
        "a254a9975e97b552285deb80f5e367484ab7d1759750cc129694da1ba4e9c183"
    };
    private final MreLibrary provider = new MreLibrary();

    private static void require(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }

    private void install(File staging) throws IOException {
        require(provider.read(this).isEmpty(), "fresh library required");
        for (int i = 0; i < FILES.length; ++i) {
            File source = new File(staging, FILES[i]);
            require(HASHES[i].equals(SourceIdentity.sha256(source)), "unexpected input");
            ExternalLibrary.Item card = provider.install(this, Uri.fromFile(source));
            require(card.getPlayCount() == 0 && card.getLastPlayedAt() == 0, "history on install");
            ProfileModel profile = card.loadGameSettings();
            profile.showFps = true;
            profile.touchVisibility = i != 0 && getIntent().getBooleanExtra("noPad", false)
                    ? DeviceControls.OFF : DeviceControls.ALWAYS;
            require(ProfilesManager.saveConfig(profile), "FPS profile");
            if (i == 2) card.favorite();
        }
    }

    private static String record(File root, String child) throws IOException {
        File f = new File(root, child);
        return f.isFile() ? f.length() + "/" + SourceIdentity.sha256(f) : "none";
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        require((getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0
                && io.github.eriark.abyssme.mre.bridge.BuildConfig.PORTABLE, "test player only");
        if (state != null) { finish(); return; }
        try {
            File staging = getExternalFilesDir(null);
            require(staging != null, "staging");
            String phase = getIntent().getStringExtra("phase");
            if ("prepare".equals(phase)) {
                Log.i(TAG, "private staging path " + staging.getCanonicalPath());
                return;
            }
            if ("margins".equals(phase)) {
                ru.playsoftware.j2meloader.input.CounterMargins.check(this);
                Log.i(TAG, "FPS margin checks passed");
                return;
            }
            if ("install".equals(phase)) install(staging);
            List<AppItem> cards = ExternalLibrary.read(this);
            require(cards.size() == FILES.length, "wrong library size");
            ExternalLibrary.Item target = null;
            for (int i = 0; i < FILES.length; i++) {
                String id = HASHES[i];
                ExternalLibrary.Item found = null;
                for (AppItem row : cards) {
                    if (id.equals(row.getSourceHash())) found = (ExternalLibrary.Item) row;
                }
                require(found != null && found.platformId() == 17 && ("mre/" + id).equals(found.getPath()),
                        "identity");
                require(found.isFavorite() == (i == 2) && found.loadGameSettings().showFps, "user settings");
                require(id.equals(SourceIdentity.sha256(provider.installed(this, id))), "installed content");
                require(found.missingSystemFile(this) == null, "unexpected firmware");
                File saves = new File(StoragePaths.library(this), "mre/data/" + id + "/portable");
                Log.i(TAG, phase + " " + FILES[i] + " plays=" + found.getPlayCount()
                        + " pad=" + found.loadGameSettings().getTouchVisibility()
                        + " state=" + record(saves, "slot.mrestate") + " pet=" + record(saves, "fs/c/ld_pet.sav"));
                if (FILES[i].equals(phase)) target = found;
            }
            if (target != null) target.launch(this, false);
            else require("install".equals(phase) || "inspect".equals(phase), "phase");
        } catch (Exception | AssertionError error) {
            Log.e(TAG, "test failed", error);
        } finally {
            finish();
        }
    }
}
