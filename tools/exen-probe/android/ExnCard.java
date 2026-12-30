// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.exen;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.input.DeviceControls;

/** Test-only host in a new sandbox. No EXN, simulator or progress bytes travel in the APK. */
public final class ExnCard extends Activity {
    private static final String TAG = "ExnCard";
    private static final String GAME = "1b99017473850da0c36a1b6fa07ec0974d6f6b57932f3d272273cfbbe6e495bb";
    private static final String V2 = "4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189";
    private static final String SEED = "4bd57db8a650a716bdaa1dcfeaa69e669bdcd72549cdedb8ea47d17cc338df4e";
    private static final String LEVEL_TWO = "ac2c221aeb5e3856f2be0f480c03c9c6d3e3a9da65febdebd9f087a61d8ceba6";
    private final ExenLibrary provider = new ExenLibrary();

    private static void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static File verified(File root, String child, String digest) throws IOException {
        File file = new File(root, child);
        require(digest.equals(SourceIdentity.sha256(file)), child);
        return file;
    }

    private static String record(File root, String child) throws IOException {
        File f = new File(root, child);
        return f.isFile() ? f.length() + "/" + SourceIdentity.sha256(f) : "none";
    }

    private void install(File staging, File data) throws IOException {
        require(provider.read(this).isEmpty() && !data.exists(), "fresh private library required");
        File game = verified(staging, "download1.exn", GAME);
        File sim = verified(staging, "gensimu.exe", V2);
        File seed = verified(staging, "eeprom.dat", SEED);
        File older = verified(staging, "prior.dat", LEVEL_TWO);
        ExternalLibrary.Item card = provider.install(this, Uri.fromFile(game));
        require(card.getPlayCount() == 0 && card.getLastPlayedAt() == 0, "played during import");
        require("gensimu.exe".equals(card.missingSystemFile(this)), "missing simulator");
        checkIcon();
        provider.installSystemFile(this, Uri.fromFile(sim), null);
        provider.installSystemFile(this, Uri.fromFile(seed), null);
        require(card.missingSystemFile(this) == null, "system file import");
        ProfileModel settings = card.loadGameSettings();
        settings.showFps = true;
        settings.touchVisibility = DeviceControls.ALWAYS;
        require(ProfilesManager.saveConfig(settings), "FPS and keypad profile");
        card.favorite();
        // A genuine guest record from the host replay, in the older raw handset layout.
        Files.createDirectories(data.toPath());
        Files.copy(older.toPath(), new File(data, "eeprom.dat").toPath());
    }

    private void checkIcon() throws IOException {
        File icon = new File(provider.installed(this, GAME).getParentFile(), "icon.png");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(icon.getPath(), options);
        require(options.outWidth > 0 && options.outHeight > 0, "missing card art");
        Log.i(TAG, "icon " + options.outWidth + "x" + options.outHeight + " " + SourceIdentity.sha256(icon));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        require((getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0
                && "io.github.eriark.abyssme.exncards.test".equals(getPackageName())
                && io.github.eriark.abyssme.exen.bridge.BuildConfig.PORTABLE, "private standalone player only");
        if (state != null) { finish(); return; }
        try {
            File staging = getExternalFilesDir(null);
            require(staging != null, "staging");
            String phase = getIntent().getStringExtra("phase");
            if ("prepare".equals(phase)) {
                Log.i(TAG, "private staging path " + staging.getCanonicalPath());
                return;
            }
            File exen = new File(StoragePaths.library(this), "exen");
            File data = new File(exen, "data/" + GAME);
            if ("install".equals(phase)) install(staging, data);
            List<AppItem> cards = ExternalLibrary.read(this);
            require(cards.size() == 1, "one card");
            ExternalLibrary.Item card = (ExternalLibrary.Item) cards.get(0);
            require(GAME.equals(card.getSourceHash()) && card.platformId() == 73
                    && ("exen/" + GAME).equals(card.getPath()), "card identity");
            require(card.isFavorite() && card.loadGameSettings().showFps, "user settings");
            require(card.missingSystemFile(this) == null, "system files");
            require(GAME.equals(SourceIdentity.sha256(provider.installed(this, GAME))), "game content");
            verified(exen, "system/gensimu.exe", V2);
            verified(exen, "system/eeprom.dat", SEED);
            verified(data, "eeprom.dat", LEVEL_TWO);
            checkIcon();
            Log.i(TAG, phase + " " + card.getTitle() + " plays=" + card.getPlayCount()
                    + " old=" + record(data, "eeprom.dat") + " progress=" + record(data, "portable/eeprom.bin")
                    + " state=" + record(data, "portable/slot.exnstate"));
            if ("play".equals(phase)) card.launch(this, false);
            else require("install".equals(phase) || "inspect".equals(phase), "phase");
        } catch (Exception | AssertionError error) {
            Log.e(TAG, "check failed", error);
        } finally {
            finish();
        }
    }
}
