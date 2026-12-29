// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import androidx.test.core.app.ApplicationProvider;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import ru.playsoftware.j2meloader.input.PlatformControls;
import static org.junit.Assert.*;

public class GameConfigReadTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder(
            ApplicationProvider.getApplicationContext().getCacheDir());

    @Test public void handheldFirstOpenDefersSavingUntilConfigured() throws Exception {
        File dir = new File(temp.getRoot(), "configs/gp32-example");
        ProfileModel game = ProfilesManager.loadGameConfig(dir);
        assertTrue(game.isNew);
        assertFalse(new File(dir, Config.MIDLET_CONFIG_FILE).exists());
        SharedProfiles.bindControls(game, PlatformControls.forEngine("gp32"));
        game.screenWidth = 176;
        assertTrue(ProfilesManager.saveConfig(game));
        ProfileModel reopened = ProfilesManager.loadGameConfig(dir);
        assertFalse(reopened.isNew);
        assertEquals("gp32", reopened.touchControlSet);
        assertEquals(176, reopened.screenWidth);
    }

    @Test public void unreadableJsonBlocksLegacyMigrationAndDefaultCopy() throws Exception {
        File dir = temp.newFolder("configs", "game");
        File defaults = temp.newFolder("configs", "preset");
        ProfilesManager.openGameConfig(defaults);
        File config = new File(dir, Config.MIDLET_CONFIG_FILE);
        File legacy = new File(dir, "config.xml");
        byte[] xml = "<map><int name=\"ScreenWidth\" value=\"128\" /></map>".getBytes(StandardCharsets.UTF_8);
        Files.write(legacy.toPath(), xml);
        for (byte[] broken : new byte[][]{new byte[0], {'{'}, {'n', 'u', 'l', 'l'}}) {
            Files.write(config.toPath(), broken);
            assertThrows(IOException.class, () -> ProfilesManager.loadGameConfig(dir));
            assertThrows(IOException.class, () -> ProfilesManager.loadGameConfig(dir, defaults));
            assertThrows(IOException.class, () -> ProfilesManager.openGameConfig(dir));
            assertArrayEquals(broken, Files.readAllBytes(config.toPath()));
            assertArrayEquals(xml, Files.readAllBytes(legacy.toPath()));
        }
    }

    @Test public void unreadableBackupOrLegacyFileIsNotANewGame() throws Exception {
        File defaults = temp.newFolder("configs", "preset");
        ProfilesManager.openGameConfig(defaults);
        for (String name : new String[]{"config.json.bak", "config.xml"}) {
            File dir = temp.newFolder("configs", name);
            File input = new File(dir, name);
            File config = new File(dir, Config.MIDLET_CONFIG_FILE);
            byte[] broken = {'{'};
            Files.write(input.toPath(), broken);
            assertThrows(IOException.class, () -> ProfilesManager.loadGameConfig(dir, defaults));
            assertThrows(IOException.class, () -> ProfilesManager.openGameConfig(dir));
            // Android AtomicFile may rename the backup before parsing it.
            File retained = input.exists() ? input : config;
            assertArrayEquals(broken, Files.readAllBytes(retained.toPath()));
            assertEquals(1, dir.list().length);
        }
    }

    @Test public void firstPresetKeepsAnExistingGameKeypad() throws Exception {
        File dir = temp.newFolder("configs", "game");
        File defaults = temp.newFolder("configs", "preset");
        ProfileModel preset = new ProfileModel(defaults);
        preset.screenWidth = 176;
        assertTrue(ProfilesManager.saveConfig(preset));
        File keypad = new File(dir, Config.MIDLET_KEY_LAYOUT_FILE);
        Files.write(keypad.toPath(), new byte[]{1, 2});
        Files.write(new File(defaults, Config.MIDLET_KEY_LAYOUT_FILE).toPath(), new byte[]{3});
        ProfileModel game = ProfilesManager.loadGameConfig(dir, defaults);
        assertFalse(game.isNew);
        assertEquals(dir, game.dir);
        assertEquals(176, ProfilesManager.loadGameConfig(dir).screenWidth);
        assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(keypad.toPath()));
        File fresh = temp.newFolder("configs", "fresh");
        ProfilesManager.loadGameConfig(fresh, defaults);
        assertArrayEquals(new byte[]{3}, Files.readAllBytes(new File(fresh, Config.MIDLET_KEY_LAYOUT_FILE).toPath()));
    }

    @Test public void damagedPresetCannotReplaceAConfirmedGameOrSeedANewOne() throws Exception {
        File dir = temp.newFolder("configs", "game");
        File defaults = temp.newFolder("configs", "preset");
        File config = new File(dir, Config.MIDLET_CONFIG_FILE);
        File keypad = new File(dir, Config.MIDLET_KEY_LAYOUT_FILE);
        ProfilesManager.openGameConfig(dir);
        byte[] confirmed = Files.readAllBytes(config.toPath());
        Files.write(keypad.toPath(), new byte[]{1, 2});
        Profile preset = new Profile("preset") {
            @Override public File getDir() { return defaults; }
            @Override public File getConfig() { return new File(defaults, Config.MIDLET_CONFIG_FILE); }
            @Override public File getKeyLayout() { return new File(defaults, Config.MIDLET_KEY_LAYOUT_FILE); }
        };
        Files.write(preset.getConfig().toPath(), new byte[]{'{'});
        Files.write(preset.getKeyLayout().toPath(), new byte[]{3});
        assertThrows(IOException.class, () -> ProfilesManager.load(preset, dir.getPath(), true, true));
        assertArrayEquals(confirmed, Files.readAllBytes(config.toPath()));
        assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(keypad.toPath()));
        File fresh = temp.newFolder("configs", "fresh");
        assertThrows(IOException.class, () -> ProfilesManager.loadGameConfig(fresh, defaults));
        assertFalse(new File(fresh, Config.MIDLET_CONFIG_FILE).exists());
        assertFalse(new File(fresh, Config.MIDLET_KEY_LAYOUT_FILE).exists());
    }
}
