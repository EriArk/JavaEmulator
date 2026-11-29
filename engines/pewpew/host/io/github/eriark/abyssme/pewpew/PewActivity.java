/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.pewpew;

import io.github.eriark.abyssme.thumby.ThumbyColorActivity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import java.io.*;
import static javax.microedition.lcdui.Canvas.*;

public final class PewActivity extends ThumbyColorActivity {
    // Games commonly refresh their LED matrix four to six times per second.
    @Override protected int artworkWarmupFrames() { return 8; }
    private ProfileModel profile;
    private long frames;
    @Override protected long presentedFrames() { return frames; }
    @Override protected boolean gamePrompt(String name, String value, android.webkit.JsPromptResult result) {
        if (!name.equals("pew-presented")) return super.gamePrompt(name,value,result);
        frames++;
        result.confirm("ok");
        return true;
    }
    @Override protected String engine() { return "pewpew"; }
    @Override protected String platformTitle() { return "PewPew / Lite"; }
    @Override protected void configureProfile(ProfileModel model) { profile = model; }
    @Override protected void setSpeed(int percent) {
        super.setSpeed(percent);
        if (profile != null) evaluate("window.pewStandalone?.(" + profile.pewStandalone + ")");
    }
    @Override protected String extraScript() {
        return "<script>window.pewBoard='" + (profile.pewStandalone ? "standalone" : "lite") + "';</script>";
    }
    @Override protected InputStream openResource(String path) throws IOException {
        if (path.equals("/pew.py") || path.equals("/pew.js")) return getAssets().open("pewpew" + path);
        return super.openResource(path);
    }
    @Override protected void key(int code, boolean down) {
        int mask;
        switch (code) {
            case KEY_FIRE: mask = 1; break;
            case KEY_DOWN: mask = 2; break;
            case KEY_LEFT: mask = 4; break;
            case KEY_RIGHT: mask = 8; break;
            case KEY_UP: mask = 16; break;
            case KEY_SOFT_RIGHT: mask = 32; break;
            default: return;
        }
        evaluate("window.colorKey?.(" + mask + "," + down + ")");
    }
}
