// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import java.io.File;
import java.nio.file.Files;
import java.util.Comparator;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameRecoveryTest {
    private File root, app, dir;
    private ProfileModel saved;

    @Before public void create() throws Exception {
        Context c = ApplicationProvider.getApplicationContext();
        root = Files.createTempDirectory(c.getCacheDir().toPath(), "recovery-").toFile();
        dir = new File(root,"configs/sample");
        app = new File(root,"converted/sample");
        assertTrue(dir.mkdirs());
        assertTrue(app.mkdirs());
        saved = new ProfileModel(dir);
        saved.screenWidth = 640;
        saved.screenHeight = 480;
        saved.screenScaleRatio = 198;
        saved.screenRotation = 90;
        saved.orientation = 3;
        saved.touchSize = 2;
        saved.graphicsMode = 2;
        saved.retroShader = 1;
        assertTrue(ProfilesManager.saveConfig(saved));
    }

    @After public void clear() throws Exception {
        try (java.util.stream.Stream<java.nio.file.Path> paths = Files.walk(root.toPath())) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }

    @Test public void failedTrialCannotCarryChangesIntoRecovery() throws Exception {
        assertTrue(GameRecovery.available(saved));
        saved.detectedScreenWidth = 176;
        saved.detectedScreenHeight = 220;
        ProfilesManager.beginPreview(saved);
        saved.touchSize = 6;
        saved.detectedScreenWidth = 88;
        ProfileModel recovery = GameRecovery.recommended(saved);
        assertEquals(6,saved.touchSize);
        assertEquals(2,recovery.touchSize);
        assertEquals(176,recovery.screenWidth);
        assertEquals(220,recovery.screenHeight);
        assertEquals(0,recovery.retroShader);
        assertEquals(100,recovery.screenScaleRatio);
        assertEquals(0,recovery.screenRotation);
        assertEquals(1,recovery.orientation);
        SettingsTrial.stage(recovery);
        ProfileModel launch = ProfilesManager.loadConfig(dir);
        SettingsTrial.claim(launch);
        assertTrue(ProfilesManager.isPreview(launch));
        assertEquals(176,launch.screenWidth);
        assertEquals(640,ProfilesManager.loadConfig(dir).screenWidth);
        ProfilesManager.undoPreview(launch);
        assertEquals(640,launch.screenWidth);
        assertEquals(198,launch.screenScaleRatio);
        SettingsTrial.claim(launch);
        assertFalse(ProfilesManager.isPreview(launch));
    }

    @Test public void fallbackAndKeepAreLocal() throws Exception {
        SharedProfiles.Catalog c = new SharedProfiles.Catalog();
        c.javaMeWidth = 352;
        c.javaMeHeight = 416;
        SharedProfiles.GRAPHICS.write(root,c);
        SettingsTrial.stage(GameRecovery.recommended(saved));
        SettingsTrial.claim(saved);
        assertTrue(ProfilesManager.keepPreview(saved));
        ProfileModel kept = ProfilesManager.loadConfig(dir);
        assertEquals(352,kept.screenWidth);
        assertEquals(416,kept.screenHeight);
        assertEquals(100,kept.screenScaleRatio);
        assertEquals(2,kept.touchSize);
        assertEquals(352,SharedProfiles.GRAPHICS.read(root).javaMeWidth);
        assertTrue(new File(app,".doja").createNewFile());
        assertFalse(GameRecovery.available(saved));
        assertFalse(GameRecovery.available(null));
    }
}
