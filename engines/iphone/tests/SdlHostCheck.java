// SPDX-License-Identifier: GPL-3.0-only
// Run from the repository root with a JDK and the restored build/iphone directory.
import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.Trees;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.tools.*;

/** Compile the real iPhone activity against staged SDL declarations and exercise its frame cache. */
class SdlHostCheck {
    private static final JavaCompiler COMPILER = ToolProvider.getSystemJavaCompiler();
    private static final DiagnosticCollector<JavaFileObject> ERRORS = new DiagnosticCollector<>();
    private static final List<JavaFileObject> sources = new ArrayList<>();
    private static final Set<String> imports = new HashSet<>(Set.of("java.io.*"));

    private static JavaFileObject source(String name, String content) {
        return new SimpleJavaFileObject(URI.create("mem:///" + name), JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignored) { return content; }
        };
    }

    private static JavacTask task(JavaFileManager manager, List<JavaFileObject> files) {
        return (JavacTask) COMPILER.getTask(null, manager, ERRORS, List.of("-proc:none"), null, files);
    }

    // The staged checkout can be read-only. Load only this compilation's host and test classes.
    private static ClassLoader compile() throws IOException {
        Map<String, ByteArrayOutputStream> classes = new HashMap<>();
        try (var files = new ForwardingJavaFileManager<>(COMPILER.getStandardFileManager(ERRORS, null, null)) {
            @Override public JavaFileObject getJavaFileForOutput(Location location, String name,
                    JavaFileObject.Kind kind, FileObject sibling) {
                var bytes = new ByteArrayOutputStream();
                classes.put(name, bytes);
                URI uri = URI.create("mem:///" + name.replace('.', '/') + kind.extension);
                return new SimpleJavaFileObject(uri, kind) {
                    @Override public OutputStream openOutputStream() { return bytes; }
                };
            }
        }) {
            boolean compiled = task(files, sources).call();
            for (var diagnostic : ERRORS.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) throw new IllegalStateException(diagnostic.toString());
            }
            if (!compiled) throw new IllegalStateException("iPhone host compilation failed");
        }
        return new ClassLoader(ClassLoader.getPlatformClassLoader()) {
            @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
                var output = classes.get(name);
                if (output == null) throw new ClassNotFoundException(name);
                byte[] bytes = output.toByteArray();
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
    }

    // Keep the declared types, visibility, overrides and inheritance. Omit implementation bodies
    // and unrelated Android interfaces so javac only needs the small API surface below.
    private static void project(Path file, String members) throws IOException {
        String name = file.getFileName().toString();
        String text = Files.readString(file);
        JavacTask parser = task(null, List.of(source(name, text)));
        CompilationUnitTree unit = parser.parse().iterator().next();
        var positions = Trees.instance(parser).getSourcePositions();
        ClassTree type = (ClassTree) unit.getTypeDecls().get(0);
        StringBuilder code = new StringBuilder("package " + unit.getPackageName() + ";\n");
        for (ImportTree item : unit.getImports()) {
            if (imports.contains(item.getQualifiedIdentifier().toString())) code.append(item);
        }
        code.append(type.getModifiers()).append("class ").append(type.getSimpleName())
                .append(" extends ").append(type.getExtendsClause()).append(" {\n");
        Set<String> wanted = Set.of(members.split(" "));
        Set<String> missing = new TreeSet<>(wanted);
        for (Tree member : type.getMembers()) {
            if (member instanceof VariableTree field && wanted.contains(field.getName().toString())) {
                missing.remove(field.getName().toString());
                code.append(field).append(";\n");
            }
            if (member instanceof MethodTree method && wanted.contains(method.getName().toString())) {
                missing.remove(method.getName().toString());
                int start = (int) positions.getStartPosition(unit, method);
                if (method.getBody() == null) {
                    code.append(text, start, (int) positions.getEndPosition(unit, method));
                } else {
                    code.append(text, start, (int) positions.getStartPosition(unit, method.getBody()))
                            .append("{ throw new AssertionError(); }");
                }
                code.append('\n');
            }
        }
        if (!missing.isEmpty()) throw new IllegalStateException(name + " missing " + missing);
        sources.add(source(name, code + "}"));
    }

    private static void stub(String name, String declaration) {
        int dot = name.lastIndexOf('.');
        imports.add(name);
        imports.add(name.substring(0, dot) + ".*");
        sources.add(source(name.replace('.', '/') + ".java",
                "package " + name.substring(0, dot) + "; public class " + name.substring(dot + 1) + " " + declaration));
    }

    private static void dependencies() {
        stub("android.content.Context", "{}");
        stub("android.content.res.Configuration", "{}");
        stub("android.content.Intent", "{ public native String getStringExtra(String key); }");
        stub("android.app.Activity", """
                extends android.content.Context {
                    public native android.content.Intent getIntent();
                    protected native void onCreate(android.os.Bundle state);
                    protected native void onPause();
                    protected native void onResume();
                    protected native void onDestroy();
                    public native void onWindowFocusChanged(boolean focus);
                    public native void onConfigurationChanged(android.content.res.Configuration config);
                    public native boolean dispatchKeyEvent(android.view.KeyEvent event);
                }""");
        stub("android.os.Bundle", "{}");
        stub("android.os.SystemClock", "{ public static native long uptimeMillis(); }");
        stub("android.os.Looper", "{ public static native Looper getMainLooper(); }");
        stub("android.os.Handler", "{ public Handler(Looper l) {} public native boolean post(Runnable r); }");
        stub("android.view.KeyEvent", "{}");
        stub("android.view.MotionEvent", "{ public static final int ACTION_DOWN=0, ACTION_UP=1, ACTION_MOVE=2; }");
        stub("android.view.View", """
                { public native int getWidth();
                  public native int getHeight();
                  public native ViewGroup.LayoutParams getLayoutParams();
                  public native void setLayoutParams(ViewGroup.LayoutParams params); }""");
        stub("android.view.ViewGroup", "extends View { public static class LayoutParams { public int width, height; } }");
        stub("android.view.SurfaceView", "extends View { public native SurfaceHolder getHolder(); }");
        stub("android.view.SurfaceHolder", """
                { public native Surface getSurface();
                  public native void addCallback(Callback callback);
                  public interface Callback {
                    void surfaceCreated(SurfaceHolder holder);
                    void surfaceDestroyed(SurfaceHolder holder);
                    void surfaceChanged(SurfaceHolder holder, int format, int width, int height);
                  }
                }""");
        stub("android.view.Surface", "{ public native boolean isValid(); }");
        stub("android.view.PixelCopy", """
                { public static final int SUCCESS=0;
                  public static native void request(SurfaceView v, android.graphics.Bitmap b,
                          java.util.function.IntConsumer listener, android.os.Handler h); }""");
        stub("android.graphics.Bitmap", """
                { public enum Config { ARGB_8888 }
                  public static native Bitmap createBitmap(int w, int h, Config c);
                  public native void getPixels(int[] p, int offset, int stride, int x, int y, int w, int h); }""");
        stub("javax.microedition.lcdui.Canvas", "{ public static final int KEY_UP=1, KEY_DOWN=2, KEY_LEFT=3, KEY_RIGHT=4, KEY_FIRE=5; }");
        stub("ru.playsoftware.j2meloader.input.ControllerInput", "{ public interface Sink { void press(int k); void release(int k); void repeat(int k); } }");
        stub("ru.playsoftware.j2meloader.config.Config", "{ public static native String getConfigsDir(); }");
        stub("ru.playsoftware.j2meloader.storage.StorageActivity", "{ public static native boolean guard(android.app.Activity a); }");
        stub("io.github.eriark.abyssme.storage.StoragePaths", "{ public static native java.io.File library(android.content.Context c); }");
        stub("io.github.eriark.abyssme.iphone.IphoneLibrary", """
                { public native java.io.File installed(android.content.Context c, String id);
                  public native java.util.Properties metadata(java.io.File dir); }""");
    }

    // The staged snapshot carries this single test file. Compile a same-package test alongside
    // the complete activity so javac checks each call to the production nested class.
    private static final String FRAME_CACHE_CHECK = """
            package io.github.eriark.abyssme.iphone;
            import io.github.eriark.abyssme.iphone.IphoneActivity.FrameCache;

            public final class FrameCacheCheck implements Runnable {
                private static void check(boolean condition, String message) {
                    if (!condition) throw new AssertionError("IphoneActivity.FrameCache " + message);
                }

                private static FrameCache withFrame() {
                    var cache = new FrameCache();
                    check(cache.begin(1), "refused the first copy");
                    check(cache.complete(true), "rejected the first successful copy");
                    check(cache.draw(-1), "skipped the first completed frame");
                    return cache;
                }

                private static void failedCopy() {
                    var cache = new FrameCache();
                    check(!cache.draw(-1), "drew before the first copy");
                    check(cache.begin(1), "refused the initial copy before a failure");
                    check(!cache.complete(false), "accepted a failed copy");
                    check(!cache.draw(10), "drew the cursor over a failed first frame");
                    check(cache.begin(1), "could not retry the failed serial");
                    check(cache.complete(true), "rejected a successful retry");
                    check(cache.draw(-1), "skipped the retried frame");
                    check(cache.begin(2), "refused the next swap after retry");
                    check(!cache.complete(false), "accepted a failed replacement");
                    check(!cache.draw(-1), "marked the frame dirty on failure");
                    check(cache.draw(10), "lost the previous frame on failure");
                }

                private static void swapDuringCopy() {
                    var cache = new FrameCache();
                    check(cache.begin(2), "refused the copy for swap 2");
                    check(!cache.begin(3), "started a second copy while swap 2 was pending");
                    check(cache.complete(true), "discarded swap 2 when swap 3 arrived");
                    check(!cache.begin(2), "copied the completed serial again");
                    check(cache.begin(3), "acknowledged swap 3 before copying it");
                    check(cache.draw(-1), "lost swap 2 while copying swap 3");
                    check(!cache.draw(-1), "drew swap 2 twice while waiting for swap 3");
                    check(cache.complete(true), "rejected the completion for swap 3");
                    check(cache.draw(-1), "skipped swap 3 with an unchanged cursor");
                }

                private static void holderChange() {
                    var cache = withFrame();
                    check(cache.begin(2), "refused the copy on the old holder");
                    cache.invalidate(false);
                    check(!cache.begin(3), "reused the target before the old holder callback");
                    check(!cache.complete(true), "accepted a stale holder callback");
                    check(!cache.draw(-1), "redrew after a stale holder callback");
                    check(cache.draw(30), "lost the last good frame on holder change");
                    check(cache.begin(1), "suppressed the same serial on a new holder");
                    check(cache.complete(true), "rejected the new holder's first copy");
                    check(cache.draw(30), "skipped the new holder's frame");
                }

                private static void resize() {
                    var cache = withFrame();
                    check(cache.begin(2), "refused the copy before resize");
                    cache.invalidate(true);
                    check(!cache.draw(48), "drew old dimensions on cursor movement after resize");
                    check(!cache.complete(true), "accepted a pre-resize callback");
                    check(!cache.draw(-1), "restored the old frame after resize");
                    check(cache.begin(2), "could not retry the interrupted serial after resize");
                    check(cache.complete(true), "rejected the resized copy");
                    check(cache.draw(-1), "skipped the first resized frame");
                }

                private static void cursorOnly() {
                    var cache = withFrame();
                    check(!cache.draw(-1), "redrew an unchanged frame");
                    check(cache.draw(0), "skipped showing the cursor at the origin");
                    check(!cache.draw(0), "redrew a stationary cursor");
                    check(cache.draw(102), "skipped cursor movement");
                    check(cache.draw(-1), "did not erase the cursor");
                    check(!cache.draw(-1), "redrew the hidden cursor");
                    check(!cache.begin(1), "cursor changes triggered a redundant copy");
                }

                private static void legacyCore() {
                    var cache = new FrameCache();
                    for (int pass = 1; pass <= 2; pass++) {
                        check(cache.begin(0), "suppressed serial zero on legacy pass " + pass);
                        check(!cache.begin(0), "overlapped legacy copies on pass " + pass);
                        check(cache.complete(true), "rejected legacy copy " + pass);
                        check(cache.draw(-1), "skipped legacy frame " + pass);
                        check(!cache.draw(-1), "drew legacy frame twice on pass " + pass);
                    }
                }

                @Override public void run() {
                    failedCopy();
                    swapDuringCopy();
                    holderChange();
                    resize();
                    cursorOnly();
                    legacyCore();
                }
            }
            """;

    public static void main(String[] args) throws IOException, ReflectiveOperationException {
        if (args.length != 1) throw new IllegalArgumentException("Expected the restored build/iphone directory");
        Path sdl = Path.of(args[0], "sdl-java/org/libsdl/app");
        dependencies();
        String lifecycle = "onCreate onPause onResume onDestroy onWindowFocusChanged onConfigurationChanged dispatchKeyEvent";
        project(sdl.resolve("SDLActivity.java"), lifecycle + " mBrokenLibraries mLayout getLibraries getArguments"
                + " createSDLSurface setOrientationBis nativeSetenv onNativeTouch");
        project(sdl.resolve("SDLSurface.java"), "<init>");
        project(Path.of("app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java"),
                lifecycle + " keys setSpeed pauseCore stopCore frame presentedFrames framebufferGeometry width height"
                + " exited guestSurface directTouchFirst multiTouch useTouchHistory guestTouch prepareSession sessionStarted fail");
        Path host = Path.of("engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneActivity.java");
        sources.add(source("IphoneActivity.java", Files.readString(host)));
        sources.add(source("FrameCacheCheck.java", FRAME_CACHE_CHECK));
        ClassLoader loader = compile();
        System.out.println("IphoneActivity type-check passed against staged SDL and shared host declarations");
        Class<?> check = loader.loadClass("io.github.eriark.abyssme.iphone.FrameCacheCheck");
        ((Runnable) check.getConstructor().newInstance()).run();
        System.out.println("IphoneActivity.FrameCache regression checks passed");
    }
}
