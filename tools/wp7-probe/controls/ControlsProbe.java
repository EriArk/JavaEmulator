// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.util.SparseIntArray;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.widget.ImageButton;
import io.github.eriark.abyssme.wp7.Wp7Controls;
import io.github.eriark.abyssme.wp7.runtime.Player;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.input.TouchDeck;

import static android.view.KeyEvent.*;
import static javax.microedition.lcdui.Canvas.KEY_FIRE;

/** Runs Wp7Controls against a stand-in Player and generated game settings. */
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

    private boolean key(int action, int key, int repeat) {
        return player.getWindow().getCallback().dispatchKeyEvent(new KeyEvent(action, key, repeat));
    }

    private void tap(int button) {
        key(ACTION_DOWN, button, 0);
        key(ACTION_UP, button, 0);
    }

    private GameMenuDialog menu() {
        GameMenuDialog popup = player.popup;
        require(popup != null && popup.isShowing() && popup.edge, "missing edge panel");
        require(player.getString(R.string.game_menu_title).equals(popup.page), "wrong menu page");
        return popup;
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
        tap(KEYCODE_MENU);
        expect(DOWN, UP);
        GameMenuDialog popup = menu();
        popup.select(R.string.game_controller_mapping);
        bind(popup.mapping, X, true);
        popup.save.run();
        popup.dismiss();
        key(ACTION_UP, B, 0);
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
        tap(KEYCODE_MENU);
        GameMenuDialog popup = menu();
        popup.select(R.string.PREF_SHOW_FPS);
        require(FpsCounter.enabled && !popup.isShowing(), "FPS toggle or dismissal");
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
        tap(KEYCODE_BACK);
        menu().select(R.string.PREF_SHOW_FPS);
        require(!FpsCounter.enabled && !ProfilesManager.loadGameConfig(game).showFps, "FPS still enabled");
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

    private void diagonal() throws Exception {
        defaults(ControllerInput.DPAD_UR);
        open();
        require(key(ACTION_DOWN, KEYCODE_DPAD_UP, 0), "up not routed");
        expect();
        require(key(ACTION_DOWN, KEYCODE_DPAD_RIGHT, 0), "right not routed");
        expect(DOWN);
        key(ACTION_DOWN, KEYCODE_DPAD_RIGHT, 1);
        expect();
        key(ACTION_UP, KEYCODE_DPAD_UP, 0);
        expect(UP);
        key(ACTION_UP, KEYCODE_DPAD_RIGHT, 0);
        expect();
    }

    private void motion(int source, int action, float x, boolean handled) {
        MotionEvent event = MotionEvent.axisEvent(source, action, MotionEvent.AXIS_X, x);
        int before = player.window.forwardedMotion;
        boolean result = player.getWindow().getCallback().dispatchGenericMotionEvent(event);
        require(result == handled && player.window.forwardedMotion == before + (handled ? 0 : 1),
                "motion source=" + source + " action=" + action + " x=" + x + " returned " + result
                        + ", forwarded " + (player.window.forwardedMotion - before));
    }

    private void stick(float x) {
        motion(InputDevice.SOURCE_JOYSTICK, MotionEvent.ACTION_MOVE, x, true);
    }

    private void joystick() throws Exception {
        defaults(ControllerInput.STICK_RIGHT);
        open();
        tap(KEYCODE_MENU);
        GameMenuDialog popup = menu();
        popup.select(R.string.game_controller_mapping);
        require(popup.mapping.controllerTouchZones == null, "joystick case requires absent zones");
        popup.dismiss();
        motion(InputDevice.SOURCE_JOYSTICK, MotionEvent.ACTION_CANCEL, 1, false);
        motion(InputDevice.SOURCE_TOUCHSCREEN, MotionEvent.ACTION_MOVE, 1, false);
        expect();
        stick(-1);
        expect();
        stick(.8f);
        expect(DOWN);
        stick(.9f);
        expect();
        stick(0);
        expect(UP);
    }

    private void checkShortcut(int theme, int opacity) {
        ImageButton button = player.root.menu;
        require(button.id == R.id.game_menu_button && button.icon == R.drawable.ic_baseline_tune_24, "shortcut");
        require(player.getString(R.string.game_menu_title).equals(button.description)
                && button.description.equals(button.tooltip), "shortcut label");
        require(player.applied && (theme + "/" + R.drawable.bg_touch_shortcut).equals(button.background)
                && button.tint.color == 100 * theme + R.color.text_primary, "shortcut palette");
        require(button.alpha == opacity / 100f, "shortcut opacity");
    }

    private void shortcut() throws Exception {
        ProfileModel p = ProfilesManager.loadGameConfig(game);
        p.touchTheme = TouchDeck.THEME_DARK;
        p.gameShortcutOpacity = 40;
        require(ProfilesManager.saveConfig(p), "save dark shortcut");
        open();
        checkShortcut(TouchDeck.THEME_DARK, 40);
        controls.onActivityPaused(player);
        p.touchTheme = TouchDeck.THEME_LIGHT;
        p.gameShortcutOpacity = 75;
        require(ProfilesManager.saveConfig(p), "save light shortcut");
        controls.onActivityResumed(player);
        checkShortcut(TouchDeck.THEME_LIGHT, 75);
        player.root.menu.performClick();
        GameMenuDialog popup = menu();
        tap(KEYCODE_MENU);
        require(menu() == popup, "duplicate menu");
        popup.select(R.string.system_back_library);
        require(player.finished, "return to library");
        controls.onActivityDestroyed(player);
        require(!popup.isShowing(), "menu survived destruction");
    }

    private void zoneEditor() throws Exception {
        open();
        tap(KEYCODE_MENU);
        GameMenuDialog old = menu();
        old.select(R.string.controller_touch_zones);
        old.dismiss();
        tap(KEYCODE_BACK);
        GameMenuDialog current = menu();
        PixelCopy.complete(PixelCopy.SUCCESS);
        require(old.zones == null && current.zones == null, "late capture opened an editor");
        current.select(R.string.controller_touch_zones);
        PixelCopy.complete(PixelCopy.SUCCESS);
        require(current.zones != null && current.frame != null, "missing zone editor or frame");
        current.zones.controllerTouchZones = new HashMap<>();
        current.zones.controllerTouchZones.put(X, new float[]{.25f, .75f, .2f});
        current.save.run();
        current.dismiss();
        tap(X);
        expect("0/1/0@200,359", "1/1/0@200,359");
        require(ProfilesManager.loadGameConfig(game).controllerTouchZones.containsKey(X), "zone not saved");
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
        check("diagonal", ControlsProbe::diagonal);
        check("joystick", ControlsProbe::joystick);
        check("shortcut", ControlsProbe::shortcut);
        check("zone editor", ControlsProbe::zoneEditor);
        if (failures != 0) throw new AssertionError(failures + " failures");
    }
}
