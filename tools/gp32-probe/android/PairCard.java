// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp32;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.input.DeviceControls;

/** Two independent plaintext programs in an isolated, test-only Android library. */
public final class PairCard extends Activity {
    private static final String TAG = "PairCard";
    private static final String[] HASH = {
        "6ae1e28059026200bf63061522f3aaf15be1be0a3544097f06a3f2aa603a7693",
        "4185a14c813178c034b9052a15ca580fe13fda8be98280883a7752476a630318"
    };
    private static final String[] EXT = {"gxb", "fxe"};
    private static final String[] TITLE = {"My yAnl", "GPem test"};
    private final Gp32Library provider = new Gp32Library();

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private Item install(int i, boolean alias) throws IOException {
        File input = new File(getExternalFilesDir(null), (i == 0 ? "yAnl." : "GPem.") + EXT[alias ? 1 - i : i]);
        check(HASH[i].equals(SourceIdentity.sha256(input)), "guest hash");
        Item card = provider.install(this, Uri.fromFile(input));
        check(card.platformId() == 9 && HASH[i].equals(card.getSourceHash()), "wrong card");
        if (!alias) {
            check(card.getPlayCount() == 0 && card.getLastPlayedAt() == 0, "install counted a launch");
            card.rename(TITLE[i]);
            if (i == 0) card.favorite();
            ProfileModel profile = card.loadGameSettings();
            profile.showFps = true;
            profile.touchVisibility = DeviceControls.ALWAYS;
            check(ProfilesManager.saveConfig(profile), "profile");
        }
        return card;
    }

    private File saves(int i) {
        return new File(StoragePaths.library(this), "gp32/data/" + HASH[i]);
    }

    private String saved(int i, String name) throws IOException {
        File file = new File(saves(i), name);
        return file.isFile() ? SourceIdentity.sha256(file) : "none";
    }

    private Item[] both() throws IOException {
        List<AppItem> games = ExternalLibrary.read(this);
        check(games.size() == 2, "expected two cards");
        Item[] result = new Item[2];
        for (AppItem game : games) {
            Item item = (Item) game;
            int i = HASH[0].equals(item.getSourceHash()) ? 0 : 1;
            check(result[i] == null && item.platformId() == 9 && HASH[i].equals(item.getSourceHash()), "identity");
            check(("gp32/" + HASH[i]).equals(item.getPath()) && EXT[i].equals(item.getVersion()), "format");
            check(TITLE[i].equals(item.getTitle()) && item.isFavorite() == (i == 0), "customization");
            check(item.loadGameSettings().showFps && item.missingSystemFile(this) == null, "profile or BIOS");
            File installed = provider.installed(this, HASH[i]);
            check(installed.getName().equals("game." + EXT[i]) && HASH[i].equals(SourceIdentity.sha256(installed)),
                    "wrong installed bytes");
            File other = new File(installed.getParentFile(), "game." + EXT[1 - i]);
            check(Files.notExists(other.toPath()), "duplicate package");
            result[i] = item;
        }
        check(result[0].getId() != result[1].getId(), "same library ID");
        return result;
    }

    private void verifyAliases() throws IOException {
        Item[] before = both();
        for (int i = 0; i < 2; i++) {
            String slot = saved(i, "slot.gp32portable");
            String media = saved(i, "homebrew.portable.smc");
            check(!"none".equals(slot) && !"none".equals(media) == (i == 0), "missing or mixed saves");
            install(i, true);
            Item after = both()[i];
            check(after.getPlayCount() == before[i].getPlayCount()
                    && after.getLastPlayedAt() == before[i].getLastPlayedAt(), "history changed");
            check(slot.equals(saved(i, "slot.gp32portable"))
                    && media.equals(saved(i, "homebrew.portable.smc")), "reimport changed the save");
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        check(BuildConfig.GP32_PORTABLE &&
                (getApplicationInfo().flags & ApplicationInfo.FLAG_TEST_ONLY) != 0, "portable test only");
        if (state != null) { finish(); return; }
        try {
            String phase = getIntent().getStringExtra("phase");
            if ("prepare".equals(phase)) {
                Log.i(TAG, "private staging path " + getExternalFilesDir(null).getCanonicalPath());
                return;
            }
            check(Gp32SaveLock.available(this), "previous player still holds the reservation");
            int selected = -1;
            if ("install".equals(phase)) {
                check(provider.read(this).isEmpty() && !saves(0).exists() && !saves(1).exists(), "fresh test only");
                Item game = install(0, false);
                install(1, false);
                check(provider.canCreateSaveCard(this, game.getPath()), "setup unavailable");
                provider.createSaveCard(this, game.getPath());
                check(new File(saves(0), "homebrew.portable.smc").length() == 4325376L
                        && !saves(1).exists(), "wrong card");
            } else if ("aliases".equals(phase)) {
                verifyAliases();
            } else if ("gxb".equals(phase)) {
                selected = 0;
            } else if ("fxe".equals(phase)) {
                selected = 1;
            } else {
                check("inspect".equals(phase), "unknown phase");
            }
            Item[] games = both();
            for (int i = 0; i < 2; i++) {
                Log.i(TAG, phase + " " + EXT[i] + " plays=" + games[i].getPlayCount()
                        + " media=" + saved(i, "homebrew.portable.smc") + " slot=" + saved(i, "slot.gp32portable"));
            }
            if (selected >= 0) games[selected].launch(this, false);
        } catch (Exception | AssertionError error) {
            Log.e(TAG, "test failed", error);
        } finally {
            finish();
        }
    }
}
