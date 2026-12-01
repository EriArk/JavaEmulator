/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gnex;

import ru.playsoftware.j2meloader.handheld.HandheldWebDisplay;
import android.net.Uri;
import android.os.*;
import android.util.AtomicFile;
import android.view.*;
import android.webkit.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.*;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class GnexActivity extends HandheldActivity {
    private File game;
    private JSONObject options;
    private String origin, failure;
    private int width, height;
    private boolean done, stopped, paused;
    private HandheldWebDisplay display;
    private WebView web;
    private AtomicFile saves;
    private static boolean webInitialized;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id=getIntent().getStringExtra("installed");
            game=new GnexLibrary().installed(this,id);
            try (InputStream in=getAssets().open("gnex/profiles.json");
                    Scanner scanner=new Scanner(in, "UTF-8").useDelimiter("\\A")) {
                options=new JSONObject(scanner.next()).optJSONObject(id);
            }
            if (options==null) options=new JSONObject();
            boolean console="kpex".equals(options.optString("profile"));
            width=options.optInt("width",console ? 220 : 240);
            height=options.optInt("height",console ? 176 : 320);
            options.put("width",width).put("height",height);
            if (!new File(GnexLibrary.system(this),GnexLibrary.ROM).isFile())
                throw new IOException("Install the Kingston K-PEX 100 v2.12 ROM from the platform menu");
            origin="https://"+id.substring(0,32)+"."+id.substring(32)+".invalid";
            File data=new File(StoragePaths.library(this),"gnex/data/"+id);
            Files.createDirectories(data.toPath());
            saves=new AtomicFile(new File(data,"game-save.json"));
            prepareSession(new File(Config.getConfigsDir(),"gnex-"+id));
            startDisplay();
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | JSONException | RuntimeException e) { stopCore(); fail(e.toString()); }
    }
    private void startDisplay() throws IOException {
        if (!webInitialized) { WebView.setDataDirectorySuffix("gnex"); webInitialized=true; }
        display = new HandheldWebDisplay(this, "GVM / GNEX", width, height);
        web = display.web;
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r) {
                Uri uri=r.getUrl();
                try {
                    if (!"GET".equals(r.getMethod()) || !origin.equals(uri.getScheme()+"://"+uri.getEncodedAuthority()))
                        throw new FileNotFoundException();
                    return resource(uri.getPath());
                } catch (IOException | JSONException e) {
                    return new WebResourceResponse("text/plain","UTF-8",404,"Not found",Collections.emptyMap(),null);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onJsPrompt(WebView v,String url,String message,String value,JsPromptResult result) {
                if ((origin+"/player").equals(url)) {
                    if ("gnex-ready".equals(message)) web.post(()->{ pauseCore(paused); });
                    if ("gnex-save".equals(message)) store(value);
                    if ("gnex-error".equals(message)) failure=value;
                    if ("gnex-exit".equals(message)) done=true;
                }
                result.confirm(""); return true;
            }
        });
        display.show();
        web.loadUrl(origin+"/player");
    }
    private WebResourceResponse resource(String path) throws IOException, JSONException {
        InputStream data; String mime;
        if ("/player".equals(path)) { data=getAssets().open("gnex/player.html"); mime="text/html"; }
        else if ("/session.json".equals(path)) {
            JSONObject config=new JSONObject();
            if (saves.getBaseFile().isFile()) config.put("saves",new JSONObject(new String(saves.readFully(),StandardCharsets.UTF_8)));
            config.put("options", options);
            data=new ByteArrayInputStream(config.toString().getBytes(StandardCharsets.UTF_8)); mime="application/json";
        } else if ("/game.sgs".equals(path)) { data=new FileInputStream(game); mime="application/octet-stream"; }
        else if ("/firmware".equals(path) || "/engine/vendor/swerve/swv21brew.mod".equals(path)) {
            File file=new File(GnexLibrary.system(this), "/firmware".equals(path) ? GnexLibrary.ROM : GnexLibrary.SWERVE);
            data=new FileInputStream(file); mime="application/octet-stream";
        } else if (path!=null && (path.equals("/player.js") || path.equals("/worker.js") || path.equals("/local-assets.js") || path.equals("/vendor/fflate.js") || path.startsWith("/engine/"))
                && path.matches("/[a-zA-Z0-9_./-]+") && !path.contains("..")) {
            data=getAssets().open("gnex"+path);
            mime=path.endsWith(".wasm") ? "application/wasm" : "text/javascript";
        } else throw new FileNotFoundException();
        return new WebResourceResponse(mime,null,200,"OK",Collections.singletonMap("Cache-Control","no-store"),data);
    }
    private void store(String json) {
        FileOutputStream out=null;
        try {
            new JSONObject(json);
            out=saves.startWrite(); out.write(json.getBytes(StandardCharsets.UTF_8)); saves.finishWrite(out);
        } catch (IOException | JSONException e) {
            if (out!=null) saves.failWrite(out);
            failure="Cannot store game save";
        }
    }
    private void evaluate(String js) { if (web!=null && !stopped) web.evaluateJavascript(js,null); }
    @Override protected boolean supportsFastForward() { return false; }
    @Override protected void setSpeed(int percent) {}
    @Override protected void pauseCore(boolean paused) { this.paused=paused; evaluate("window.running && running("+!paused+")"); }
    @Override protected void stopCore() {
        stopped=true;
        if (display != null) { display.close(); display = null; web = null; }
    }
    @Override protected boolean frame(int[] pixels) { return display != null && display.frame(pixels); }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected String error() { return failure; }
    @Override protected boolean exited() { return done; }
    private void key(int key, boolean down) {
        String action;
        switch (key) {
            case KEY_UP: action="up"; break;
            case KEY_DOWN: action="down"; break;
            case KEY_LEFT: action="left"; break;
            case KEY_RIGHT: action="right"; break;
            case KEY_FIRE: action="a"; break;
            case KEY_SOFT_LEFT: action="f1"; break;
            case KEY_SOFT_RIGHT: action="f2"; break;
            case KEY_CLEAR: action="clear"; break;
            case KEY_SEND: action="send"; break;
            case KEY_END: action="end"; break;
            case '*': action="star"; break;
            case '#': action="hash"; break;
            default: if (key<'0'||key>'9') return; action="digit"+(char)key;
        }
        evaluate("window.button && button("+JSONObject.quote(action)+","+down+")");
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int key) { key(key,true); }
            public void repeat(int key) {}
            public void release(int key) { key(key,false); }
        };
    }
}
