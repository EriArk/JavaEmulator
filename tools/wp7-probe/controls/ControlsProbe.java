// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.app.AlertDialog;
import android.util.SparseIntArray;
import android.view.KeyEvent;
import io.github.eriark.abyssme.wp7.Wp7Controls;
import io.github.eriark.abyssme.wp7.runtime.Player;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

import static android.view.KeyEvent.*;
import static javax.microedition.lcdui.Canvas.KEY_FIRE;

/** Calls the production Player lifecycle and window callback with generated game settings. */
public final class ControlsProbe {
    private static final int A = KEYCODE_BUTTON_A, B = KEYCODE_BUTTON_B, X = KEYCODE_BUTTON_X;
    private static final String DOWN = "0/1/0@400,240", UP = "1/1/0@400,240";
    private final File root, game;
    private final Wp7Controls controls = new Wp7Controls();
    private Player player;

    private ControlsProbe() throws Exception {
        root = Files.createTempDirectory("wp7-controls-").toFile();
        Config.root = root.getPath();
        Config.configs = new File(root, "configs").getPath();
        Config.profiles = new File(root, "templates").getPath();
        game = new File(Config.configs, "wp7-" + "a".repeat(64));
    }

    private void open() {
        player = new Player();
        controls.onActivityCreated(player, null);
        require(!player.finished, "player closed");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void key(int action, int key, int repeat) {
        player.getWindow().getCallback().dispatchKeyEvent(new KeyEvent(action, key, repeat));
    }

    private void tap(int button) {
        key(ACTION_DOWN, button, 0);
        key(ACTION_UP, button, 0);
    }

    private void expect(String... events) {
        List<String> actual = player.root.surface.events;
        require(actual.equals(Arrays.asList(events)), "expected " + Arrays.toString(events) + ", got " + actual);
        actual.clear();
    }

    private static void bind(ProfileModel p, int button, boolean unbindA) {
        SparseIntArray bindings = new SparseIntArray();
        bindings.put(button, KEY_FIRE);
        if (unbindA) bindings.put(A, ControllerInput.UNBOUND);
        p.ensureKeyMappingProfiles();
        p.keyMappingProfiles.add(new ProfileModel.KeyMappingProfile("WP7", bindings));
        p.setActiveKeyMappingProfile(p.keyMappingProfiles.size() - 1);
    }

    private void defaults(int button) throws Exception {
        ProfileModel p = new ProfileModel();
        bind(p, button, false);
        SharedProfiles.Catalog c = new SharedProfiles.Catalog();
        c.defaults = SharedProfiles.PHYSICAL.values(p);
        SharedProfiles.PHYSICAL.write(root, c);
    }

    private void fresh() throws Exception {
        require(ProfilesManager.loadGameConfig(game).getActiveKeyMappings() == null, "stock overrides");
        open();
        tap(A);
        expect(DOWN, UP);
        tap(B);
        tap(KEYCODE_DPAD_UP);
        expect();
        require(!new File(game, Config.MIDLET_CONFIG_FILE).exists(), "eager config write");
    }

    private void inherited() throws Exception {
        defaults(B);
        open();
        tap(B);
        tap(A);
        expect(DOWN, UP, DOWN, UP);
    }

    private void local() throws Exception {
        defaults(B);
        ProfileModel p = ProfilesManager.loadGameConfig(game);
        bind(p, X, true);
        require(ProfilesManager.saveConfig(p), "save game");
        open();
        tap(A);
        tap(B);
        expect();
        tap(X);
        expect(DOWN, UP);
        require(SharedProfiles.PHYSICAL.read(root).defaults.size() > 0, "lost shared default");
    }

    private void editor() throws Exception {
        defaults(B);
        open();
        key(ACTION_DOWN, B, 0);
        GameMenuDialog.edit = (p, done) -> { bind(p, X, true); done.run(); };
        AlertDialog.choice = 2;
        tap(KEYCODE_MENU);
        key(ACTION_UP, B, 0);
        expect(DOWN, UP);
        tap(A);
        tap(B);
        expect();
        tap(X);
        expect(DOWN, UP);
        controls.onActivityPaused(player);
        controls.onActivityDestroyed(player);
        open();
        tap(A);
        tap(X);
        expect(DOWN, UP);
        require(ProfilesManager.loadGameConfig(game).getActiveKeyMappings().get(A) == ControllerInput.UNBOUND,
                "explicit unbind lost on reload");
    }

    private void resume() throws Exception {
        defaults(B);
        open();
        AlertDialog.choice = 0;
        tap(KEYCODE_MENU);
        require(FpsCounter.enabled, "FPS toggle");
        key(ACTION_DOWN, B, 0);
        controls.onActivityPaused(player);
        expect(DOWN, UP);
        require(!FpsCounter.enabled, "FPS active while paused");
        defaults(X);
        controls.onActivityResumed(player);
        require(FpsCounter.enabled, "FPS choice lost");
        key(ACTION_UP, B, 0);
        tap(B);
        expect();
        tap(X);
        expect(DOWN, UP);
    }

    private void held() throws Exception {
        defaults(B);
        open();
        key(ACTION_DOWN, A, 0);
        key(ACTION_DOWN, A, 1);
        key(ACTION_DOWN, B, 0);
        key(ACTION_UP, A, 0);
        expect(DOWN);
        key(ACTION_UP, B, 3);
        expect(UP);
        tap(A);
        expect(DOWN, UP);
    }

    private void zone() throws Exception {
        defaults(B);
        ProfileModel p = ProfilesManager.loadGameConfig(game);
        p.controllerTouchZones = new HashMap<>();
        p.controllerTouchZones.put(A, new float[]{.25f, .75f, .2f});
        require(ProfilesManager.saveConfig(p), "save zone");
        open();
        key(ACTION_DOWN, A, 0);
        key(ACTION_DOWN, B, 0);
        key(ACTION_UP, B, 0);
        key(ACTION_UP, A, 0);
        expect("0/1/0@200,359", "5/2/1@400,240", "6/2/1@400,240", "1/1/0@200,359");
    }

    private interface Case { void run(ControlsProbe test) throws Exception; }
    private static int failures;

    private static void check(String name, Case test) {
        try {
            test.run(new ControlsProbe());
            System.out.println("PASS " + name);
        } catch (Exception | AssertionError e) {
            failures++;
            System.out.println("FAIL " + name + " " + e + " at " + e.getStackTrace()[0]);
        }
    }

    public static void main(String[] args) {
        check("fresh", ControlsProbe::fresh);
        check("shared", ControlsProbe::inherited);
        check("game", ControlsProbe::local);
        check("editor", ControlsProbe::editor);
        check("resume", ControlsProbe::resume);
        check("held", ControlsProbe::held);
        check("zone", ControlsProbe::zone);
        if (failures != 0) throw new AssertionError(failures + " failures");
    }
}
