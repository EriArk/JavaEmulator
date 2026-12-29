// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import dalvik.system.DelegateLastClassLoader;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.concurrent.Callable;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class EngineLoader {
    static final String ENTRY = "io.github.eriark.abyssme.wp7.runtime.Open";
    private static ClassLoader loader;
    private static String activeGame;

    // Mono publishes Application.Context only for an Application instance. Android services
    // still come from the host, while file and class loading use the game process context.
    private static final class RuntimeApplication extends Application {
        RuntimeApplication(Context context) { attachBaseContext(context); }
    }

    static synchronized ClassLoader load(Application host, String id, Callable<File> game) {
        if (loader != null) {
            if (!activeGame.equals(id)) throw new IllegalStateException("Close the previous XNA game first");
            return loader;
        }
        try {
            long stamp = host.getPackageManager().getPackageInfo(host.getPackageName(), 0).lastUpdateTime;
            File cacheRoot = new File(host.getCodeCacheDir(), "wp7-runtime");
            Files.createDirectories(cacheRoot.toPath());
            File cache = new File(cacheRoot, Long.toString(stamp));
            File library = new File(cache, "arm64");
            File apk = new File(cache, "engine.apk");
            File saved = new File(game.call().getParentFile(), "saved");
            Files.createDirectories(saved.toPath());
            if (!apk.isFile()) {
                File pending = Files.createTempDirectory(cacheRoot.toPath(), "stage-").toFile();
                try {
                    unpack(host, pending);
                    Files.move(pending.toPath(), cache.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } finally { remove(pending); }
            }
            File[] previous = cacheRoot.listFiles();
            if (previous != null) for (File old : previous) if (!old.equals(cache)) remove(old);
            ClassLoader child = new DelegateLastClassLoader(apk.getPath(), library.getPath(), host.getClassLoader());
            ApplicationInfo info = new ApplicationInfo(host.getApplicationInfo());
            info.sourceDir = apk.getPath();
            info.publicSourceDir = apk.getPath();
            info.nativeLibraryDir = library.getPath();
            info.splitSourceDirs = null;
            info.splitPublicSourceDirs = null;
            Context env = new ContextWrapper(host) {
                @Override public File getFilesDir() { return saved; }
                @Override public ClassLoader getClassLoader() { return child; }
                @Override public ApplicationInfo getApplicationInfo() { return info; }
                @Override public String getPackageCodePath() { return apk.getPath(); }
            };
            System.setProperty("abyssme.wp7.nativeDir", library.getPath());
            child.loadClass("mono.MonoPackageManager")
                    .getMethod("LoadApplication", Context.class, ApplicationInfo.class, String[].class)
                    .invoke(null, new RuntimeApplication(env), info, new String[]{apk.getPath()});
            activeGame = id;
            loader = child;
            return child;
        } catch (Exception e) { throw new IllegalStateException("Cannot start XNA runtime", e); }
    }

    private static void unpack(Context host, File pending) throws java.io.IOException {
        File engine = new File(pending, "engine.apk");
        try (InputStream in = host.getAssets().open("wp7/engine.apk");
             OutputStream out = Files.newOutputStream(engine.toPath())) {
            if (!engine.setReadOnly()) throw new java.io.IOException("Cannot protect XNA runtime");
            copy(in, out);
        }
        File natives = new File(pending, "arm64");
        Files.createDirectory(natives.toPath());
        try (ZipFile zip = new ZipFile(engine)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().matches("lib/arm64-v8a/lib[A-Za-z0-9_+.\\-]+\\.so")) continue;
                File dest = new File(natives, new File(entry.getName()).getName());
                try (InputStream in = zip.getInputStream(entry);
                     OutputStream out = Files.newOutputStream(dest.toPath())) { copy(in, out); }
                if (!dest.setReadOnly()) throw new java.io.IOException("Cannot protect XNA dependency");
            }
        }
    }

    private static void remove(File file) throws java.io.IOException {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        Files.deleteIfExists(file.toPath());
    }

    private static void copy(InputStream input, OutputStream output) throws java.io.IOException {
        byte[] buf = new byte[65536];
        for (int n; (n = input.read(buf)) != -1;) output.write(buf, 0, n);
    }
}
