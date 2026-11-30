// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.hiptop;

import android.net.Uri;
import android.app.AlertDialog;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.widget.EditText;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import android.webkit.JsPromptResult;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.handheld.PackagedWebActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class HiptopActivity extends PackagedWebActivity {
    private ZipFile system;
    private File game;
    private long frames;
    protected String engine() { return "hiptop"; }
    protected String platformTitle() { return "Danger Hiptop"; }
    protected int[][] sizes() { return new int[][]{{240,160}}; }
    @Override protected boolean usesStylus() { return false; }
    @Override protected int artworkWarmupFrames() { return 1; }
    @Override protected boolean artworkReady() { return frames > 0; }
    @Override protected long presentedFrames() { return frames; }
    @Override protected String openGame(String id) throws IOException {
        File pack = HiptopLibrary.system(this);
        if (!pack.isFile()) throw new IOException("Install the Hiptop system pack from the platform menu");
        system = new ZipFile(pack);
        HiptopLibrary.verify(system);
        File dir = new File(StoragePaths.library(this),"hiptop/packages/"+id);
        game = new File(dir,"game.pkg");
        return "/index.html?bundle=" + Uri.encode(HiptopLibrary.details(dir).getProperty("bundle"));
    }
    @Override protected InputStream openResource(String path) throws IOException {
        if (path.equals("/index.html") || path.equals("/player.js")) return getAssets().open("hiptop"+path);
        if (path.equals("/game")) return new FileInputStream(game);
        if (!path.startsWith("/system/") || path.contains("..") || system == null) throw new FileNotFoundException();
        ZipEntry entry = system.getEntry(path.substring(8));
        if (entry == null || entry.isDirectory()) throw new FileNotFoundException(path);
        return system.getInputStream(entry);
    }
    @Override protected boolean gamePrompt(String message,String value,JsPromptResult result) {
        if (!message.equals("hiptop-frames")) return false;
        frames = Long.parseLong(value);
        result.confirm(""); return true;
    }
    @Override protected void closeGame() {
        if (system != null) try { system.close(); } catch(IOException ignored) {}
        system=null;
    }
    @Override protected void more(GameMenuDialog menu) {
        menu.action("Sidekick keyboard", android.R.drawable.ic_menu_edit, () -> {
            EditText input = new EditText(this);
            input.setSingleLine(true);
            new AlertDialog.Builder(this).setTitle("Type on Sidekick").setView(input)
                .setPositiveButton("Send", (dialog, which) -> sendText(menu, input.getText().toString()))
                .setNeutralButton("Send + Enter", (dialog, which) -> sendText(menu, input.getText() + "\n"))
                .setNegativeButton(android.R.string.cancel, null).show();
        });
    }
    private void sendText(GameMenuDialog menu, String text) {
        menu.dismiss();
        evaluate("window.hiptopText?.(" + JSONObject.quote(text) + ")");
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        InputDevice device = event.getDevice();
        if (system != null && hasWindowFocus() && device != null &&
                device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC &&
                !event.isFromSource(InputDevice.SOURCE_GAMEPAD)) {
            int ch = event.getUnicodeChar();
            if (ch > 0 && ch < 65536) {
                int id = event.getAction() == KeyEvent.ACTION_UP ? 402 : 401;
                evaluate("window.hiptopCharacter?.(" + id + "," + ch + "," +
                        (event.isShiftPressed() ? 1 : 0) + ")");
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override protected void key(int key,boolean down) {
        int code;
        switch(key) {
            case KEY_LEFT: code=37; break;
            case KEY_UP: code=38; break;
            case KEY_RIGHT: code=39; break;
            case KEY_DOWN: code=40; break;
            case KEY_FIRE: code=120; break;
            case KEY_SOFT_LEFT: code=118; break;
            case KEY_SOFT_RIGHT: code=121; break;
            case KEY_CLEAR: code=105; break;
            case '1': code=-113; break;
            case '3': code=-114; break;
            case '2': code=122; break;
            case '8': code=123; break;
            default: super.key(key,down); return;
        }
        evaluate("window.hiptopKey?.("+code+","+down+")");
    }
}
