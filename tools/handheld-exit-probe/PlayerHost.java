// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.util.Properties;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import ru.playsoftware.j2meloader.input.ControllerInput;

public final class PlayerHost extends HandheldActivity {
    private final Gp2xPlayer session;

    public PlayerHost(String engine) throws IOException {
        File cache = getCacheDir(), card = new File(cache,"generated"), saves = new File(cache,"saves");
        Properties meta = new Properties();
        meta.setProperty("machine",engine);
        meta.setProperty("entry","probe");
        switch (engine) {
            case "gp2x": session = new Gp2xPortable(cache,card,meta,saves); break;
            case "maemo": case "meego": session = new NokiaPlayer(card,meta,saves); break;
            case "motoezx": case "motomagx": session = new MotoPortable(cache,card,meta,saves); break;
            default: throw new AssertionError(engine);
        }
        prepareSession(new File(cache,engine + "-test"));
        sessionStarted(engine);
        onResume();
        onWindowFocusChanged(true);
    }

    public void knownFailure(String reason) { session.failure = reason; }
    protected int width() { return 2; }
    protected int height() { return 2; }
    protected ControllerInput.Sink keys() { return new LibretroKeys(); }
    protected boolean frame(int[] pixels) { return session.frame(pixels); }
    protected void pauseCore(boolean paused) { session.pause(paused); }
    protected void setSpeed(int speed) {}
    protected void stopCore() { session.close(); }
    // EXIT_METHODS
}
