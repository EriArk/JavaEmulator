// SPDX-License-Identifier: GPL-3.0-only
// Run from the repository root with a JDK and the restored build/iphone directory.
import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.tools.*;

/** Type-check the real iPhone activity against staged SDL declarations without an Android SDK. */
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

    private static JavacTask task(List<JavaFileObject> files) {
        return (JavacTask) COMPILER.getTask(null, null, ERRORS, List.of("-proc:none"), null, files);
    }

    // Keep the declared types, visibility, overrides and inheritance. Omit implementation bodies
    // and unrelated Android interfaces so javac only needs the small API surface below.
    private static void project(Path file, String members) throws IOException {
        String name = file.getFileName().toString();
        String text = Files.readString(file);
        JavacTask parser = task(List.of(source(name, text)));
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
        stub("android.view.SurfaceHolder", "{ public native Surface getSurface(); }");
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

    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Expected the restored build/iphone directory");
        Path sdl = Path.of(args[0], "sdl-java/org/libsdl/app");
        dependencies();
        String lifecycle = "onCreate onPause onResume onDestroy onWindowFocusChanged onConfigurationChanged dispatchKeyEvent";
        project(sdl.resolve("SDLActivity.java"), lifecycle + " mBrokenLibraries mLayout getLibraries getArguments"
                + " createSDLSurface setOrientationBis nativeSetenv onNativeTouch");
        project(sdl.resolve("SDLSurface.java"), "<init>");
        project(Path.of("app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java"),
                lifecycle + " keys setSpeed pauseCore stopCore frame presentedFrames framebufferGeometry width height"
                + " exited guestSurface directTouchFirst multiTouch guestTouch prepareSession sessionStarted fail");
        Path host = Path.of("engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneActivity.java");
        sources.add(source("IphoneActivity.java", Files.readString(host)));
        task(sources).analyze();
        for (var diagnostic : ERRORS.getDiagnostics()) {
            if (diagnostic.getKind() == Diagnostic.Kind.ERROR) throw new IllegalStateException(diagnostic.toString());
        }
        System.out.println("IphoneActivity type-check passed against staged SDL and shared host declarations");
    }
}
