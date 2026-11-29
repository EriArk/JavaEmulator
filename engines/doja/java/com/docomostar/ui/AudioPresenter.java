// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.ui;

import com.docomostar.media.MediaManager;
import com.docomostar.media.MediaSound;

public final class AudioPresenter implements MediaPresenter {
    private final com.nttdocomo.ui.AudioPresenter port = com.nttdocomo.ui.AudioPresenter.getAudioPresenter();
    public static AudioPresenter getAudioPresenter() { return new AudioPresenter(); }
    public void setSound(MediaSound sound) { port.setSound(MediaManager.hostSound(sound)); }
    public void setMediaListener(MediaListener listener) {
        port.setMediaListener(listener == null ? null : (source,type,param) -> listener.mediaAction(this,type,param));
    }
    public void play() { port.play(); }
    public void stop() { port.stop(); }
}
