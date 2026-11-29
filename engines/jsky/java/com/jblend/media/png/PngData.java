package com.jblend.media.png;

import com.jblend.media.MediaData;
import java.io.IOException;
import javax.microedition.lcdui.Image;

public class PngData extends MediaData {
    final Image image;
    public PngData(String resource) throws IOException { this(load(resource)); }
    public PngData(byte[] data) { image = Image.createImage(data, 0, data.length); }
    public int getWidth() { return image.getWidth(); }
    public int getHeight() { return image.getHeight(); }
}
