// SPDX-License-Identifier: GPL-3.0-only
import android.os.Looper;
import dalvik.system.PathClassLoader;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Read-only removal preflight against a disposable copy of a prepared guest phone. */
public final class NgageRemovalProbe {
    public static void main(String[] args) throws Exception {
        // APK, native library directory, copied runtime, game UID, expected outcome.
        Looper.prepareMainLooper();
        ClassLoader loader = new PathClassLoader(args[0], args[1], NgageRemovalProbe.class.getClassLoader());
        Class<?> emulator = Class.forName("com.github.eka2l1.emu.Emulator", true, loader);
        emulator.getMethod("prepare", String.class).invoke(null, args[2]);
        long uid = Long.decode(args[3]);
        String expected = args[4];
        String[] apps = (String[]) emulator.getMethod("getLibraryApps").invoke(null);
        if (expected.equals("platform")) {
            boolean found = false;
            for (int i = 0; i < apps.length; i += 3)
                if (Long.parseLong(apps[i]) == uid && apps[i + 2].equals("N-Gage 2.0")) found = true;
            if (!found) throw new AssertionError("Game missing from library: " + Arrays.toString(apps));
        }
        Method inspect = emulator.getMethod("inspectRemoval", long.class, String.class);
        try {
            String[] plan = (String[]) inspect.invoke(null, uid, args[2]);
            if (plan.length < 8 || !(expected.equals("sis") || expected.equals("platform"))
                    || plan[1].startsWith("ngage2/") != expected.equals("platform"))
                throw new AssertionError("Unexpected plan for " + uid);
        } catch (InvocationTargetException error) {
            String diagnostic;
            switch (expected) {
                case "marker-only": diagnostic = "its installation could not be verified"; break;
                case "package-only": diagnostic = "its game registration could not be verified"; break;
                case "missing": diagnostic = "No matching installation was found"; break;
                case "protected": diagnostic = "System and platform applications"; break;
                default: throw error;
            }
            Throwable cause = error.getCause();
            if (!(cause instanceof IOException) || !cause.getMessage().contains(diagnostic)) throw error;
        }
        System.out.println("PASS " + expected + " " + uid);
        System.exit(0);
    }
}
