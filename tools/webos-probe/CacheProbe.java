// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.webos;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Properties;

/** Generated content only. The second JVM opens the package left by the first. */
public final class CacheProbe {
    private static void inspect(String filename, String id) throws IOException {
        Properties info = new Properties();
        String actual = new WebOsLibrary().inspect(new WebOsGameActivity(), new File(filename), filename, info);
        assert actual.equals(id) && "IPK".equals(info.getProperty("format"));
    }

    private static void launch(String id) throws Exception {
        WebOsGameActivity activity = new WebOsGameActivity();
        String entry = activity.openGame(id);
        assert "/pages/play.html".equals(entry);
        try (InputStream in = activity.openResource(entry)) {
            assert "<title>Cache probe</title>".equals(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    public static void main(String[] args) throws Exception {
        String id = args[1];
        Path cache = Path.of("cache", "webos-apps", id);
        Path entry = cache.resolve("pages/play.html");
        Path manifest = cache.resolve("appinfo.json");
        Path game = Path.of("webos", "packages", id, "game.ipk");
        Path save = Path.of("webos", "data", id, "storage.json");
        String progress = "{\"level\":\"7\"}";
        if ("import".equals(args[0])) {
            inspect("sample.ipk", id);
            Files.createDirectories(game.getParent());
            Files.copy(Path.of("sample.ipk"), game);
            Files.createDirectories(save.getParent());
            Files.writeString(save, progress);
            launch(id);
            Files.delete(entry);
            System.out.println("PASS import and first launch, removed cached entry");
            return;
        }

        launch(id);
        Files.delete(manifest);
        inspect("sample.zip", id);
        launch(id);
        Files.writeString(manifest, "{");
        launch(id);

        Path witness = Files.writeString(cache.resolve("witness"), "warm");
        launch(id);
        assert Files.readString(witness).equals("warm") : "Healthy cache replaced";
        Files.delete(entry);
        Path held = Files.move(game, game.resolveSibling("held.ipk"));
        try {
            launch(id);
            throw new AssertionError("Launch succeeded without an entry or IPK");
        } catch (IOException expected) {
            assert Files.exists(witness) : "Old cache discarded before replacement was ready";
        }
        Files.move(held, game);
        launch(id);
        assert Files.mismatch(game, Path.of("sample.ipk")) == -1;
        assert progress.equals(Files.readString(save));
        try (var children = Files.list(cache.getParent())) {
            assert children.allMatch(cache::equals) : "Unexpected staging files";
        }
        System.out.println("PASS cold launch, ZIP reimport, broken manifest, warm reuse, failed repair and retry");
    }
}
