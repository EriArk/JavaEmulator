// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.AudioTrack;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.SurfaceView;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;

/** Exercise the real Player with the host activity model from the WP7 compatibility check. */
public final class SaveProbe {
    private static final byte[] ORIGINAL = {9, 3, 7};

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static Path install(Path root, String source, String id) throws Exception {
        byte[] input = Files.readAllBytes(Paths.get(source));
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(input);
        check(id.equals(String.format("%064x", new BigInteger(1, digest))), "unexpected generated fixture");
        Path card = Files.createDirectory(root.resolve(id));
        Files.write(card.resolve("game.xap"), input);
        check(!Settings.hasOnlyWprData(card.toFile()), "fresh game");
        Path saved = Files.createDirectory(card.resolve("saved"));
        check(!Settings.hasOnlyWprData(card.toFile()), "empty WPR directory");
        Files.write(saved.resolve("existing"), ORIGINAL);
        check(Settings.hasOnlyWprData(card.toFile()), "WPR data");
        return card;
    }

    private static Player open(Path card) {
        Intent.game = card.resolve("game.xap").toFile();
        Player player = new Player();
        player.onCreate(null);
        check(AlertDialog.active == null, "dialog before resume");
        player.onResume();
        return player;
    }

    private static void output(int frames, int voices) {
        check(Canvas.count == frames && Long.getLong("abyssme.wp7.frames", 0L) == frames, "FPS");
        check(AudioTrack.live == voices, "voices");
    }

    private static void close(Player player) {
        player.onPause();
        player.onDestroy();
        check(AlertDialog.active == null && Handler.next == null && AudioTrack.live == 0, "shutdown");
    }

    private static void choice(Path card) throws Exception {
        Path save = card.resolve("portable-settings.bin");
        Player player = open(card);
        AlertDialog first = AlertDialog.active;
        player.onPause();
        check(AlertDialog.active == null, "dismiss on pause");
        player.onResume();
        first.start();
        first.back();
        check(AlertDialog.active != first && !player.isFinishing(), "stale choice");
        AlertDialog.active.cancel();
        check(player.isFinishing(), "cancel");
        close(player);
        player = open(card);
        AlertDialog.active.back();
        check(player.isFinishing(), "back");
        close(player);
        player = open(card);
        player.defer = true;
        AlertDialog.active.start();
        close(player);
        player.pending.run();
        output(0, 0);
        check(!Files.exists(save), "cancel or stale load created a save");

        player = open(card);
        player.onWindowFocusChanged(false);
        AlertDialog accepted = AlertDialog.active;
        accepted.start();
        accepted.start();
        accepted.cancel();
        output(0, 0);
        player.onWindowFocusChanged(true);
        output(1, 0);
        close(player);
        check(!Files.exists(save), "empty portable save");
        player = open(card);
        check(AlertDialog.active == null, "repeated prompt without a guest save");
        output(2, 0);
        close(player);
        check(Arrays.equals(ORIGINAL, Files.readAllBytes(card.resolve("saved/existing"))), "Tide Lights WPR");
    }

    private static void progress(Path card) throws Exception {
        Path save = card.resolve("portable-settings.bin");
        Player player = open(card);
        check(AlertDialog.active != null, "choice leaked across games");
        // Simulate a restore while the question is open. The player must read the restored beat.
        Settings restored = new Settings(card.toFile());
        restored.put("beat", 41);
        restored.save();
        byte[] before = Files.readAllBytes(save);
        AlertDialog.active.start();
        output(3, 1);
        check((Bitmap.last[0] >> 16 & 255) == 42 && Arrays.equals(before, Files.readAllBytes(save)), "restore");
        player.onPause();
        output(3, 0);
        check(Handler.next == null && Integer.valueOf(42).equals(new Settings(card.toFile()).get("beat")), "pause");
        player.onResume();
        output(4, 1);
        SurfaceView.active.onTouchEvent(new MotionEvent(MotionEvent.ACTION_DOWN, 0, 700, 100));
        System.now += 20000000L;
        Handler.once();
        check(player.isFinishing() && Handler.next == null, "guest exit");
        close(player);
        output(4, 0);
        check(Integer.valueOf(44).equals(new Settings(card.toFile()).get("beat")), "exit save");
        check(!Settings.hasOnlyWprData(card.toFile()), "portable settings present");
        check(Arrays.equals(ORIGINAL, Files.readAllBytes(card.resolve("saved/existing"))), "Meter WPR");
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createDirectory(Paths.get(args[0]));
        choice(install(root, args[1], "5b71034baf1d23c776367d493fc55c4eb500247169ea1d9ea3ea0c3636dbceff"));
        String meter = "e10a55c31d15bf677dc6b14e9e6aa2eec97779c657d6883c70817a9b98820dc3";
        Path broken = install(Files.createDirectory(root.resolve("unknown")), args[2], meter);
        Path invalid = Files.write(broken.resolve("portable-settings.bin"), ORIGINAL);
        Player rejected = open(broken);
        check(rejected.isFinishing() && AlertDialog.active == null, "unknown settings accepted");
        close(rejected);
        check(Arrays.equals(ORIGINAL, Files.readAllBytes(invalid)), "unknown settings changed");
        progress(install(root, args[2], meter));
        java.lang.System.out.println("WPR choice, cancel, back, stale callbacks, separate progress, FPS and audio OK");
    }
}
