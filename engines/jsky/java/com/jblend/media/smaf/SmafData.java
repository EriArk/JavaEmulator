package com.jblend.media.smaf;

import com.jblend.media.MediaData;
import java.io.File;
import java.io.IOException;
import javax.microedition.util.ContextHolder;

public class SmafData extends MediaData {
    static { System.loadLibrary("abyssjskysound"); }
    private final byte[] encoded;
    public SmafData(String resource) throws IOException { this(load(resource)); }
    public SmafData(byte[] data) { encoded = data.clone(); }
    public int getWidth() { return 0; }
    public int getHeight() { return 0; }
    private static native boolean render(byte[] data, String output);
    File decode() throws IOException {
        File wav = File.createTempFile("smaf-", ".wav", ContextHolder.getCacheDir());
        if (render(encoded, wav.getAbsolutePath())) return wav;
        wav.delete();
        throw new IOException("Cannot render SMAF score");
    }
}
