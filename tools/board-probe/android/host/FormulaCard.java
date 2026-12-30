// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.espboy;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.input.DeviceControls;

/** Private, single-game Android check. No system image or cartridge in the APK. */
public final class FormulaCard extends Activity {
    static final String TAG = "FormulaCard";
    private static final String ESP = "0c9f0241b17bf094cb194a65a2518b2d6c078a5bb35556b09f46b16bf401747d";
    private static final String SYSTEM = "32f199bf10da9a08c6c4e1b556b29c7606656b8a6d04e4f17d5afa74e5d98c68";
    private static final String COLOR = "3bf377eccf459dbe1c05dd75eb36a0cd603d06cd368a052ce98a281ea7c940fb";

    static void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    static void record(File page) throws IOException {
        byte[] raw = Files.readAllBytes(page.toPath());
        require(raw.length == 4096 && raw[0] == (byte) 0xdb && raw[1] == (byte) 0xdb, "record header");
        int crc = 0;
        for (int i = 0; i < 6; ++i) {
            crc ^= raw[i] & 255;
            for (int b = 0; b < 8; ++b) crc = ((crc << 1) ^ ((crc & 128) == 0 ? 0 : 7)) & 255;
        }
        require(crc == (raw[6] & 255), "record CRC");
        int best = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).getInt(2);
        require(best > 0, "empty record");
        Log.i(TAG, "sector " + page.getName() + " best=" + best + " crc=" + crc + " sha256=" + SourceIdentity.sha256(page));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        require((getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0, "test APK only");
        if (state != null) { finish(); return; }
        try {
            String phase = getIntent().getStringExtra("phase");
            File files = getExternalFilesDir(null);
            require(files != null, "private test directory");
            if ("prepare".equals(phase)) {
                ru.playsoftware.j2meloader.input.CounterMargins.check(this);
                Log.i(TAG, "counter margins OK");
                Log.i(TAG, "private staging path " + files.getCanonicalPath());
                return;
            }
            String board = getIntent().getStringExtra("board");
            require(board == null || "color".equals(board), "board");
            boolean color = board != null;
            int platform = color ? 31 : 32;
            String expected = color ? COLOR : ESP;
            String title = color ? "ThumbyColor_Formula1" : "ESPboy_Formula1";
            File root = new File(StoragePaths.library(this), color ? "thumby_color" : "espboy");
            File system = new File(StoragePaths.library(this), "espboy/system/esp8266.rom");
            File sector = new File(root, "data/" + expected + "/flash/" + (color ? "4094" : "1019"));
            ExternalLibrary.PackageProvider library = ExternalLibrary.packageProvider(platform);
            ExternalLibrary.Item card = null;
            boolean install = "install".equals(phase);
            if (install) {
                File game = new File(files, title + (color ? ".uf2" : ".bin"));
                require(expected.equals(SourceIdentity.sha256(game)), "different guest");
                require(library.read(this).isEmpty() && !system.exists(), "fresh test library");
                card = library.install(this, Uri.fromFile(game));
                require(card.getPlayCount() == 0 && card.getLastPlayedAt() == 0, "history during install");
                if (!color) {
                    File rom = new File(files, "esp8266.rom");
                    require(SYSTEM.equals(SourceIdentity.sha256(rom)), "different local system file");
                    require("64 KiB ESP8266 silicon ROM".equals(card.missingSystemFile(this)), "setup request");
                    library.installSystemFile(this, Uri.fromFile(rom), "");
                }
                require(!sector.exists(), "unexpected flash");
                ProfileModel profile = card.loadGameSettings();
                profile.showFps = true;
                profile.touchVisibility = DeviceControls.ALWAYS;
                require(ProfilesManager.saveConfig(profile), "save game settings");
            } else {
                require("restore".equals(phase) || "inspect".equals(phase), "phase");
                for (AppItem item : library.read(this))
                    if (expected.equals(item.getSourceHash())) card = (ExternalLibrary.Item) item;
                require(card != null && card.getPlayCount() > 0, "missing played card");
                record(sector);
            }
            require(card.platformId() == platform && title.equals(card.getTitle()), "board identity");
            require(card.missingSystemFile(this) == null, "unresolved setup");
            if (color) require(!system.exists(), "unexpected ESP8266 image");
            else require(SYSTEM.equals(SourceIdentity.sha256(system)), "installed image");
            File installed = new File(root, "packages/" + expected + (color ? "/firmware.uf2" : "/program.bin"));
            require(expected.equals(SourceIdentity.sha256(installed)), "installed guest");
            require(card.loadGameSettings().showFps, "FPS choice");
            Log.i(TAG, phase + " installed bytes OK, plays=" + card.getPlayCount());
            if (!"inspect".equals(phase)) card.launch(this, false);
        } catch (Exception | AssertionError error) {
            Log.e(TAG, "test failed", error);
        } finally {
            finish();
        }
    }
}
