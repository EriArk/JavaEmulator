/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.flash;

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

public class FlashGameActivity extends HandheldActivity {
    protected FlashLibrary.Installed game;
    private String origin, failure;
    private int width, height;
    private boolean done, stopped, paused;
    private int speed=100;
    private HandheldWebDisplay display;
    private WebView web;
    private boolean directWebGL;
    private AtomicFile saves;
    private static boolean webInitialized;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id=getIntent().getStringExtra("installed");
            game=library().installed(this,id);
            width=Integer.parseInt(game.info.getProperty("width"));
            height=Integer.parseInt(game.info.getProperty("height"));
            origin="https://"+id.substring(0,32)+"."+id.substring(32)+".invalid";
            File data=new File(StoragePaths.library(this),engine()+"/data/"+id);
            Files.createDirectories(data.toPath());
            saves=new AtomicFile(new File(data,"shared-objects.json"));
            prepareSession(new File(Config.getConfigsDir(),engine()+"-"+id));
            if (desktop()) usePlatformControls("adobeflash");
            startDisplay();
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | RuntimeException e) { stopCore(); fail(e.toString()); }
    }
    private boolean desktop() { return game != null && "adobeflash".equals(game.info.getProperty("controlLayout")); }
    protected String engine() { return "flash"; }
    protected String displayName() { return "Flash movie"; }
    protected FlashLibrary library() { return new FlashLibrary(); }
    protected void configureMovie(JSONObject config) throws JSONException {
        config.put("desktop", desktop());
        config.put("directWebGL", directWebGL);
        config.put("url","/game/"+Uri.encode(game.info.getProperty("entry"),"/"));
    }
    protected InputStream openResource(String path) throws IOException {
        if (path != null && path.startsWith("/game/")) return game.open(path.substring(6));
        throw new FileNotFoundException();
    }
    private void startDisplay() throws IOException {
        if (!webInitialized) { WebView.setDataDirectorySuffix(engine()); webInitialized=true; }
        display = new HandheldWebDisplay(this, displayName(), width, height);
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
                    if (!origin.equals(uri.getScheme()+"://"+uri.getEncodedAuthority()) && desktop()
                            && ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())))
                        v.post(() -> evaluate("window.externalAsset && externalAsset()"));
                    if (!"GET".equals(r.getMethod()) || !origin.equals(uri.getScheme()+"://"+uri.getEncodedAuthority()))
                        throw new FileNotFoundException();
                    return resource(uri.getPath());
                } catch (IOException | JSONException e) {
                    return new WebResourceResponse("text/plain","UTF-8",404,"Not found",Collections.emptyMap(),null);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage entry) {
                String message = entry.message();
                // A wgpu shader validation panic poisons the WASM instance. Reload
                // its page once with the direct GL backend and the same save data.
                if (!directWebGL && !stopped && desktop()
                        && entry.sourceId() != null && entry.sourceId().startsWith(origin + "/engine/")
                        && message.contains("panicked at") && message.contains("/wgpu")) {
                    directWebGL = true;
                    web.post(() -> {
                        if (!stopped && web != null) { failure = null; web.reload(); }
                    });
                }
                return super.onConsoleMessage(entry);
            }
            @Override public boolean onJsPrompt(WebView v,String url,String message,String value,JsPromptResult result) {
                if ((origin+"/player").equals(url)) {
                    if ("flash-ready".equals(message)) web.post(() -> {
                        if (value != null && value.matches("[0-9]{1,3}(\\.[0-9]{1,8})?")) setMovieRate(value);
                        setSpeed(speed);
                        pauseCore(paused);
                    });
                    if ("flash-save".equals(message)) store(value);
                    if ("flash-error".equals(message)) failure=value;
                    if ("flash-external".equals(message) && desktop()) android.widget.Toast.makeText(FlashGameActivity.this,
                            "This game requested an external resource. Only files in its package are available.", android.widget.Toast.LENGTH_LONG).show();
                    if ("flash-exit".equals(message)) done=true;
                }
                result.confirm(""); return true;
            }
        });
        display.show();
        web.loadUrl(origin+"/player");
    }
    private WebResourceResponse resource(String path) throws IOException, JSONException {
        InputStream data; String mime;
        if ("/player".equals(path)) {
            data=getAssets().open("flash/player.html"); mime="text/html";
        } else if ("/session.json".equals(path)) {
            JSONObject config=new JSONObject(), storage=new JSONObject();
            if (saves.getBaseFile().isFile()) storage=new JSONObject(new String(saves.readFully(),StandardCharsets.UTF_8));
            config.put("saves",storage);
            configureMovie(config);
            data=new ByteArrayInputStream(config.toString().getBytes(StandardCharsets.UTF_8)); mime="application/json";
        } else if (path!=null && path.startsWith("/engine/") && path.substring(8).matches("[A-Za-z0-9_.-]+")) {
            String name=path.substring(8);
            if (!name.equals("ruffle.js") && !name.endsWith(".wasm")) throw new FileNotFoundException();
            data=getAssets().open("flash/"+name); mime=name.endsWith(".wasm") ? "application/wasm" : "text/javascript";
        } else {
            data=openResource(path); mime="application/octet-stream";
        }
        return new WebResourceResponse(mime,null,200,"OK",Collections.singletonMap("Cache-Control","no-store"),data);
    }
    private void store(String json) {
        FileOutputStream out=null;
        try {
            new JSONObject(json);
            out=saves.startWrite(); out.write(json.getBytes(StandardCharsets.UTF_8)); saves.finishWrite(out);
        } catch (IOException | JSONException e) {
            if (out!=null) saves.failWrite(out);
            failure="Cannot save Flash shared objects";
        }
    }
    protected void evaluate(String js) { if (web!=null && !stopped) web.evaluateJavascript(js,null); }
    @Override protected void setSpeed(int percent) { speed=percent; evaluate("if(typeof speed!=='undefined')speed="+percent+"/100"); }
    @Override protected void pauseCore(boolean paused) { this.paused=paused; evaluate("window.running && running("+!paused+")"); }
    @Override protected void stopCore() {
        stopped=true;
        if (display != null) { display.close(); display = null; web = null; }
    }
    @Override protected HandheldWebDisplay webFrameSource() { return display; }
    @Override protected boolean frame(int[] pixels) { return display != null && display.frame(pixels); }
    @Override protected int width() { return width; }
    @Override protected int height() { return height; }
    @Override protected String error() { return failure; }
    @Override protected boolean exited() { return done; }
    private final ru.playsoftware.j2meloader.handheld.GuestTouchEvents fingers =
            new ru.playsoftware.j2meloader.handheld.GuestTouchEvents();
    @Override protected boolean multiTouch() { return true; }
    @Override protected void guestTouch(int id,int action,float x,float y) { fingers.send(web,id,action,x,y); }
    protected void key(int key,boolean down) {
        String code, text;
        if (desktop()) {
            if (key == ru.playsoftware.j2meloader.input.PlatformControls.APP1) {
                evaluate("window.cursorModeKey && cursorModeKey(" + down + ")");
                return;
            }
            if (key == KEY_SOFT_RIGHT) { evaluate("window.cursorClick && cursorClick(" + down + ")"); return; }
            if (key == KEY_FIRE) { sendKey("Space", " ", down); return; }
            if (key == KEY_SOFT_LEFT) { sendKey("Enter", "Enter", down); return; }
            if (key == KEY_CLEAR) { sendKey("Escape", "Escape", down); return; }
            if (key >= 'a' && key <= 'z') {
                sendKey("Key" + Character.toUpperCase((char)key), Character.toString((char)key), down);
                return;
            }
        }
        switch (key) {
            case KEY_UP: code=text="ArrowUp"; break;
            case KEY_DOWN: code=text="ArrowDown"; break;
            case KEY_SOFT_LEFT: code=text="PageUp"; break;
            case KEY_SOFT_RIGHT: code=text="PageDown"; break;
            case KEY_LEFT: code=text="ArrowLeft"; break;
            case KEY_RIGHT: code=text="ArrowRight"; break;
            case KEY_FIRE: code=text="Enter"; break;
            case KEY_CLEAR: code=text="Backspace"; break;
            case '*': code="NumpadMultiply"; text="*"; break;
            case '#': code="Digit3"; text="#"; break;
            default:
                if (key<'0'||key>'9') return;
                text=Character.toString((char)key); code="Digit"+text;
        }
        sendKey(code, text, down);
    }
    private void sendKey(String code, String text, boolean down) {
        evaluate("window.button && button("+JSONObject.quote(code)+","+JSONObject.quote(text)+","+down+")");
    }
    @Override protected void guestHover(float x, float y) {
        if (desktop()) evaluate("window.mouseAt && mouseAt(" + x + "," + y + ")");
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        InputDevice device = event.getDevice();
        if (desktop() && !paused && device != null && device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC && !event.isSystem()
                && (event.getAction() == KeyEvent.ACTION_DOWN || event.getAction() == KeyEvent.ACTION_UP)) {
            int code = event.getKeyCode();
            String key = null, text = null;
            if (code >= KeyEvent.KEYCODE_A && code <= KeyEvent.KEYCODE_Z) {
                key = "Key" + (char)('A' + code - KeyEvent.KEYCODE_A);
                text = Character.toString((char)event.getUnicodeChar());
            } else if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
                key = "Digit" + (code - KeyEvent.KEYCODE_0);
                text = Character.toString((char)event.getUnicodeChar());
            } else switch (code) {
                case KeyEvent.KEYCODE_SPACE: key = "Space"; text = " "; break;
                case KeyEvent.KEYCODE_ENTER: key = text = "Enter"; break;
                case KeyEvent.KEYCODE_ESCAPE: key = text = "Escape"; break;
                case KeyEvent.KEYCODE_TAB: key = text = "Tab"; break;
                case KeyEvent.KEYCODE_DPAD_LEFT: key = text = "ArrowLeft"; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: key = text = "ArrowRight"; break;
                case KeyEvent.KEYCODE_DPAD_UP: key = text = "ArrowUp"; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: key = text = "ArrowDown"; break;
            }
            if (key != null) { sendKey(key, text, event.getAction() == KeyEvent.ACTION_DOWN); return true; }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int key) { key(key,true); }
            public void repeat(int key) { key(key,true); }
            public void release(int key) { key(key,false); }
        };
    }
}
