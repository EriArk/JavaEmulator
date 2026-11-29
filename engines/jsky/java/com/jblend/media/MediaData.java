package com.jblend.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import javax.microedition.util.ContextHolder;

public abstract class MediaData {
    protected static byte[] load(String name) throws IOException {
        String path = name.startsWith("resource:") ? name.substring(9) : name;
        try (InputStream in = ContextHolder.getResourceAsStream(null, path.startsWith("/") ? path : "/" + path)) {
            if (in == null) throw new IOException("Missing MIDlet resource " + name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }
}
