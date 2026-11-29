// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.io;

import java.io.*;
import java.nio.file.Files;
import javax.microedition.io.Connection;
import javax.microedition.io.StreamConnection;
import javax.microedition.shell.AppClassLoader;
import org.microemu.microedition.io.ConnectorAdapter;

/** Maps a DoJa scratchpad URL to a bounded window within the game's packed save. */
public final class Scratchpad extends ConnectorAdapter {
    private final String sizes;
    private final boolean star;
    public Scratchpad(String sizes, boolean star) { this.sizes = sizes; this.star = star; }

    public Connection open(String uri, int mode, boolean timeouts) throws IOException {
        try {
            if (sizes == null || !uri.startsWith("scratchpad:///")) throw new IOException("Scratchpad unavailable");
            String[] options = uri.substring("scratchpad:///".length()).split("[;:,]");
            int part = Integer.parseInt(options[0]);
            String[] parts = sizes.trim().split("[,\\s]+");
            if (part < 0 || part >= parts.length) throw new IOException("Unknown scratchpad");
            long start = 0, capacity = Long.parseLong(parts[part]);
            for (int i=0; i<part; i++) start = Math.addExact(start,Long.parseLong(parts[i]));
            long offset = 0, length = -1;
            for (int i=1; i<options.length; i++) {
                if (options[i].startsWith("pos=")) offset = Long.parseLong(options[i].substring(4));
                else if (options[i].startsWith("length=")) length = Long.parseLong(options[i].substring(7));
                else throw new IOException("Unknown scratchpad option");
            }
            if (start < 0 || offset < 0 || offset > capacity || length < -1 || length > capacity-offset)
                throw new IOException("Invalid scratchpad range");
            return new Window(save(star), Math.addExact(start,offset), length < 0 ? capacity-offset : length, mode);
        } catch (ArithmeticException | NumberFormatException invalid) { throw new IOException("Invalid scratchpad address",invalid); }
    }

    private static synchronized File save(boolean star) throws IOException {
        File data = new File(AppClassLoader.getDataDir());
        if (!data.isDirectory() && !data.mkdirs()) throw new IOException("Cannot create game data directory");
        File save = new File(data,star ? "star.sp" : "doja.sp");
        if (!save.exists()) {
            File seed = new File(new File(ru.playsoftware.j2meloader.config.Config.getAppDir(),data.getName()),"doja-seed.sp");
            if (seed.isFile()) {
                File temp = File.createTempFile("doja-seed-",".tmp",data);
                try {
                    try (RandomAccessFile source = new RandomAccessFile(seed,"r"); FileOutputStream out = new FileOutputStream(temp)) {
                        source.seek(payloadOffset(source));
                        byte[] bytes = new byte[8192];
                        for (int n; (n=source.read(bytes)) != -1;) out.write(bytes,0,n);
                    }
                    Files.move(temp.toPath(),save.toPath());
                } finally { temp.delete(); }
            } else save.createNewFile();
        }
        return save;
    }

    /** The desktop SDK can prefix the packed data with sixteen little-endian area sizes. */
    private static long payloadOffset(RandomAccessFile source) throws IOException {
        if (source.length() < 64) return 0;
        boolean ended = false;
        long total = 0;
        for (int i=0; i<16; i++) {
            int size = Integer.reverseBytes(source.readInt());
            if (size == -1) ended = true;
            else if (ended || size < 0) return 0;
            else total += size;
        }
        return total > 0 && total == source.length()-64 ? 64 : 0;
    }

    private static final class Window implements StreamConnection {
        final File file;
        final long start, length;
        final int mode;
        boolean closed;
        Window(File file,long start,long length,int mode) {
            this.file=file; this.start=start; this.length=length; this.mode=mode;
        }
        public synchronized InputStream openInputStream() throws IOException {
            if (closed || (mode & 1)==0) throw new IOException("Scratchpad is not open for reading");
            RandomAccessFile f = new RandomAccessFile(file,"r");
            f.seek(start);
            return new InputStream() {
                long left = length;
                public int read() throws IOException {
                    if (left == 0) return -1;
                    int v = f.read(); left--; return v < 0 ? 0 : v;
                }
                public int read(byte[] b,int off,int len) throws IOException {
                    if (len == 0) return 0;
                    if (left == 0) return -1;
                    int n = (int)Math.min(left,len);
                    int read = f.read(b,off,n);
                    if (read < n) java.util.Arrays.fill(b,off+Math.max(0,read),off+n,(byte)0);
                    left-=n; return n;
                }
                public void close() throws IOException { f.close(); }
            };
        }
        public synchronized OutputStream openOutputStream() throws IOException {
            if (closed || (mode & 2)==0) throw new IOException("Scratchpad is not open for writing");
            RandomAccessFile f = new RandomAccessFile(file,"rw");
            f.seek(start);
            return new OutputStream() {
                long left = length;
                public void write(int b) throws IOException {
                    if (left == 0) throw new EOFException("Scratchpad full");
                    f.write(b); left--;
                }
                public void write(byte[] b,int off,int len) throws IOException {
                    if (len > left) throw new EOFException("Scratchpad full");
                    f.write(b,off,len); left-=len;
                }
                public void close() throws IOException { f.close(); }
            };
        }
        public DataInputStream openDataInputStream() throws IOException { return new DataInputStream(openInputStream()); }
        public DataOutputStream openDataOutputStream() throws IOException { return new DataOutputStream(openOutputStream()); }
        public synchronized void close() { closed = true; }
    }
}
