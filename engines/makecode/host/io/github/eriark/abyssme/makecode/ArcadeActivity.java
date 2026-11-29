/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.makecode;

import java.io.*;
import android.webkit.JsPromptResult;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.handheld.PackagedWebActivity;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import static javax.microedition.lcdui.Canvas.*;

public final class ArcadeActivity extends PackagedWebActivity {
    private File project;
    private boolean running;
    @Override protected String engine() { return "makecode"; }
    @Override protected String platformTitle() { return "MakeCode Arcade"; }
    @Override protected int[][] sizes() { return new int[][]{{160,120}}; }
    @Override protected boolean usesStylus() { return false; }
    @Override protected boolean artworkReady() { return running; }
    @Override protected void more(GameMenuDialog menu) {}
    @Override protected String openGame(String id) throws IOException {
        project=new File(StoragePaths.library(this),"makecode/packages/"+id+"/game.mkcd-arcade");
        if(!project.isFile())throw new FileNotFoundException("Missing Arcade project");
        return "/index.html";
    }
    @Override protected InputStream openResource(String path) throws IOException {
        if(path.equals("/project.json")) return new FileInputStream(project);
        if(!path.matches("/[a-z]+\\.(js|html|json)")) throw new FileNotFoundException();
        return getAssets().open("makecode"+path);
    }
    @Override protected boolean gamePrompt(String name,String value,JsPromptResult result) {
        if(!"arcade-running".equals(name)) return false;
        running=true; result.confirm("");return true;
    }
    @Override protected void key(int code,boolean down) {
        int button;
        switch(code) {
            case KEY_LEFT: button=1; break;
            case KEY_UP: button=2; break;
            case KEY_RIGHT: button=3; break;
            case KEY_DOWN: button=4; break;
            case KEY_FIRE: button=5; break;
            case KEY_SOFT_RIGHT: button=6; break;
            case KEY_SOFT_LEFT: button=7; break;
            default: return;
        }
        evaluate("window.arcadeKey?.("+button+","+down+")");
    }
}
