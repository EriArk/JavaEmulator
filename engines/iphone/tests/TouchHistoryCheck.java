// SPDX-License-Identifier: GPL-3.0-only
// Run from the repository root with java engines/iphone/tests/TouchHistoryCheck.java
import com.sun.source.tree.*;
import com.sun.source.util.JavacTask;
import com.sun.source.util.Trees;
import java.io.*;
import java.net.URI;
import java.nio.file.Path;
import java.util.*;
import javax.tools.*;

/** Exercise the shared finger router with the real default and iPhone history policies. */
class TouchHistoryCheck {
    private static final JavaCompiler COMPILER = ToolProvider.getSystemJavaCompiler();
    private static final List<String> OPTIONS = List.of("-proc:none");

    // Copy complete methods, including their bodies, without resolving Android dependencies.
    private static String methods(StandardJavaFileManager files, Path path, String... names) throws IOException {
        var parser = (JavacTask) COMPILER.getTask(null, files, null, OPTIONS, null, files.getJavaFileObjects(path));
        var unit = parser.parse().iterator().next();
        var positions = Trees.instance(parser).getSourcePositions();
        var source = unit.getSourceFile().getCharContent(false);
        var missing = new TreeSet<>(List.of(names));
        var code = new StringBuilder();
        for (Tree member : ((ClassTree) unit.getTypeDecls().get(0)).getMembers()) {
            if (member instanceof MethodTree method && missing.remove(method.getName().toString())) {
                code.append(source, (int) positions.getStartPosition(unit, method),
                        (int) positions.getEndPosition(unit, method)).append('\n');
            }
        }
        if (!missing.isEmpty()) throw new AssertionError(path + " missing " + missing);
        return code.toString();
    }

    public static void main(String[] args) throws Exception {
        Path shared = Path.of("app/src/main/java/ru/playsoftware/j2meloader/handheld");
        Path iphone = Path.of("engines/iphone/host/io/github/eriark/abyssme/iphone/IphoneActivity.java");
        Map<String, ByteArrayOutputStream> classes = new HashMap<>();
        try (var files = COMPILER.getStandardFileManager(null, null, null)) {
            String code = HARNESS.formatted(
                    methods(files, shared.resolve("HandheldActivity.java"), "useTouchHistory"),
                    methods(files, iphone, "useTouchHistory"),
                    methods(files, iphone, "guestTouch"),
                    methods(files, shared.resolve("HandheldScreen.java"), "routeFingers", "routeSample", "releaseFingers"));
            var source = new SimpleJavaFileObject(URI.create("mem:///HandheldScreen.java"), JavaFileObject.Kind.SOURCE) {
                @Override public CharSequence getCharContent(boolean ignored) { return code; }
            };
            var memory = new ForwardingJavaFileManager<>(files) {
                @Override public JavaFileObject getJavaFileForOutput(Location location, String name,
                        JavaFileObject.Kind kind, FileObject sibling) {
                    var bytes = new ByteArrayOutputStream();
                    classes.put(name, bytes);
                    return new SimpleJavaFileObject(URI.create("mem:///" + name + kind.extension), kind) {
                        @Override public OutputStream openOutputStream() { return bytes; }
                    };
                }
            };
            if (!COMPILER.getTask(null, memory, null, OPTIONS, null, List.of(source)).call())
                throw new AssertionError("Could not compile HandheldScreen touch methods");
        }
        var loader = new ClassLoader(ClassLoader.getPlatformClassLoader()) {
            @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
                if (!classes.containsKey(name)) throw new ClassNotFoundException(name);
                byte[] bytes = classes.get(name).toByteArray();
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
        ((Runnable) loader.loadClass("HandheldScreen").getConstructor().newInstance()).run();
        System.out.println("HandheldScreen touch history regression checks passed");
    }

    private static final String HARNESS = """
            import java.util.*;

            public class HandheldScreen implements Runnable {
                // Each pointer carries (x, y) pairs from oldest to current in view coordinates.
                record Pointer(int id, float... xy) {}
                record MotionEvent(int action, int index, Pointer... pointers) {
                    static final int ACTION_DOWN = 0, ACTION_UP = 1, ACTION_MOVE = 2, ACTION_CANCEL = 3,
                            ACTION_POINTER_DOWN = 5, ACTION_POINTER_UP = 6;
                    int getActionMasked() { return action; }
                    int getActionIndex() { return index; }
                    int getPointerCount() { return pointers.length; }
                    int getPointerId(int i) { return pointers[i].id; }
                    int getHistorySize() { return pointers[0].xy.length / 2 - 1; }
                    float getHistoricalX(int i, int h) { return pointers[i].xy[2*h]; }
                    float getHistoricalY(int i, int h) { return pointers[i].xy[2*h+1]; }
                    float getX(int i) { return getHistoricalX(i, getHistorySize()); }
                    float getY(int i) { return getHistoricalY(i, getHistorySize()); }
                }

                static class Matrix {
                    boolean invert(Matrix inverse) { return true; }
                    void mapPoints(float[] p) { p[0] -= 10; p[1] -= 20; }
                }
                static class Controls {
                    final Deck deck = new Deck();
                    static class Deck {
                        boolean containsKey(float x, float y) { return x == 50 && y == 60; }
                    }
                }
                static class Fingers extends TreeMap<Integer, float[]> {
                    int keyAt(int i) { return new ArrayList<>(keySet()).get(i); }
                    float[] valueAt(int i) { return get(keyAt(i)); }
                }

                record Touch(int id, int action, float x, float y) {}
                static Touch down(int id, float x, float y) { return new Touch(id, MotionEvent.ACTION_DOWN, x, y); }
                static Touch move(int id, float x, float y) { return new Touch(id, MotionEvent.ACTION_MOVE, x, y); }
                static Touch up(int id, float x, float y) { return new Touch(id, MotionEvent.ACTION_UP, x, y); }
                final List<Touch> events = new ArrayList<>();
                class HandheldActivity {
                    %s
                    void guestTouch(int id, int action, float x, float y) { events.add(new Touch(id, action, x, y)); }
                }
                class IphoneActivity extends HandheldActivity {
                    %s
                }
                class Sender extends IphoneActivity {
                    int directFingers;
                    boolean ready, closing, cursor;
                    void touch(int id, int action, float x, float y) { events.add(new Touch(id, action, x, y)); }
                    %s
                }
                HandheldActivity host;
                final int W = 100, H = 80;
                final Matrix stageToView = new Matrix();
                final Controls touch = new Controls();
                final Fingers fingers = new Fingers();
                %s

                void send(int action, int index, Pointer... pointers) {
                    routeFingers(new MotionEvent(action, index, pointers));
                }

                void expect(String step, Touch... expected) {
                    if (!events.equals(List.of(expected)))
                        throw new AssertionError(step + " expected " + List.of(expected) + ", got " + events);
                    events.clear();
                }

                void batch(boolean history) {
                    send(MotionEvent.ACTION_DOWN, 0, new Pointer(9, 11, 22));
                    send(MotionEvent.ACTION_POINTER_DOWN, 1, new Pointer(9, 11, 22), new Pointer(4, 41, 52));
                    expect("downs", down(9, 1, 2), down(4, 31, 32));

                    // The indices swap. Both fingers must finish each sample before the next one.
                    send(MotionEvent.ACTION_MOVE, 0,
                            new Pointer(4, 43, 54, 45, 56, 47, 58), new Pointer(9, 13, 24, 15, 26, 17, 28));
                    if (history) expect("iPhone batch", move(4, 33, 34), move(9, 3, 4),
                            move(4, 35, 36), move(9, 5, 6), move(4, 37, 38), move(9, 7, 8));
                    else expect("default batch", move(4, 37, 38), move(9, 7, 8));

                    send(MotionEvent.ACTION_POINTER_UP, 1, new Pointer(4, 47, 58), new Pointer(9, 19, 30));
                    send(MotionEvent.ACTION_MOVE, 0, new Pointer(4, 49, 60));
                    send(MotionEvent.ACTION_UP, 0, new Pointer(4, 50, 61, 51, 62));
                    expect("lift by ID", up(9, 9, 10), move(4, 39, 40), up(4, 41, 42));
                    releaseFingers();
                    expect("no stale IDs after up");
                }

                void filteredDowns() {
                    send(MotionEvent.ACTION_DOWN, 0, new Pointer(7, 50, 60));
                    send(MotionEvent.ACTION_POINTER_DOWN, 1, new Pointer(7, 50, 60), new Pointer(8, 110, 40));
                    send(MotionEvent.ACTION_MOVE, 0, new Pointer(7, 51, 61, 52, 62), new Pointer(8, 109, 40, 108, 40));
                    send(MotionEvent.ACTION_POINTER_UP, 0, new Pointer(7, 52, 62), new Pointer(8, 108, 40));
                    send(MotionEvent.ACTION_UP, 0, new Pointer(8, 108, 40));
                    expect("deck and outside starts stay ignored");
                }

                void cancel() {
                    send(MotionEvent.ACTION_DOWN, 0, new Pointer(4, 11, 22));
                    send(MotionEvent.ACTION_POINTER_DOWN, 1, new Pointer(4, 11, 22), new Pointer(9, 31, 42));
                    send(MotionEvent.ACTION_MOVE, 0, new Pointer(9, 33, 44), new Pointer(4, 5, 120));
                    expect("drag", down(4, 1, 2), down(9, 21, 22), move(9, 23, 24), move(4, 0, 79));
                    send(MotionEvent.ACTION_CANCEL, 0, new Pointer(9, 34, 45), new Pointer(4, 11, 22));
                    expect("cancel at last positions", up(4, 0, 79), up(9, 23, 24));
                    send(MotionEvent.ACTION_MOVE, 0, new Pointer(9, 31, 42));
                    releaseFingers();
                    expect("no stale IDs after cancel");
                }

                void endpoints() {
                    Sender sender = new Sender();
                    sender.guestTouch(0, MotionEvent.ACTION_DOWN, 2, 4);
                    sender.ready = true;
                    sender.guestTouch(0, MotionEvent.ACTION_UP, 7, 9);
                    expect("ignore a press before startup");
                    sender.guestTouch(31, MotionEvent.ACTION_DOWN, 11, 12);
                    sender.guestTouch(0, MotionEvent.ACTION_DOWN, 1, 2);
                    sender.guestTouch(31, MotionEvent.ACTION_UP, 19, 20);
                    sender.guestTouch(31, MotionEvent.ACTION_UP, 21, 22);
                    sender.guestTouch(0, MotionEvent.ACTION_UP, 7, 8);
                    expect("final points before SDL release", down(31, 11, 12), down(0, 1, 2),
                            move(31, 19, 20), up(31, 19, 20), move(0, 7, 8), up(0, 7, 8));
                    sender.guestTouch(32, MotionEvent.ACTION_DOWN, 9, 6);
                    sender.guestTouch(32, MotionEvent.ACTION_UP, 9, 6);
                    expect("controller zone", down(32, 9, 6), up(32, 9, 6));
                }

                @Override public void run() {
                    host = new HandheldActivity();
                    batch(false);
                    host = new IphoneActivity();
                    batch(true);
                    filteredDowns();
                    cancel();
                    endpoints();
                }
            }
            """;
}
