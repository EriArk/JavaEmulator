# SPDX-License-Identifier: GPL-3.0-only
"""Minimal Java 17 stand-ins for host tests of the actual import and session code."""

ANDROID = {
    'content.Context': '''
        private final java.nio.file.Path root;
        public Context(java.nio.file.Path path) { root = path; }
        public java.io.File getCacheDir() { return root.resolve("cache").toFile(); }
        public Context getAssets() { return this; }
        public java.io.InputStream open(String name) throws java.io.IOException {
            return new java.io.FileInputStream(root.resolve("assets").resolve(name).toFile());
        }
        public String[] list(String name) { return root.resolve("assets").resolve(name).toFile().list(); }
        public Context getApplicationInfo() { nativeLibraryDir = root.resolve("native").toString(); return this; }
        public String nativeLibraryDir;
    ''',
    'media.AudioFormat': 'public static final int CHANNEL_OUT_MONO=1, ENCODING_PCM_16BIT=2;',
    'media.AudioManager': 'public static final int STREAM_MUSIC=1;',
    'media.AudioTrack': '''
        public static final int MODE_STREAM=1, WRITE_NON_BLOCKING=2, PLAYSTATE_PLAYING=3;
        public static volatile int samples, queued, plays, pauses, flushes, releases;
        public static String fault = "";
        private boolean playing, released;
        public AudioTrack(int... args) {
            if (args[1] != 44100 || args[2] != 1 || args[3] != 2 || args[5] != MODE_STREAM)
                throw new AssertionError();
        }
        public static int getMinBufferSize(int... args) { return 4096; }
        private void check(String operation) {
            if (released) throw new AssertionError("Using released track");
            if (operation.equals(fault)) throw new IllegalStateException(operation);
        }
        public int write(byte[] data, int off, int len, int flags) {
            check("write");
            if (!playing || flags != WRITE_NON_BLOCKING || data[off] != 2 || data[off+2] != 3)
                throw new AssertionError();
            if (fault.equals("negative")) return -1;
            samples += len;
            queued += len;
            return len;
        }
        public int getPlayState() { return playing ? PLAYSTATE_PLAYING : 1; }
        public void play() { check("play"); playing = true; plays++; }
        public void pause() { check("pause"); playing = false; pauses++; }
        public void flush() {
            check("flush");
            if (playing) throw new AssertionError("Flushing a playing track");
            queued = 0;
            flushes++;
        }
        public void release() {
            check("release");
            released = true;
            queued = 0;
            releases++;
        }
    ''',
    'os.SystemClock': '''
        public static long elapsedRealtime() { return System.nanoTime()/1000000; }
        public static long uptimeMillis() { return elapsedRealtime(); }
        public static void sleep(long ms) {
            try { Thread.sleep(ms); } catch (InterruptedException e) { throw new AssertionError(e); }
        }
    ''',
    'net.LocalSocketAddress': '''
        public enum Namespace { FILESYSTEM }
        final String path;
        public LocalSocketAddress(String path, Namespace ns) { this.path = path; }
    ''',
    'net.LocalSocket': '''
        private java.nio.channels.SocketChannel channel;
        public void connect(LocalSocketAddress addr) throws IOException {
            channel = java.nio.channels.SocketChannel.open(java.net.StandardProtocolFamily.UNIX);
            channel.connect(java.net.UnixDomainSocketAddress.of(addr.path));
        }
        public void setSoTimeout(int timeout) {}
        public InputStream getInputStream() {
            return new InputStream() {
                public int read() throws IOException {
                    byte[] one = new byte[1];
                    return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
                }
                public int read(byte[] b, int off, int len) throws IOException {
                    return channel.read(java.nio.ByteBuffer.wrap(b, off, len));
                }
            };
        }
        public OutputStream getOutputStream() {
            return new OutputStream() {
                public void write(int b) throws IOException { write(new byte[]{(byte)b}); }
                public void write(byte[] b, int off, int len) throws IOException {
                    java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(b, off, len);
                    while (buf.hasRemaining()) channel.write(buf);
                }
            };
        }
        public void close() throws IOException { if (channel != null) channel.close(); }
    ''',
    'net.Uri': '''
        public static Uri fromFile(File f) { throw new UnsupportedOperationException(); }
        public static Uri parse(String s) { throw new UnsupportedOperationException(); }
        public String getScheme() { throw new UnsupportedOperationException(); }
        public String getPath() { throw new UnsupportedOperationException(); }
        public String getAuthority() { throw new UnsupportedOperationException(); }
        public String getEncodedQuery() { throw new UnsupportedOperationException(); }
        public List<String> getPathSegments() { throw new UnsupportedOperationException(); }
        public Uri normalizeScheme() { return this; }
        public Uri buildUpon() { return this; }
        public Uri fragment(String s) { return this; }
        public Uri build() { return this; }
    ''',
    'provider.DocumentsContract': '''
        public static android.net.Uri buildDocumentUri(String a, String b) { throw new UnsupportedOperationException(); }
    ''',
}
APP = {
    'config.ProfileModel': '',
    'config.SharedProfiles': 'public static void bindControls(Object p, Object o) {}',
    'input.PlatformControls': 'public static Object forEngine(String name) { return null; }',
    'handheld.ManagedGameLibrary': '''
        public ManagedGameLibrary(String engine, Class<?> activity) {}
        protected File root(Context c) { throw new UnsupportedOperationException(); }
        protected Properties load(File dir) { throw new UnsupportedOperationException(); }
        protected int platformId(Properties p) { return 0; }
        protected int firstCardId() { return 0; }
        protected String platformName(Properties p) { return null; }
        protected String variant(Properties p) { return null; }
        protected String filename(Properties p) { return null; }
        protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel p) {}
        protected void mergePackage(File stage, File target) throws IOException {}
        protected String inspect(Context c, File f, String name, Properties p) throws IOException { return null; }
    ''',
}


def generate(folder, *, lifecycle=False):
    files = []
    android = ANDROID.copy()
    if lifecycle:
        android['os.SystemClock'] = '''
            public static long now;
            public static long elapsedRealtime() { return now; }
            public static long uptimeMillis() { return now; }
            public static void sleep(long ms) { throw new AssertionError("Unexpected reconnect"); }
        '''
        android['net.LocalSocket'] = '''
            public static InputStream input;
            public static OutputStream output;
            public void connect(LocalSocketAddress addr) throws IOException {}
            public void setSoTimeout(int timeout) {}
            public InputStream getInputStream() { return input; }
            public OutputStream getOutputStream() { return output; }
            public void close() throws IOException { input.close(); output.close(); }
        '''
    for base, classes in [('android.', android), ('ru.playsoftware.j2meloader.', APP),
                          ('io.github.eriark.abyssme.pmb887x.', {
                              'PmbActivity': '',
                              'bridge.BuildConfig': 'public static final boolean PORTABLE = Boolean.getBoolean("portable");',
                          })]:
        for suffix, code in classes.items():
            package, name = (base + suffix).rsplit('.', 1)
            path = folder / (name + '.java')
            path.write_text(f'package {package};\nimport java.io.*;\nimport java.util.*;\n'
                            f'import android.content.Context;\npublic class {name} {{\n{code}\n}}\n')
            files.append(path)
    return files
