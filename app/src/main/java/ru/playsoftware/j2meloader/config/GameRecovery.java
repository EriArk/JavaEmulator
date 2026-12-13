// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import java.io.File;
import java.util.function.Consumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** A conservative Java ME relaunch. Keep the confirmed input profile, links and saves. */
public final class GameRecovery {
    private GameRecovery() {}

    private static File game(ProfileModel profile) {
        if (profile == null || profile.dir == null) return null;
        File root = SharedProfiles.root(profile);
        if (root == null) return null;
        File app = new File(root, "converted/" + profile.dir.getName());
        return app.isDirectory() && JavaScreen.standard(app) ? app : null;
    }

    public static boolean available(ProfileModel profile) { return game(profile) != null; }

    static ProfileModel recommended(ProfileModel current) {
        // A failing trial must never become the basis of a recovery attempt.
        ProfileModel saved = current.previewBaseline == null ? current : current.previewBaseline;
        ProfileModel trial = ProfilesManager.copy(saved);
        int[] size = JavaScreen.valid(saved.detectedScreenWidth, saved.detectedScreenHeight)
                ? new int[]{saved.detectedScreenWidth, saved.detectedScreenHeight}
                : JavaScreen.fallback(saved, game(saved));
        trial.screenWidth = size[0];
        trial.screenHeight = size[1];
        GamePresets.phone(trial, GamePresets.automaticPhone(saved));
        ProfileModel defaults = new ProfileModel(null);
        trial.orientation = defaults.orientation;
        trial.screenRotation = 0;
        trial.screenScaleType = defaults.screenScaleType;
        trial.screenScaleRatio = defaults.screenScaleRatio;
        trial.screenGravity = defaults.screenGravity;
        trial.screenKeepAspectRatio = true;
        trial.screenScaleToFit = true;
        trial.graphicsMode = defaults.graphicsMode;
        trial.immediateMode = false;
        trial.parallelRedrawScreen = false;
        trial.retroShader = 0;
        trial.shader = null;
        trial.screenEffect = 0;
        trial.fsrUpscaling = false;
        trial.frameInterpolation = false;
        return trial;
    }

    public static void offer(GameMenuDialog menu, ProfileModel current, Consumer<ProfileModel> start, Runnable back) {
        if (!available(current)) return;
        menu.action(menu.text(R.string.recovery_try), android.R.drawable.ic_menu_rotate, () -> {
            ProfileModel trial = recommended(current);
            menu.confirmationPage(menu.text(R.string.game_settings_title));
            menu.message(trial.compatibilityProfile + " · " + JavaScreen.size(trial.screenWidth, trial.screenHeight));
            menu.message(menu.text(R.string.recovery_explain));
            menu.primaryAction(menu.text(R.string.game_try_in_game), android.R.drawable.ic_media_play,
                    () -> start.accept(trial));
            menu.action(menu.text(R.string.game_cancel), android.R.drawable.ic_menu_close_clear_cancel, back);
            menu.setBackAction(back);
        });
    }
}
