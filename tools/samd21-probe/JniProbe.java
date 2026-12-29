// SPDX-License-Identifier: GPL-3.0-only
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Run with -ea -Xcheck:jni against the portable bridge and the generated diagnostic. */
public final class JniProbe {
    private final Class<?> core;
    private final int[] pixels;

    JniProbe(boolean tiny) throws Exception {
        String name = tiny ? "tinyarcade.TinyCore" : "gamebuinometa.MetaCore";
        core = Class.forName("io.github.eriark.abyssme." + name);
        pixels = new int[tiny ? 96 * 64 : 160 * 128];
    }

    private boolean call(String name, Object... args) throws Exception {
        for (Method method : core.getDeclaredMethods()) {
            if (method.getName().equals(name)) {
                method.setAccessible(true);
                return Boolean.TRUE.equals(method.invoke(null, args));
            }
        }
        throw new AssertionError(name);
    }

    private void fresh() throws Exception {
        long until = System.nanoTime() + 4_000_000_000L;
        while (!call("frame", pixels)) {
            if (System.nanoTime() >= until || call("exited")) throw new AssertionError("No frame");
            Thread.sleep(4);
        }
    }

    private void run(Path folder, boolean diagnostic) throws Exception {
        Path data = Files.createDirectories(folder.resolve("data"));
        String game = folder.resolve("game.bin").toString();
        assert !call("start", game + ".missing", data.toString());
        for (int i = 0; i < 2; i++) {
            if (!call("start", game, data.toString())) throw new AssertionError(game);
            try {
                assert !call("frame", pixels);
                call("speed", 100);
                call("pause", false);
                fresh();
                if (diagnostic) {
                    assert pixels[0] == 0xffff0000 && pixels[1] == 0xff000000;
                    assert !call("frame", pixels);
                    call("pause", true);
                    call("button", 8, true);
                    Thread.sleep(45);
                    assert !call("frame", pixels);
                    call("pause", false);
                    fresh();
                    call("button", 8, false);
                    assert pixels[1] == 0xff00ff00;
                    assert !call("frame", pixels);
                } else {
                    boolean visible = false;
                    for (int j = 0; j < 8; j++) {
                        fresh();
                        visible |= Arrays.stream(pixels).distinct().limit(5).count() == 5;
                    }
                    assert visible;
                }
                assert !call("exited");
            } finally {
                call("stop");
            }
            assert Files.size(data.resolve("sd.img")) > 0;
            if (diagnostic) assert Files.size(data.resolve("flash.bin")) == 262144;
        }
        System.out.println(core.getSimpleName() + " " + (diagnostic ? "diagnostic" : "homebrew")
                + " PASS x2");
    }

    public static void main(String[] args) throws Exception {
        if (!JniProbe.class.desiredAssertionStatus()) throw new AssertionError("Enable assertions");
        for (int i = 0; i < 2; ++i) {
            JniProbe test = new JniProbe(i == 1);
            test.run(Path.of(args[i]), true);
            if (args.length == 4) test.run(Path.of(args[2 + i]), false);
        }
    }
}
