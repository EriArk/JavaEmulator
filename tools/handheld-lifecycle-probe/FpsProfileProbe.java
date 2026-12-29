// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

/** Optional companion for the existing host profile harness, separate from the lifecycle stand-ins. */
public final class FpsProfileProbe {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory(Path.of(args[0]), "profile-").resolve("configs");
        File game = Files.createDirectories(root.resolve("gp32-probe")).toFile();
        File javaGame = Files.createDirectories(root.resolve("java-probe")).toFile();
        Path saved = javaGame.toPath().resolve("config.json");
        Files.writeString(saved, "{\"ShowFps\":true,\"ScreenWidth\":176}");
        ProfileModel model = ProfilesManager.loadGameConfig(game);
        if (model.showFps || !ProfilesManager.loadGameConfig(javaGame).showFps)
            throw new AssertionError("Initial settings");
        DisplayPreview preview = new DisplayPreview(model, () -> {});
        ProfileModel draft = preview.draft();
        draft.showFps = true;
        preview.apply(draft);
        if (!model.showFps) throw new AssertionError("Preview");
        preview.undo();
        if (model.showFps) throw new AssertionError("Undo");
        for (boolean enabled : new boolean[]{true,false}) {
            draft.showFps = enabled;
            preview.apply(draft);
            if (!preview.keep() || ProfilesManager.loadGameConfig(game).showFps != enabled)
                throw new AssertionError("Keep " + enabled);
            if (!ProfilesManager.loadGameConfig(javaGame).showFps)
                throw new AssertionError("Existing Java preference");
        }
        System.out.println("PASS default off, preview, undo, keep and reload both ways, separate ShowFps=true");
    }
}
