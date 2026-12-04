// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zune;

import android.content.res.AssetManager;
import android.os.SystemClock;
import android.view.MotionEvent;
import fi.iki.elonen.NanoHTTPD;
import java.io.*;
import java.util.*;

final class ZuneServer extends NanoHTTPD {
    private final AssetManager assets;
    private final File game, save;
    private final String prefix = "/" + UUID.randomUUID() + "/";
    private final int[] state = new int[12];
    private final int[] ids = {-1, -1};
    private final boolean[] tapped = new boolean[2];
    volatile boolean paused;
    volatile int speed = 100;
    private long deadline;
    ZuneServer(AssetManager assets, File game, File save) {
        super("127.0.0.1", 0);
        this.assets = assets;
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
        int finger = ids[0] == id ? 0 : ids[1] == id ? 1 : -1;
        if (finger < 0 && action == MotionEvent.ACTION_DOWN) {
            finger = ids[0] == -1 ? 0 : ids[1] == -1 ? 1 : -1;
            if (finger >= 0) ids[finger] = id;
        }
        if (finger < 0) return;
        int slot = 1 + 3 * finger;
        state[slot+1] = Math.round(x); state[slot+2] = Math.round(y);
        if (action == MotionEvent.ACTION_DOWN) state[slot] = 2;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (state[slot] == 2) tapped[finger] = true;
            else state[slot] = 1;
        }
    }
    private String poll() {
        long now = SystemClock.elapsedRealtimeNanos();
        long period = 100000000000L / (60 * Math.max(1, speed));
        long wait = Math.min(period, deadline - now);
        if (paused) SystemClock.sleep(30);
        else if (wait > 0) SystemClock.sleep(wait / 1000000L);
        deadline = Math.max(SystemClock.elapsedRealtimeNanos(), deadline) + period;
        synchronized (this) {
            state[7] = paused ? 1 : 0;
            String result = Arrays.toString(state);
            if (!paused) for (int i=0; i<2; i++) {
                int slot=1+i*3;
                if (state[slot] == 1) { state[slot]=0; ids[i]=-1; }
                else if (state[slot] == 2) { state[slot]=tapped[i] ? 1 : 3; tapped[i]=false; }
            }
            return result;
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
