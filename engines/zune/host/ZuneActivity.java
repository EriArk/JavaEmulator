// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zune;

import android.hardware.*;
import android.os.Bundle;
import android.util.AtomicFile;
import android.webkit.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class ZuneActivity extends HandheldActivity implements SensorEventListener {
    private ZuneServer server;
    private HandheldWebDisplay display;
    private SensorManager sensors;
    private boolean ended;
    private int rotation;
    private String failure;
    private static boolean initialized;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            String id=getIntent().getStringExtra("installed");
            File game=new ZuneLibrary().installed(this,id);
            File folder=new File(StoragePaths.library(this),"zune/data/"+id);
            Files.createDirectories(folder.toPath());
            AtomicFile saved=new AtomicFile(new File(folder,"storage.json"));
            try (InputStream ignored=saved.openRead()) {} catch (FileNotFoundException ignored) {}
            prepareSession(new File(Config.getConfigsDir(),"zune-"+id));
            server=new ZuneServer(getAssets(),game,saved.getBaseFile());
            server.start();
            if (!initialized) { WebView.setDataDirectorySuffix("zune"); initialized=true; }
            display=new HandheldWebDisplay(this,"Zune HD",width(),height());
            WebView web=display.web;
            WebSettings settings=web.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMediaPlaybackRequiresUserGesture(false);
            web.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) { return true; }
            });
            web.setWebChromeClient(new WebChromeClient() {
                @Override public boolean onJsPrompt(WebView v,String url,String message,String value,JsPromptResult result) {
                    if (server!=null && server.page().equals(url)) {
                        if ("error".equals(message)) { failure=value; ended=true; android.util.Log.w("AbyssZune",value); }
                        if ("rotation".equals(message)) rotation="-90".equals(value) ? -90 : "90".equals(value) ? 90 : 0;
                        if ("exit".equals(message)) ended=true;
                        if ("save".equals(message)) {
                            FileOutputStream out=null;
                            try {
                                new JSONObject(value);
                                out=saved.startWrite();
                                out.write(value.getBytes(StandardCharsets.UTF_8)); saved.finishWrite(out);
                            } catch (Exception e) { if (out!=null) saved.failWrite(out); failure=e.toString(); }
                        }
                    }
                    result.confirm(""); return true;
                }
            });
            display.show(); web.loadUrl(server.page());
            sensors=(SensorManager)getSystemService(SENSOR_SERVICE);
            sessionStarted(getIntent().getStringExtra("title"));
        } catch (IOException | RuntimeException e) { stopCore(); fail(e.toString()); }
    }
    @Override public void onResume() {
        super.onResume();
        if (sensors!=null) sensors.registerListener(this,sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),SensorManager.SENSOR_DELAY_GAME);
    }
    @Override public void onPause() { if (sensors!=null) sensors.unregisterListener(this); super.onPause(); }
    @Override public void onSensorChanged(SensorEvent e) {
        if (server!=null) server.tilt(-e.values[0]/9.80665f,e.values[1]/9.80665f,e.values[2]/9.80665f);
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}
    @Override protected boolean multiTouch() { return true; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected void guestTouch(int id,int action,float x,float y) { if(server!=null) server.touch(id,action,x,y); }
    @Override protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int k) { key(k,true); }
            public void release(int k) { key(k,false); }
            public void repeat(int k) {}
        };
    }
    private void key(int k,boolean down) {
        int mask;
        switch(k) {
            case KEY_FIRE: mask=1; break;
            case KEY_CLEAR: mask=2; break;
            case KEY_SOFT_LEFT: mask=4; break;
            case KEY_UP: mask=8; break;
            case KEY_DOWN: mask=16; break;
            case KEY_LEFT: mask=32; break;
            case KEY_RIGHT: mask=64; break;
            default: return;
        }
        if (server!=null) server.button(mask,down);
    }
    @Override protected int nativeDisplayRotation() { return rotation; }
    @Override protected int width() { return 272; }
    @Override protected int height() { return 480; }
    @Override protected void setSpeed(int value) { if (server!=null) server.speed=value; }
    @Override protected void pauseCore(boolean value) {
        if (server!=null) server.paused=value;
        if (display!=null) display.web.evaluateJavascript("window.pauseAudio?.("+value+")",null);
    }
    @Override protected String error() { return failure; }
    @Override protected boolean exited() { return ended; }
    @Override protected boolean frame(int[] pixels) { return display!=null && display.frame(pixels); }
    @Override protected void stopCore() {
        if (display!=null) { display.close(); display=null; }
        if (server!=null) { server.stop(); server=null; }
    }
}
