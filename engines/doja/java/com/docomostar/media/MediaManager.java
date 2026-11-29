// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.media;

import com.docomostar.ui.Image;
import java.io.IOException;

public final class MediaManager {
    private MediaManager() {}
    private static class Resource implements MediaResource {
        final com.nttdocomo.ui.MediaResource source;
        Resource(com.nttdocomo.ui.MediaResource source) { this.source = source; }
        public void use() throws IOException { source.use(); }
        public void unuse() { source.unuse(); }
        public void dispose() { source.dispose(); }
    }
    private static final class Sound extends Resource implements MediaSound {
        Sound(String name) { super(com.nttdocomo.ui.MediaManager.getSound(name)); }
    }
    private static final class Picture extends Resource implements MediaImage {
        Picture(String name) { super(com.nttdocomo.ui.MediaManager.getImage(name)); }
        public Image getImage() {
            com.nttdocomo.ui.Image image = ((com.nttdocomo.ui.MediaImage)source).getImage();
            return image == null ? null : new Image(image);
        }
    }
    public static MediaImage getImage(String name) { return new Picture(name); }
    public static MediaSound getSound(String name) { return new Sound(name); }
    public static com.nttdocomo.ui.MediaSound hostSound(MediaSound sound) {
        return sound == null ? null : (com.nttdocomo.ui.MediaSound)((Sound)sound).source;
    }
}
