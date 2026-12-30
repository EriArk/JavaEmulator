// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.thumby;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import ru.playsoftware.j2meloader.applist.AppItem;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONException;
import org.json.JSONObject;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.input.DeviceControls;

/** Donut Clicker 2.5 in a private, initially empty Android library. */
public final class DonutCard extends Activity {
    private static final String TAG = "DonutCard";
    private static final String GAME = "d3e57fac64e4f7af450d1d2a3940089c1a50643e4162b4557511d605a8027fc4";
    private static final String NAME = "Little bakery";
    private static final Pattern OBJECT = Pattern.compile("\\{[^{}]*\\}");

    private static void require(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static File flash(Activity a, String id) {
        require(id.matches("[a-f0-9]{64}"), "game identity");
        return new File(StoragePaths.library(a), "thumby/data/" + id + "/flash-v1");
    }

    /** Passive marker in a generated disk. The guest reading the counter is the restore check. */
    public static boolean saved(Activity a, String id) throws IOException {
        File[] sectors = flash(a, id).listFiles();
        if (sectors == null) return false;
        for (File f : sectors) {
            if (!f.getName().matches("[0-9]{1,3}") || f.length() != 4096) continue;
            Matcher m = OBJECT.matcher(new String(Files.readAllBytes(f.toPath()), StandardCharsets.ISO_8859_1));
            while (m.find()) {
                if (!m.group().contains("\"donutsBackup\"")) continue;
                try {
                    JSONObject record = new JSONObject(m.group());
                    if (record.optDouble("donuts") == 1 && record.optDouble("donutsBackup") == 1)
                        return true;
                } catch (JSONException ignored) {
                    // A stale or partial object in the filesystem is not a save.
                }
            }
        }
        return false;
    }

    private Map<String, String> snapshot(String id) throws IOException {
        File[] sectors = flash(this, id).listFiles();
        require(sectors != null && sectors.length > 0 && saved(this, id), "missing guest save and backup");
        Map<String, String> hashes = new TreeMap<>();
        for (File f : sectors) {
            String n = f.getName();
            require(n.matches("[0-9]{1,3}") && Integer.parseInt(n) < 352 && f.length() == 4096, "sector");
            hashes.put(n, SourceIdentity.sha256(f));
        }
        return hashes;
    }

    private static File archive(File script) throws IOException {
        File dest = new File(script.getParentFile(), "DonutClicker.zip");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(dest.toPath(),
                java.nio.file.StandardOpenOption.CREATE_NEW))) {
            ZipEntry member = new ZipEntry("DonutClicker/DonutClicker.py");
            member.setTime(0);
            zip.putNextEntry(member);
            Files.copy(script.toPath(), zip);
        }
        return dest;
    }

    private ExternalLibrary.Item existing(ThumbyLibrary library) throws IOException {
        List<AppItem> games = library.read(this);
        require(games.size() == 1, "expected exactly one original Thumby card");
        ExternalLibrary.Item card = (ExternalLibrary.Item) games.get(0);
        require(NAME.equals(card.getTitle()) && card.isFavorite(), "lost custom title or favorite");
        require(card.loadGameSettings().showFps, "lost FPS choice");
        return card;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        require((getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0, "test APK only");
        if (state != null) { finish(); return; }
        try {
            String phase = getIntent().getStringExtra("phase");
            File root = getExternalFilesDir(null);
            require(root != null, "test path");
            if ("prepare".equals(phase)) {
                Log.i(TAG, "private staging path " + root.getCanonicalPath());
                return;
            }
            File script = new File(root, "DonutClicker.py");
            require(GAME.equals(SourceIdentity.sha256(script)), "unexpected guest");
            ThumbyLibrary library = new ThumbyLibrary();
            ExternalLibrary.Item card;
            if ("shelves".equals(phase)) {
                List<AppItem> both = ExternalLibrary.read(this);
                require(both.size() == 2, "expected the two installed games");
                AppItem mono = null, color = null;
                for (AppItem row : both) {
                    ExternalLibrary.Item item = (ExternalLibrary.Item) row;
                    if (item.platformId() == 30) mono = item;
                    if (item.platformId() == 31) color = item;
                }
                require(mono != null && color != null && mono.getId() != color.getId(), "separate shelves");
                card = existing(library);
                require(mono.getId() == card.getId() && NAME.equals(mono.getTitle()) && mono.isFavorite(),
                        "original card");
                require(mono.getPlayCount() == 2 && color.getPlayCount() == 2, "independent history");
                require("ThumbyColor_Formula1".equals(color.getTitle()), "Color card");
                snapshot(card.getArtworkDirectory().getName());
                Log.i(TAG, "both shelves OK, original and Color each played twice");
                return;
            }
            if ("install".equals(phase)) {
                require(library.read(this).isEmpty() && !ThumbyFirmware.directory(this).exists(), "fresh test library");
                card = library.install(this, Uri.fromFile(script));
                require(GAME.equals(card.getSourceHash()) && card.getPlayCount() == 0
                        && card.getLastPlayedAt() == 0, "source or initial history");
                card.rename(NAME);
                card.favorite();
                ProfileModel settings = card.loadGameSettings();
                settings.showFps = true;
                settings.touchVisibility = DeviceControls.ALWAYS;
                require(ProfilesManager.saveConfig(settings), "save settings");
                card = existing(library);
            } else {
                require("archive".equals(phase) || "restore".equals(phase) || "inspect".equals(phase), "phase");
                card = existing(library);
                String id = card.getArtworkDirectory().getName();
                Map<String, String> pages = snapshot(id);
                if ("archive".equals(phase)) {
                    int first = card.getId();
                    long played = card.getLastPlayedAt();
                    File wrapped = archive(script);
                    library.install(this, Uri.fromFile(wrapped));
                    card = existing(library);
                    require(id.equals(card.getArtworkDirectory().getName()) && first == card.getId(), "identity changed");
                    require(played == card.getLastPlayedAt() && pages.equals(snapshot(id)), "timestamp or flash changed");
                }
                require(card.getPlayCount() == ("inspect".equals(phase) ? 2 : 1), "unexpected launch count");
                File zip = new File(root, "DonutClicker.zip");
                require(SourceIdentity.sha256(zip).equals(card.getSourceHash()), "source digest after reimport");
                require(SourceIdentity.sha256(zip).equals(SourceIdentity.sha256(
                        new File(card.getArtworkDirectory(), "game.zip"))), "installed ZIP");
                Log.i(TAG, "marker 1 + backup, sector hashes " + pages);
            }
            require(card.platformId() == 30 && card.missingSystemFile(this) == null, "wrong platform or setup");
            Log.i(TAG, phase + " id=" + card.getArtworkDirectory().getName()
                    + " stableId=" + card.getId() + " plays=" + card.getPlayCount());
            if ("install".equals(phase) || "restore".equals(phase)) card.launch(this, false);
        } catch (Exception | AssertionError error) {
            Log.e(TAG, "test failed", error);
        } finally {
            finish();
        }
    }
}
