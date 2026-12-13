// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Comparator;
import org.junit.Test;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.config.SettingsTrial;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import static org.junit.Assert.*;

public class SetupDialogTest {
    @Test public void reportDoesNotIncludePrivateMessages() {
        String report = SetupReport.summary(15, new IOException("content://private/secret.gk"));
        assertFalse(report.contains("private"));
        assertEquals("Game failure", SetupReport.failureType("content://private/secret"));
        assertEquals("NoSuchMethodError", SetupReport.failureType("java.lang.NoSuchMethodError: private"));
        assertTrue(report.contains("GameKing"));
        assertTrue(report.contains("IOException"));
    }

    @Test public void trialRequiresMatchingInstalledGame() throws Exception {
        Context host = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir = Files.createTempDirectory(host.getCacheDir().toPath(), "trial-").toFile();
        try {
            ProfileModel original = new ProfileModel(dir);
            ProfileModel draft = ProfilesManager.copy(original);
            draft.screenScaleRatio = 74;
            try {
                SetupDialog.launchTrial(draft, new ProfileModel(), () -> fail());
                fail("Wrong game");
            } catch (IOException expected) { }
            SettingsTrial.claim(original);
            assertFalse(ProfilesManager.isPreview(original));
            SetupDialog.launchTrial(draft, original, () -> {});
            SettingsTrial.claim(original);
            assertEquals(74,original.screenScaleRatio);
            ProfilesManager.undoPreview(original);
            assertEquals(100,original.screenScaleRatio);
        } finally {
            SettingsTrial.discard(dir);
            dir.delete();
        }
    }

    @Test public void isolatedCartridgesResolveOnlyTheRequiredSystem() throws Exception {
        Context host = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try { Class.forName("io.github.eriark.abyssme.gameking.EpochLibrary"); }
        catch (ClassNotFoundException excluded) { org.junit.Assume.assumeNoException(excluded); }
        File root = Files.createTempDirectory(host.getCacheDir().toPath(), "setup-test").toFile();
        Context c = new ContextWrapper(host) {
            @Override public File getFilesDir() { return root; }
            @Override public File getExternalFilesDir(String type) { return root; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return host.getSharedPreferences(root.getName(), mode);
            }
        };
        try {
            File image = new File(root, "fixture.bin");
            Files.write(image.toPath(), new byte[8192]);
            Uri uri = Uri.fromFile(image);
            ExternalLibrary.PackageProvider epoch = ExternalLibrary.packageProvider(29);
            try { epoch.installSystemFile(c, uri, null); fail("Cartridge imported as firmware"); }
            catch (IOException expected) { assertTrue(epoch.read(c).isEmpty()); }
            ExternalLibrary.Item game = epoch.install(c, uri);
            assertEquals(R.string.platform_install_system, SetupDialog.playLabel(c, game, R.string.play));
            assertTrue(game.missingSystemFile(c).contains("egpcboot.bin"));
            File bios = new File(root, "egpcboot.bin");
            Files.write(bios.toPath(), new byte[4096]);
            epoch.installSystemFile(c, Uri.fromFile(bios), null);
            assertNull(game.missingSystemFile(c));
            assertEquals(R.string.play, SetupDialog.playLabel(c, game, R.string.play));
            assertEquals(2, epoch.read(c).size());
            ExternalLibrary.PackageProvider king = ExternalLibrary.packageProvider(15);
            assertTrue(king.install(c, uri).missingSystemFile(c).contains("gm218.bin"));
            byte[] color = new byte[8192];
            byte[] maker = "GZ Daidaixing Tec.Electronics Co.,ltd".getBytes("US-ASCII");
            System.arraycopy(maker, 0, color, 26, maker.length);
            color[64] = 32;
            color[65] = 2;
            Files.write(image.toPath(), color);
            assertTrue(king.install(c, uri).missingSystemFile(c).contains("gm220.bin"));
        } finally {
            host.deleteSharedPreferences(root.getName());
            try (java.util.stream.Stream<java.nio.file.Path> paths = Files.walk(root.toPath())) {
                paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private static android.view.View find(android.view.View v, String name) {
        if (v instanceof android.widget.TextView && name.contentEquals(((android.widget.TextView)v).getText())) return v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) {
                android.view.View found = find(group.getChildAt(i), name);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test public void failedDocumentsSurviveRecreationAndRetry() {
        try (androidx.test.core.app.ActivityScenario<ru.playsoftware.j2meloader.MainActivity> page =
                     androidx.test.core.app.ActivityScenario.launch(ru.playsoftware.j2meloader.MainActivity.class)) {
            page.onActivity(host -> SetupDialog.batch(host, 29, true, null, java.util.Arrays.asList(
                    Uri.fromFile(new File(host.getCacheDir(), "absent-a.fixture")),
                    Uri.fromFile(new File(host.getCacheDir(), "absent-b.fixture")))));
            for (int step=0; step<3; step++) {
                if (step == 1) page.recreate();
                final int stage = step;
                boolean[] found = {false};
                for (int attempt=0;attempt<60 && !found[0];attempt++) {
                    android.os.SystemClock.sleep(80);
                    page.onActivity(host -> {
                        SetupDialog setup = (SetupDialog) host.getSupportFragmentManager().findFragmentByTag("game-setup");
                        if (setup == null || setup.getDialog() == null) return;
                        android.view.View root = setup.getDialog().getWindow().getDecorView();
                        android.view.View retry = find(root, host.getString(R.string.setup_retry,2));
                        if (retry == null) return;
                        found[0] = true;
                        if (stage == 1) assertTrue(retry.performClick());
                        if (stage == 2) ((ru.playsoftware.j2meloader.input.GameMenuDialog) setup.requireDialog()).onBackPressed();
                    });
                }
                assertTrue("Missing retry at " + stage, found[0]);
            }
        }
    }
}
