// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Read-only XAP access. Windows separators are normalized in the index, never on disk. */
final class Xap implements Closeable {
    private final ZipFile zip;
    private final Map<String, ZipEntry> index = new HashMap<>();
    private final Map<String, Object> content = new HashMap<>();
    private int remaining = 16 * 1024 * 1024;
    String root = "";

    Xap(File file) throws IOException {
        zip = new ZipFile(file);
        try {
            require(zip.size() <= 4096, "Too many XAP entries");
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.isDirectory()) {
                    require(index.put(key(entry.getName()), entry) == null, "Ambiguous XAP filenames");
                }
            }
        } catch (RuntimeException error) {
            zip.close();
            throw error;
        }
    }

    @Override public void close() throws IOException { zip.close(); }

    private static String key(String name) {
        String path = name.replace('\\', '/').toLowerCase(Locale.ROOT);
        require(path.length() <= 512 && !path.startsWith("/") && !path.contains(":") &&
                !("/" + path + "/").contains("/../"), "Invalid XAP path");
        return path;
    }

    private byte[] read(String name, int limit) throws IOException {
        ZipEntry entry = index.get(key(name));
        if (entry == null) throw new IOException("Missing XAP file " + name);
        long size = entry.getSize();
        require(size > 0 && size <= limit, "Unsupported XAP file size");
        byte[] bytes = new byte[(int) size];
        try (InputStream in = zip.getInputStream(entry)) {
            for (int position = 0; position < size;) {
                int n = in.read(bytes, position, bytes.length - position);
                if (n <= 0) throw new IOException("Incomplete XAP entry");
                position += n;
            }
            if (in.read() != -1) throw new IOException("Unexpected XAP entry length");
        }
        return bytes;
    }

    private Map<String, String> manifest(String name, String tag) throws IOException {
        byte[] data = read(name, 128 * 1024);
        boolean wide = data.length >= 2 && ((data[0] & 255) == 255 || (data[0] & 255) == 254);
        String xml = new String(data, wide ? StandardCharsets.UTF_16 : StandardCharsets.UTF_8);
        if (xml.startsWith("\ufeff")) xml = xml.substring(1);
        require(!xml.contains("<!DOCTYPE"), "Unsupported XAP manifest declaration");
        Map<String, String> result = new HashMap<>();
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        try {
            factory.newSAXParser().parse(new InputSource(new StringReader(xml)), new DefaultHandler() {
                private boolean found;
                @Override public void startElement(String uri, String local, String q, Attributes attrs) {
                    if (!tag.equals(local)) return;
                    require(!found, "Ambiguous XAP manifest");
                    found = true;
                    for (int i = 0; i < attrs.getLength(); i++) {
                        if (attrs.getURI(i).isEmpty()) result.put(attrs.getLocalName(i), attrs.getValue(i));
                    }
                }
                @Override public InputSource resolveEntity(String publicId, String systemId) throws SAXException {
                    throw new SAXException("External XML resources are not supported");
                }
            });
        } catch (SAXException | ParserConfigurationException error) {
            throw new IOException("Invalid XAP manifest " + name, error);
        }
        return result;
    }

    Assembly entry() throws IOException {
        require("XNA".equals(manifest("WMAppManifest.xml", "App").get("RuntimeType")),
                "Choose a managed Windows Phone XNA game");
        Map<String, String> app = manifest("AppManifest.xaml", "Deployment");
        String assembly = app.get("EntryPointAssembly"), type = app.get("EntryPointType");
        require(assembly != null && !assembly.isEmpty() && !key(assembly).contains("/") &&
                type != null && !type.isEmpty(), "Missing managed XNA entry point");
        return new Assembly(read(assembly + ".dll", 4 * 1024 * 1024), assembly, type);
    }

    Object load(String asset) throws IOException {
        String path = key((root.isEmpty() ? "" : root + "/") + asset + ".xnb");
        Object value = content.get(path);
        if (value == null) {
            require(content.size() < 256, "Too many XNA assets");
            byte[] data = read(path, Math.min(remaining, 5 * 1024 * 1024));
            remaining -= data.length;
            value = decode(new Bytes(data));
            content.put(path, value);
        }
        return value;
    }

    Texture createTexture(int width, int height) {
        require(width > 0 && height > 0 && width <= 2048 && height <= 2048 &&
                width * height <= 1048576 && width * height * 4 <= remaining,
                "Unsupported dynamic texture size");
        remaining -= width * height * 4;
        return new Texture(width, height);
    }

    private static int length(Bytes in) {
        int result = 0;
        for (int shift = 0; shift <= 21; shift += 7) {
            int b = in.u8();
            result |= (b & 127) << shift;
            if (b < 128) return result;
        }
        throw new IllegalArgumentException("Invalid XNB length");
    }

    static String reader(Bytes in, String[] names) {
        int index = length(in);
        require(index > 0 && index <= names.length, "Missing XNB reader");
        return names[index - 1];
    }

    static Object decode(Bytes in) {
        require(in.utf8(4).equals("XNBm") && in.u8() == 5 && (in.u8() & ~1) == 0 && in.i32() == in.size,
                "Expected uncompressed XNA 4 phone content");
        int count = length(in);
        require(count > 0 && count <= 32, "Unsupported XNB readers");
        String[] names = new String[count];
        for (int i = 0; i < count; i++) {
            int size = length(in);
            require(size <= 1024, "Invalid XNB reader");
            String name = in.utf8(size);
            int comma = name.indexOf(',', name.lastIndexOf(']') + 1);
            names[i] = comma < 0 ? name : name.substring(0, comma);
            require(in.i32() == 0, "Unsupported XNB reader version");
        }
        require(length(in) == 0, "Shared XNB resources are not supported");
        String name = reader(in, names);
        Object result;
        if (name.equals(Assembly.XNA + "Content.Texture2DReader")) result = new Texture(in);
        else if (name.equals(Assembly.XNA + "Content.SoundEffectReader")) result = new Sound(in);
        else if (name.equals(Assembly.XNA + "Content.SpriteFontReader")) result = new SpriteFont(in, names);
        else throw new IllegalArgumentException("Unsupported XNB reader " + name);
        require(in.position() == in.size, "Unexpected trailing XNB data");
        return result;
    }

    static final class Texture {
        final int width, height;
        final int[] pixels;
        private Texture(int width, int height) {
            this.width = width;
            this.height = height;
            pixels = new int[width * height];
        }

        Texture(Bytes in) {
            require(in.i32() == 0, "Only Color textures are supported");
            width = in.i32();
            height = in.i32();
            int levels = in.i32();
            require(width > 0 && height > 0 && width <= 2048 && height <= 2048 &&
                    width * height <= 1048576 && levels >= 1 && levels <= 12 && in.i32() == 4 * width * height,
                    "Invalid XNB texture");
            in.slice(in.position(), 4 * width * height);
            pixels = new int[width * height];
            for (int i = 0; i < pixels.length; i++) {
                int r = in.u8(), g = in.u8(), b = in.u8(), a = in.u8();
                pixels[i] = a << 24 | r << 16 | g << 8 | b;
            }
            // A font can have more objects after the atlas. Validate and consume lower mip levels.
            int w = width, h = height;
            for (int mip = 1; mip < levels; mip++) {
                require(w > 1 || h > 1, "Too many texture mip levels");
                w = Math.max(1, w / 2);
                h = Math.max(1, h / 2);
                require(in.i32() == w * h * 4, "Invalid texture mip level");
                in.skip(w * h * 4);
            }
        }
    }

    static final class Sound {
        final int rate, channels;
        final short[] samples;

        private Sound(int rate, int channels, short[] samples) {
            this.rate = rate;
            this.channels = channels;
            this.samples = samples;
        }

        Sound adjusted(float volume, float pitch, float pan) {
            require(volume >= 0 && volume <= 1 && pitch >= -1 && pitch <= 1 && pan >= -1 && pan <= 1,
                    "Invalid XNA effect volume, pitch or pan");
            int playbackRate = (int) Math.round(rate * Math.pow(2.0, pitch));
            if (pan != 0) {
                // Expand the cached mono source only for a panned play. Round once per channel.
                float left = volume * (1 - Math.max(0, pan));
                float right = volume * (1 + Math.min(0, pan));
                short[] stereo = new short[samples.length * 2];
                for (int i = 0; i < samples.length; i++) {
                    stereo[2 * i] = (short) Math.round(samples[i] * left);
                    stereo[2 * i + 1] = (short) Math.round(samples[i] * right);
                }
                return new Sound(playbackRate, 2, stereo);
            }
            short[] pcm = samples;
            if (volume != 1) {
                pcm = new short[samples.length];
                for (int i = 0; i < samples.length; i++) pcm[i] = (short) Math.round(samples[i] * volume);
            }
            return new Sound(playbackRate, 1, pcm);
        }

        Sound(Bytes in) {
            int format = in.i32();
            require(format >= 16 && format <= 256 && in.u16() == 1 && in.u16() == 1,
                    "Expected mono PCM sound");
            channels = 1;
            rate = in.i32();
            in.skip(6);
            require(rate >= 8000 && rate <= 48000 && in.u16() == 16, "Unsupported PCM format");
            in.skip(format - 16);
            int bytes = in.i32();
            require(bytes > 0 && (bytes & 1) == 0 && bytes <= rate * 4, "Unsupported PCM duration");
            samples = new short[bytes / 2];
            for (int i = 0; i < samples.length; i++) samples[i] = (short) in.u16();
            in.skip(12);
        }
    }
}
