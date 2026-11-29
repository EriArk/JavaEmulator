/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.picopad;

import android.os.SystemClock;
import android.webkit.JsPromptResult;
import io.github.eriark.abyssme.thumby.ThumbyColorActivity;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static javax.microedition.lcdui.Canvas.*;

public final class PicoActivity extends ThumbyColorActivity {
    private final Object input = new Object();
    private int held, pressed, speedPercent = 100;
    private boolean suspended, stopped;
    private long frames;
    private PicoSpeaker speaker;
    @Override protected String openGame(String id) throws IOException, org.json.JSONException {
        String entry = super.openGame(id);
        speaker = new PicoSpeaker(getAssets());
        return entry;
    }
    @Override protected String engine() { return "picopad"; }
    @Override protected String extraScript() { return "<script>window.picoBoard=true;</script>"; }
    @Override protected String platformTitle() { return "PicoPad"; }
    @Override protected int[][] sizes() { return new int[][]{{320, 240}}; }
    @Override protected long presentedFrames() { return frames; }

    @Override protected void key(int code, boolean down) {
        int bit;
        switch (code) {
            case KEY_UP: bit = 1; break;
            case KEY_DOWN: bit = 2; break;
            case KEY_LEFT: bit = 4; break;
            case KEY_RIGHT: bit = 8; break;
            case KEY_FIRE: bit = 16; break;
            case KEY_SOFT_RIGHT: bit = 32; break;
            case '3': bit = 64; break;
            case '1': bit = 128; break;
            default: return;
        }
        synchronized (input) {
            if (down && !suspended) { pressed |= bit & ~held; held |= bit; }
            else held &= ~bit;
        }
    }

    @Override protected void setSpeed(int percent) {
        synchronized (input) { speedPercent = percent; }
        super.setSpeed(percent);
    }
    @Override protected void pauseCore(boolean value) {
        synchronized (input) {
            suspended = value;
            if (value) { held = 0; pressed = 0; }
            input.notifyAll();
        }
        if (speaker != null) speaker.pause(value);
        super.pauseCore(value);
    }
    @Override protected void closeGame() {
        synchronized (input) { stopped = true; input.notifyAll(); }
        if (speaker != null) { speaker.close(); speaker = null; }
        super.closeGame();
    }

    // A worker running a blocking Python game polls this once per presented frame.
    // Waiting here also freezes guest execution while Android displays its game menu.
    @Override protected InputStream openResource(String path) throws IOException {
        if (path.equals("/controls")) {
            synchronized (input) {
                long before = SystemClock.elapsedRealtime();
                while (suspended && !stopped) {
                    try { input.wait(); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException(e); }
                }
                if (stopped) throw new IOException("Session closed");
                String state = (held | pressed) + " " + speedPercent + " " + (SystemClock.elapsedRealtime() - before);
                pressed = 0;
                return new ByteArrayInputStream(state.getBytes(StandardCharsets.US_ASCII));
            }
        }
        if (path.equals("/index.html") || path.equals("/worker.js")
                || path.equals("/support.json") || path.matches("/support/[a-z0-9_]+\\.py")
                || path.equals("/board.py") || path.startsWith("/pico-vm.") || path.matches("/sfx_[a-z]+\\.mp3"))
            return getAssets().open("picopad" + path);
        return super.openResource(path);
    }
    @Override protected boolean gamePrompt(String name, String value, JsPromptResult result) {
        if (name.equals("pico-presented")) frames++;
        else if (name.equals("picopad-sfx") && speaker != null) speaker.effect(value);
        else if (name.equals("picopad-tone") && speaker != null) {
            try {
                org.json.JSONArray tone = new org.json.JSONArray(value);
                speaker.tone(tone.getDouble(0), tone.getDouble(1), tone.optDouble(2, .3));
            } catch (org.json.JSONException e) { result.confirm(""); return true; }
        } else return super.gamePrompt(name, value, result);
        result.confirm("ok");
        return true;
    }
}
