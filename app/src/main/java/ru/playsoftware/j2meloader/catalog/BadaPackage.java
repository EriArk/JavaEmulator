// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Recognizes a Wave application at the archive root or inside a distributor's folder. */
public final class BadaPackage {
    /** Null for native OSP. A non-null root locates the playable Marmalade package. */
    public final String marmaladeRoot;
    public final String nativeExecutable;
    private BadaPackage(String marmaladeRoot, String nativeExecutable) {
        this.marmaladeRoot = marmaladeRoot;
        this.nativeExecutable = nativeExecutable;
    }

    /** Match manifests and payloads under one package prefix, even inside a wrapper directory. */
    public static BadaPackage inspect(ZipFile zip) throws IOException {
        Set<String> nativeRoots = new HashSet<>();
        List<ZipEntry> executables = new ArrayList<>();
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) continue;
            String path = entry.getName();
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".s3e")) {
                // The S3E installer reads these manifest and directory names verbatim.
                String absolute = "/" + path;
                for (int data = absolute.indexOf("/Data/"); data >= 0; data = absolute.indexOf("/Data/", data + 1)) {
                    String prefix = path.substring(0, data);
                    if (zip.getEntry(prefix + "Info/application.xml") != null && zip.getEntry(prefix + "Info/manifest.xml") != null)
                        return new BadaPackage(prefix, null);
                }
            } else {
                int slash = lower.lastIndexOf('/');
                if (slash < 0) continue;
                String dir = lower.substring(0, slash + 1);
                String leaf = lower.substring(slash + 1);
                if ((leaf.equals("manifest.xml") || leaf.equals("appinfo.sys")) && inDirectory(dir, "info/"))
                    nativeRoots.add(dir.substring(0, dir.length() - 5));
                if (leaf.endsWith(".exe") && inDirectory(dir, "bin/")) executables.add(entry);
            }
        }
        for (ZipEntry exe : executables) {
            String path = exe.getName().toLowerCase(Locale.ROOT);
            String root = path.substring(0, path.lastIndexOf('/') + 1 - "bin/".length());
            if (nativeRoots.contains(root) && armExecutable(zip, exe)) return new BadaPackage(null, exe.getName());
        }
        return null;
    }
    private static boolean inDirectory(String path, String dir) {
        return path.equals(dir) || path.endsWith("/" + dir);
    }
    private static boolean armExecutable(ZipFile zip, ZipEntry entry) throws IOException {
        byte[] header = new byte[52];
        try (DataInputStream in = new DataInputStream(zip.getInputStream(entry))) {
            in.readFully(header);
        } catch (EOFException truncated) { return false; }
        // ELF32, little-endian, executable or shared object, EM_ARM.
        return header[0] == 0x7f && header[1] == 'E' && header[2] == 'L' && header[3] == 'F'
                && header[4] == 1 && header[5] == 1 && header[6] == 1
                && (header[16] == 2 || header[16] == 3) && header[17] == 0
                && header[18] == 40 && header[19] == 0;
    }

    private static native boolean hasBadaManifest(String source);
    private static native void convertRar(String source, String target) throws IOException;

    public static boolean hasRarDecoder() {
        try {
            System.loadLibrary("abyssbadarar");
            return true;
        } catch (UnsatisfiedLinkError unavailable) {
            return false;
        }
    }

    public static void unpack(File source, File output) throws IOException {
        if (!hasRarDecoder()) throw new IOException("Use a ZIP or OAP package with this bada build.");
        convertRar(source.getPath(), output.getPath());
    }
    static boolean containsCod(Context context, Uri uri) throws IOException {
        File input = null;
        File zip = File.createTempFile("cod-", ".zip", context.getCacheDir());
        try {
            File source;
            if ("file".equals(uri.getScheme())) source = new File(uri.getPath());
            else {
                input = File.createTempFile("cod-", ".rar", context.getCacheDir());
                try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                    if (in == null) throw new IOException("Cannot open archive");
                    Files.copy(in, input.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                source = input;
            }
            // Other platforms also accept RAR files and can have their own decoder.
            try { unpack(source, zip); }
            catch (IOException unsupported) { return false; }
            try (ZipFile files = new ZipFile(zip)) {
                return files.stream().anyMatch(e -> !e.isDirectory()
                        && e.getName().toLowerCase(Locale.ROOT).endsWith(".cod"));
            }
        } finally {
            if (input != null) Files.deleteIfExists(input.toPath());
            Files.deleteIfExists(zip.toPath());
        }
    }
    static boolean recognizesRar(Context context, Uri uri) throws IOException {
        if (!hasRarDecoder()) return false;
        if ("file".equals(uri.getScheme())) return hasBadaManifest(uri.getPath());
        File tmp = File.createTempFile("bada-", ".rar", context.getCacheDir());
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open archive");
            Files.copy(in, tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return hasBadaManifest(tmp.getPath());
        } finally { Files.deleteIfExists(tmp.toPath()); }
    }
}
