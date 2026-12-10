// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zune;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.AssetManager;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.util.*;

final class ZuneServer extends NanoHTTPD {
    private final Context context;
    private final AssetManager assets;
    private final File game, save;
    private final String prefix = "/" + UUID.randomUUID() + "/";
    private final int[] state = new int[15];
    private final ZuneTouches touches = new ZuneTouches();
    private volatile boolean paused;
    volatile int speed = 100;
    private long deadline;
    private long nextBatteryRead;
    ZuneServer(Context context, File game, File save) {
        super("127.0.0.1", 0);
        this.context = context.getApplicationContext();
        this.assets = this.context.getAssets();
        this.game = game;
        this.save = save;
    }
    String page() { return "http://127.0.0.1:" + getListeningPort() + prefix; }
    synchronized void button(int mask, boolean down) {
        if (down) state[0] |= mask;
        else state[0] &= ~mask;
    }
    synchronized void tilt(float x, float y, float z) {
        state[8] = Math.round(x * 1000); state[9] = Math.round(y * 1000); state[10] = Math.round(z * 1000);
    }
    synchronized void touch(int id, int action, float x, float y) {
        if (paused) return;
        if (action == MotionEvent.ACTION_CANCEL) touches.cancel();
        else if (action == MotionEvent.ACTION_DOWN) touches.down(id, Math.round(x), Math.round(y));
        else if (action == MotionEvent.ACTION_UP) touches.up(id, Math.round(x), Math.round(y));
        else if (action == MotionEvent.ACTION_MOVE) touches.move(id, Math.round(x), Math.round(y));
    }
    synchronized void pause(boolean value) {
        if (value && !paused) touches.cancel();
        paused = value;
    }
    private void sampleBattery(long now) {
        if (now < nextBatteryRead) return;
        nextBatteryRead = now + 30_000_000_000L;
        Intent info = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = info == null ? -1 : info.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = info == null ? -1 : info.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int status = info == null ? -1 : info.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        state[13] = level < 0 || scale <= 0 ? -1 : Math.min(100, Math.round(level * 100f / scale));
        state[14] = status == BatteryManager.BATTERY_STATUS_CHARGING ? 1 : 0;
    }
    private String poll() {
        long now = SystemClock.elapsedRealtimeNanos();
        long period = 100000000000L / (60 * Math.max(1, speed));
        long wait = Math.min(period, deadline - now);
        if (paused) SystemClock.sleep(30);
        else if (wait > 0) SystemClock.sleep(wait / 1000000L);
        deadline = Math.max(SystemClock.elapsedRealtimeNanos(), deadline) + period;
        synchronized (this) {
            sampleBattery(now);
            state[7] = paused ? 1 : 0;
            if (!paused) touches.snapshot(state);
            return Arrays.toString(state);
        }
    }
    @Override public Response serve(IHTTPSession request) {
        String path = request.getUri();
        if (request.getMethod() != Method.GET || !path.startsWith(prefix))
            return newFixedLengthResponse(Response.Status.NOT_FOUND,"text/plain","");
        path = path.substring(prefix.length());
        try {
            Response r;
            if (path.equals("input")) r = newFixedLengthResponse(Response.Status.OK,"application/json",poll());
            else if (path.equals("saved") && !save.isFile()) r = newFixedLengthResponse(Response.Status.OK,"application/json","{}");
            else if (path.equals("game") || path.equals("saved")) {
                File f = path.equals("game") ? game : save;
                r = newFixedLengthResponse(Response.Status.OK, "application/octet-stream",new FileInputStream(f),f.length());
            } else {
                if (path.isEmpty()) path="player.html";
                if (!path.matches("(?:_framework/)?[A-Za-z0-9_-][.A-Za-z0-9_-]*")) throw new FileNotFoundException();
                String mime=path.endsWith(".html") ? "text/html" : path.endsWith(".wasm") ? "application/wasm" :
                        path.endsWith(".json") ? "application/json" : "text/javascript";
                String asset = path.startsWith("_framework/") ? path.substring(1) : path;
                r=newChunkedResponse(Response.Status.OK,mime,assets.open("zune/"+asset));
            }
            r.addHeader("Cache-Control","no-store");
            r.addHeader("Referrer-Policy","no-referrer");
            r.addHeader("Content-Security-Policy","default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; style-src 'unsafe-inline'; connect-src 'self'; object-src 'none'; frame-ancestors 'none'");
            return r;
        } catch(IOException e) { return newFixedLengthResponse(Response.Status.NOT_FOUND,"text/plain","Missing game resource"); }
    }
}
