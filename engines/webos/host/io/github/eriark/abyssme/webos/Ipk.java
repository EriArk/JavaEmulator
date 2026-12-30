/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.webos;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.GZIPInputStream;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.ArchiveInputStream;
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.json.*;

final class Ipk {
    private static final String APPS = "usr/palm/applications/";
    static File resource(File root, String relative) throws IOException {
        File file = new File(root, relative).getCanonicalFile();
        if (!file.toPath().startsWith(root.getCanonicalFile().toPath()) || file.equals(root.getCanonicalFile()))
            throw new IOException("Invalid webOS resource path");
        return file;
    }
    static boolean nativeApp(JSONObject meta) {
        return "pdk".equalsIgnoreCase(meta.optString("type")) || "game".equalsIgnoreCase(meta.optString("type"));
    }
    private static boolean armExecutable(File file) throws IOException {
        byte[] h = new byte[20];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) { in.readFully(h); }
        catch (EOFException e) { return false; }
        return h[0] == 127 && h[1] == 'E' && h[2] == 'L' && h[3] == 'F' &&
                h[4] == 1 && h[5] == 1 && h[18] == 40 && h[19] == 0;
    }
    static JSONObject manifest(File app) throws IOException, JSONException {
        return new JSONObject(new String(Files.readAllBytes(new File(app, "appinfo.json").toPath()), StandardCharsets.UTF_8));
    }

    private static boolean supportedEntry(File dir, JSONObject meta) throws IOException {
        boolean nativeGame = nativeApp(meta);
        if (!nativeGame && !"web".equalsIgnoreCase(meta.optString("type", "web"))) return false;
        File main = resource(dir, meta.optString("main", "index.html"));
        if (!main.isFile()) throw new IOException("Missing webOS application entry");
        if (nativeGame && !armExecutable(main)) throw new IOException("This PDK entry requires a different executable format");
        return true;
    }
    private static boolean cached(File app) {
        if (!new File(app, "appinfo.json").isFile()) return false;
        try {
            JSONObject meta = manifest(app);
            return !meta.getString("id").isEmpty() && supportedEntry(app, meta);
        } catch (IOException | JSONException incomplete) {
            return false;
        }
    }

    static File application(Context c, File ipk, String hash) throws IOException {
        File cache = new File(c.getCacheDir(), "webos-apps");
        Files.createDirectories(cache.toPath());
        File ready = new File(cache, hash);
        if (cached(ready)) return ready;
        File staging = Files.createTempDirectory(cache.toPath(), "unpack-").toFile();
        try {
            unpack(ipk, staging);
            File selected = null;
            for (File dir : staging.listFiles()) {
                if (!new File(dir, "appinfo.json").isFile()) continue;
                JSONObject meta = manifest(dir);
                if (!dir.getName().equals(meta.getString("id"))) throw new IOException("IPK application ID mismatch");
                if (!supportedEntry(dir, meta)) continue;
                if (selected != null) throw new IOException("IPK contains multiple applications");
                selected = dir;
            }
            if (selected == null) throw new IOException("No supported webOS application in this IPK");
            // A partial cache can survive eviction. Retire it only after validating its replacement.
            if (ready.exists() && !cached(ready)) {
                File old = Files.createTempDirectory(staging.toPath(), "old-").resolve("app").toFile();
                if (!ready.renameTo(old) && ready.exists() && !cached(ready))
                    throw new IOException("Cannot replace incomplete webOS application");
            }
            if (!selected.renameTo(ready) && !cached(ready)) throw new IOException("Cannot prepare webOS application");
            return ready;
        } catch (JSONException e) { throw new IOException("Invalid webOS app manifest", e); }
        finally { discard(staging); }
    }
    private static void discard(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) discard(f);
        dir.delete();
    }
    private static String name(String path) {
        while (path.startsWith("./")) path = path.substring(2);
        if (path.startsWith("/")) path = path.substring(1);
        return path;
    }
    private static void unpack(File ipk, File staging) throws IOException {
        try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(ipk))) {
            input.mark(2);
            boolean gzip = input.read() == 31 && input.read() == 139;
            input.reset();
            try (ArchiveInputStream<?> outer = gzip ? new TarArchiveInputStream(new GZIPInputStream(input)) : new ArArchiveInputStream(input)) {
                for (ArchiveEntry member; (member = outer.getNextEntry()) != null;) {
                    String path = name(member.getName());
                    if (!path.equals("data.tar.gz") && !path.equals("data.tar")) continue;
                    InputStream data = path.endsWith(".gz") ? new GZIPInputStream(outer) : outer;
                    try (TarArchiveInputStream tar = new TarArchiveInputStream(data)) {
                        for (TarArchiveEntry file; (file = tar.getNextEntry()) != null;) {
                            String entry = name(file.getName());
                            if (!file.isFile() || file.isSymbolicLink() || file.isLink() || !entry.startsWith(APPS)) continue;
                            String relative = entry.substring(APPS.length());
                            if (relative.contains("\\") || java.util.Arrays.asList(relative.split("/")).contains(".."))
                                throw new IOException("Invalid webOS archive path");
                            File dest = resource(staging, relative);
                            Files.createDirectories(dest.getParentFile().toPath());
                            Files.copy(tar, dest.toPath());
                        }
                    }
                    return;
                }
            }
        }
        throw new IOException("Missing IPK data archive");
    }
}
