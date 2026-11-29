// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.pmb887x;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** The local QEMU display socket carries LCD updates, handset keys and PCM. */
public final class PhoneDisplay {
    public interface Sound {
        void samples(byte[] pcm, int size);
    }

    private final DataInputStream input;
    private final DataOutputStream output;
    private final Sound sound;
    private int width, height;
    private int[] pixels;
    private long produced, consumed;
    private boolean initialFrame;
    private byte[] buffer = new byte[8192];

    public PhoneDisplay(InputStream in, OutputStream out, Sound sound) throws IOException {
        input = new DataInputStream(new BufferedInputStream(in));
        output = new DataOutputStream(new BufferedOutputStream(out));
        this.sound = sound;
        byte[] version = new byte[12];
        input.readFully(version);
        if (!Arrays.equals(version, "RFB 003.008\n".getBytes(StandardCharsets.US_ASCII)))
            throw new IOException("Unexpected QEMU display protocol");
        output.write(version);
        output.flush();
        int methods = input.readUnsignedByte();
        boolean local = false;
        for (int i = 0; i < methods; i++) if (input.readUnsignedByte() == 1) local = true;
        if (!local) throw new IOException("Local QEMU display refused the connection");
        output.writeByte(1);
        output.flush();
        if (input.readInt() != 0) throw new IOException("QEMU display handshake failed");
        output.writeByte(1);
        output.flush();
        resize(input.readUnsignedShort(), input.readUnsignedShort());
        skip(16);
        skip(input.readInt());
        // RGB565 little-endian, true color.
        output.write(new byte[]{0,0,0,0,16,16,0,1,0,31,0,63,0,31,11,5,0,0,0,0});
        output.writeByte(2);
        output.writeByte(0);
        output.writeShort(sound == null ? 2 : 3);
        output.writeInt(0);
        output.writeInt(-223); // DesktopSize
        if (sound != null) output.writeInt(-259); // QEMU audio extension
        request(false);
    }

    private void skip(int count) throws IOException {
        if (count < 0 || count > 1 << 20) throw new IOException("Invalid display message size");
        for (int remaining = count; remaining > 0;) {
            int size = Math.min(remaining, buffer.length);
            input.readFully(buffer, 0, size);
            remaining -= size;
        }
    }

    private synchronized void resize(int w, int h) throws IOException {
        if (w <= 0 || h <= 0 || (long) w * h > 4096 * 4096)
            throw new IOException("Invalid QEMU display dimensions");
        width = w;
        height = h;
        pixels = new int[w * h];
    }

    public synchronized int width() { return width; }
    public synchronized int height() { return height; }

    private synchronized void request(boolean incremental) throws IOException {
        output.writeByte(3);
        output.writeByte(incremental ? 1 : 0);
        output.writeInt(0);
        output.writeShort(width);
        output.writeShort(height);
        output.flush();
    }

    public synchronized void key(int keysym, boolean down) throws IOException {
        output.writeByte(4);
        output.writeByte(down ? 1 : 0);
        output.writeShort(0);
        output.writeInt(keysym);
        output.flush();
    }

    private synchronized void startAudio() throws IOException {
        output.write(new byte[]{(byte)255,1,0,2,3,1}); // S16, mono
        output.writeInt(44100);
        output.write(new byte[]{(byte)255,1,0,0});
        output.flush();
    }

    public void readMessage() throws IOException {
        int type = input.readUnsignedByte();
        if (type == 0) {
            input.readUnsignedByte();
            int rectangles = input.readUnsignedShort();
            boolean changed = false, resized = false;
            for (int i = 0; i < rectangles; i++) {
                int x = input.readUnsignedShort(), y = input.readUnsignedShort();
                int w = input.readUnsignedShort(), h = input.readUnsignedShort();
                int encoding = input.readInt();
                if (encoding == -259 && sound != null) startAudio();
                else if (encoding == -223) {
                    resize(w, h);
                    resized = true;
                } else if (encoding == 0) {
                    if (x + w > width || y + h > height) throw new IOException("Invalid LCD rectangle");
                    int size = w * h * 2;
                    if (size > buffer.length) buffer = new byte[size];
                    input.readFully(buffer, 0, size);
                    synchronized (this) {
                        int n = 0;
                        for (int row = y; row < y + h; row++) {
                            for (int col = x; col < x + w; col++) {
                                int rgb = (buffer[n++] & 255) | ((buffer[n++] & 255) << 8);
                                int r = rgb >>> 11, g = (rgb >>> 5) & 63, b = rgb & 31;
                                pixels[row * width + col] = 0xff000000 |
                                        ((r << 3 | r >>> 2) << 16) | ((g << 2 | g >>> 4) << 8) | (b << 3 | b >>> 2);
                            }
                        }
                        changed = true;
                    }
                } else throw new IOException("Unsupported LCD encoding " + encoding);
            }
            if (changed) synchronized (this) { produced++; initialFrame = true; }
            request(!resized);
        } else if (type == 255 && input.readUnsignedByte() == 1) {
            int event = input.readUnsignedShort();
            if (event == 2) {
                int size = input.readInt();
                if (size < 0 || size > 1 << 20) throw new IOException("Invalid PCM packet");
                if (size > buffer.length) buffer = new byte[size];
                input.readFully(buffer, 0, size);
                if (sound != null) sound.samples(buffer, size);
            } else if (event != 0 && event != 1) throw new IOException("Unknown audio event");
        } else if (type == 3) {
            skip(3);
            skip(input.readInt());
        } else if (type != 2) throw new IOException("Unknown LCD message " + type);
    }

    public synchronized boolean hasFrame() { return initialFrame; }

    public synchronized boolean frame(int[] target, int targetWidth, int targetHeight) {
        if (!initialFrame || produced == consumed || target.length != targetWidth * targetHeight) return false;
        if (targetWidth == width && targetHeight == height) {
            System.arraycopy(pixels, 0, target, 0, pixels.length);
        } else {
            for (int y = 0; y < targetHeight; y++) {
                int row = (y * height / targetHeight) * width;
                for (int x = 0; x < targetWidth; x++)
                    target[y * targetWidth + x] = pixels[row + x * width / targetWidth];
            }
        }
        consumed = produced;
        return true;
    }
}
