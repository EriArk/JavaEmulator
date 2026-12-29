// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

final class BadaRuntime {
    private static final Set<String> cleaned = new HashSet<>();

    private BadaRuntime() {}

    static File newSession(Context context) throws IOException {
        return newSession(context, false);
    }

    static synchronized File newSession(Context context, boolean osp) throws IOException {
        Path cache = context.getCacheDir().toPath();
        String prefix = osp ? "bada-osp-session-" : "bada-session-";
        if (!cleaned.contains(prefix)) {
            // A force-stop kills the worker before it can remove its extracted Data tree.
            try (DirectoryStream<Path> stale = Files.newDirectoryStream(cache, prefix + "*")) {
                for (Path path : stale) remove(path.toFile());
            }
            cleaned.add(prefix);
        }
        return Files.createTempDirectory(cache, prefix).toFile();
    }

    static synchronized File prepare(Context c) throws IOException {
        String hash;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(c.getAssets().open("bada/revision")))) {
            hash = reader.readLine();
        }
        if (hash == null || !hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid bada runtime revision");
        Path parent = new File(c.getCodeCacheDir(), "bada").toPath();
        Path target = parent.resolve(hash);
        if (Files.isDirectory(target)) return target.toFile();
        Files.createDirectories(parent);
        Path stage = Files.createTempDirectory(parent, "install-");
        try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(c.getAssets().open("bada/runtime.zip")))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null;) {
                Path dest = stage.resolve(e.getName()).normalize();
                if (!dest.startsWith(stage)) throw new IOException("Invalid runtime asset");
                if (e.isDirectory()) Files.createDirectories(dest);
                else {
                    Files.createDirectories(dest.getParent());
                    Files.copy(in, dest);
                }
            }
            Files.move(stage, target, StandardCopyOption.ATOMIC_MOVE);
            try (DirectoryStream<Path> previous = Files.newDirectoryStream(parent)) {
                for (Path path : previous) {
                    if (!path.equals(target)) remove(path.toFile());
                }
            }
        } finally { if (Files.exists(stage)) remove(stage.toFile()); }
        return target.toFile();
    }
    static void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }
    static Process start(Context c, File root, File temp, File game, File saves, int width, int height) throws IOException {
        String executable = new File(c.getApplicationInfo().nativeLibraryDir, "libbadapython.so").toString();
        ProcessBuilder builder = new ProcessBuilder(executable, "-u", new File(root,"android_player.py").toString(),
                game.toString(), saves.toString(), String.valueOf(width), String.valueOf(height));
        builder.directory(root);
        Map<String,String> env = builder.environment();
        String libs = new File(root, "lib").toString();
        env.put("PYTHONHOME", root.toString());
        env.put("PYTHONPATH", new File(root, "mod").toString());
        env.put("PYTHONDONTWRITEBYTECODE", "1");
        env.put("LD_LIBRARY_PATH", libs);
        env.put("LIBUNICORN_PATH", libs);
        env.put("LIBCAPSTONE_PATH", libs);
        env.put("TMPDIR", temp.toString());
        return builder.start();
    }
}
