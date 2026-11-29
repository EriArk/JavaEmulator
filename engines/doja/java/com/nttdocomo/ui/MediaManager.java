// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import com.nttdocomo.io.ConnectionException;
import java.io.IOException;

public final class MediaManager {
    private MediaManager() {}
    public static MediaSound getSound(String name) { return new Sound(name); }
    static final class Sound implements MediaSound {
        private final String name;
        volatile byte[] bytes;
        Sound(String name) { this.name = name; }
        public void use() throws ConnectionException {
            String path = name.startsWith("resource://") ? name.substring(11) : name;
            bytes = javax.microedition.shell.AppClassLoader.getResourceAsBytes(path);
            if (bytes == null) throw new ConnectionException(1,"Cannot read " + name);
        }
        public void unuse() { bytes = null; }
        public void dispose() { unuse(); }
    }
    public static MediaImage getImage(String name) {
        return new MediaImage() {
            private Image image;
            public void use() throws ConnectionException {
                if (image != null) return;
                try {
                    String path = name.startsWith("resource://") ? name.substring(11) : name;
                    image = new Image(javax.microedition.lcdui.Image.createImage(path));
                } catch (IOException e) { throw new ConnectionException(1, e.getMessage()); }
            }
            public Image getImage() { return image; }
            public void unuse() { image = null; }
            public void dispose() { unuse(); }
        };
    }
}
