// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioTrack;
import android.os.Handler;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Run the portable Player against the host activity model and the generated 20 ms Meter game. */
public final class LifecycleProbe {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void await(CountDownLatch latch) {
        try {
            check(latch.await(60, TimeUnit.SECONDS), "missing output or cancellation");
        } catch (InterruptedException error) {
            throw new AssertionError(error);
        }
    }

    private static void posted(int posts) {
        check(SurfaceHolder.posts == posts && Long.getLong("abyssme.wp7.frames", 0L) == posts, "FPS source " + posts);
    }

    private static void output(int beat, int posts) {
        check((Bitmap.last[0] >> 16 & 255) == beat, "presented beat " + beat);
        posted(posts);
    }

    private static int saved() throws IOException {
        return (Integer) new Settings(Intent.game.getParentFile()).get("beat");
    }

    private static void tick(int ms) {
        System.now += ms * 1000000L;
        Handler.once();
    }

    private static void suspendDuringTick(int ms, Consumer<Runnable> hook, Runnable suspend) throws Exception {
        CountDownLatch started = new CountDownLatch(1), cancelled = new CountDownLatch(1);
        hook.accept(() -> {
            started.countDown();
            await(cancelled);
        });
        // Player clears playing and withdraws the tick before waiting for the session lock.
        Handler.onRemove = cancelled::countDown;
        FutureTask<Void> worker = new FutureTask<>(() -> tick(ms), null);
        new Thread(worker, "Meter tick").start();
        await(started);
        suspend.run();
        worker.get();
        Handler.onRemove = null;
        hook.accept(null);
    }

    private static void interruptSound(String reason, int post, Runnable suspend, Runnable resume) throws Exception {
        int beat = 2 * post - 1;
        output(beat, post);
        check(AudioTrack.live == 1 && Handler.delay == 20, "initial playback");
        suspendDuringTick(80, hook -> AudioTrack.onWrite = hook, suspend);
        int saved = saved();
        java.lang.System.out.println(reason + " saved=" + saved + " plays=" + AudioTrack.plays +
                " releases=" + AudioTrack.releases + " posts=" + SurfaceHolder.posts);
        output(beat, post);
        check(saved == beat + 1, "extra updates after " + reason);
        check(AudioTrack.plays == post, "started a cancelled sound");
        check(AudioTrack.writes == 2 * post && AudioTrack.releases == AudioTrack.writes &&
                AudioTrack.live == 0 && Handler.next == null, "suspended resources");
        System.now += 10000000000L;
        resume.run();
        output(beat + 2, post + 1);
    }

    private static void frames(Player player, SurfaceView surface) throws Exception {
        output(1, 1);
        // A cancelled exit tap must not reach the next Update.
        surface.onTouchEvent(new MotionEvent(MotionEvent.ACTION_DOWN, 0, 700, 100));
        surface.onTouchEvent(new MotionEvent(MotionEvent.ACTION_CANCEL, 0, 700, 100));
        tick(19);
        output(1, 1);
        check(Handler.delay == 1, "early wake");
        tick(1);
        for (int i = 1; i < 50; i++) tick(20);
        output(51, 51);
        tick(80);
        output(55, 52);

        Runnable stale = Handler.next;
        suspendDuringTick(20, hook -> Bitmap.onCopy = hook, player::onPause);
        java.lang.System.out.println("copy at pause saved=" + saved() + " posts=" + SurfaceHolder.posts +
                " FPS source=" + Long.getLong("abyssme.wp7.frames"));
        posted(52);
        System.now += 10000000000L;
        stale.run();
        posted(52);
        check(saved() == 56 && AudioTrack.live == 0 && Handler.next == null, "stale tick");
        player.onResume();
        output(57, 53);
        SurfaceHolder.available = false;
        tick(20);
        posted(53);
        SurfaceHolder.available = true;
        tick(20);
        output(59, 54);
        java.lang.System.out.println("50 posts in 1000 simulated ms, catch-up, cancel, resume and refused canvas OK");
    }

    public static void main(String[] args) throws Exception {
        Intent.game = new File(args[0]);
        Player player = new Player();
        player.onCreate(null);
        player.onResume();
        try {
            SurfaceView surface = SurfaceView.active;
            if ("audio".equals(args[1])) {
                interruptSound("focus loss", 1, () -> player.onWindowFocusChanged(false),
                        () -> player.onWindowFocusChanged(true));
                interruptSound("pause", 2, player::onPause, player::onResume);
                interruptSound("surface loss", 3, () -> player.surfaceDestroyed(surface.getHolder()),
                        () -> player.surfaceCreated(surface.getHolder()));
            } else if ("frames".equals(args[1])) {
                frames(player, surface);
            } else throw new IllegalArgumentException("Use audio or frames");
            check(!player.isFinishing(), "unexpected exit");
        } finally {
            player.onPause();
            player.onDestroy();
        }
        check(AudioTrack.releases == AudioTrack.writes && AudioTrack.live == 0 && Handler.next == null, "shutdown");
    }
}
