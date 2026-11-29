// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public class BrewLibrary extends ManagedGameLibrary {
    private static final long MAX_BYTES = 256L * 1024 * 1024;
    public BrewLibrary() { this("brew", BrewActivity.class); }
    protected BrewLibrary(String engine, Class<? extends BrewActivity> activity) { super(engine, activity); }
    @Override protected int platformId(Properties p) { return 54; }
    @Override protected String platformName(Properties p) { return "Qualcomm BREW"; }
    @Override protected String variant(Properties p) { return "BREW handset"; }
    @Override protected String filename(Properties p) { return "package.bin"; }
    @Override protected int firstCardId() { return -870000000; }

    File module(Context c, String id) throws IOException {
        File dir = new File(root(c), id);
        File content = new File(dir, "content");
        File mod = new File(content, load(dir).getProperty("module")).getCanonicalFile();
        if (!mod.toPath().startsWith(content.getCanonicalFile().toPath()) || !mod.isFile())
            throw new IOException("Installed module is missing");
        return mod;
    }

    private static native void convertRar(String source, String target) throws IOException;
    private static ZipFile openZip(File file) throws IOException {
        return new ZipFile(file, StandardCharsets.ISO_8859_1);
    }

    private static boolean rar(File file) throws IOException {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            return file.length() >= 7 && in.readInt() == 0x52617221;
        }
    }

    @Override public ExternalLibrary.Item install(Context c, Uri uri) throws IOException {
        String name = displayName(c, uri);
        String source = SourceIdentity.key(uri);
        File file = File.createTempFile("brew-", ".package", c.getCacheDir());
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot read package");
                copy(in, file, MAX_BYTES);
            }
            if (!rar(file)) try (ZipFile zip = openZip(file)) {
                boolean modules = zip.stream().anyMatch(e -> suffix(e, ".mod"));
                if (!modules) {
                    ExternalLibrary.Item first = null;
                    List<String> failures = new ArrayList<>();
                    long remaining = MAX_BYTES;
                    Enumeration<? extends ZipEntry> it = zip.entries();
                    while (it.hasMoreElements()) {
                        ZipEntry entry = it.nextElement();
                        if (!suffix(entry,".zip") && !suffix(entry,".rar")) continue;
                        if (entry.getSize() < 0 || entry.getSize() > remaining) throw new IOException("Collection exceeds import limit");
                        remaining -= entry.getSize();
                        try (InputStream input = zip.getInputStream(entry)) {
                            String filename = new File(entry.getName()).getName();
                            ExternalLibrary.Item item = installStream(c, filename, source + "/" + entry.getName(), input);
                            if (first == null) first = item;
                        } catch (NoModule ignored) { /* Expansion data has no applet. */ }
                        catch (IOException error) {
                            failures.add(entry.getName() + ": " + error.getMessage());
                            android.util.Log.w("AbyssBREW", "Import failed for " + entry.getName(), error);
                        }
                    }
                    if (!failures.isEmpty())
                        throw new IOException("Could not import " + failures.size() + " package(s): " + failures.get(0));
                    if (first != null) return first;
                }
            }
            try (InputStream in = new FileInputStream(file)) { return installStream(c,name,source,in); }
        } finally { Files.deleteIfExists(file.toPath()); }
    }

    private static class NoModule extends IOException {
        NoModule() { super("Choose a handset game ZIP or RAR containing its MOD and companion files"); }
    }
    private static boolean suffix(ZipEntry e, String ext) {
        return !e.isDirectory() && e.getName().toLowerCase(Locale.ROOT).endsWith(ext);
    }

    private static long copy(InputStream in, File file, long budget) throws IOException {
        byte[] buffer = new byte[32768];
        long size = 0;
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(file))) {
            for (int n; (n=in.read(buffer))!=-1;) {
                if ((size += n) > budget) throw new IOException("Package exceeds import limit");
                out.write(buffer,0,n);
            }
        }
        return size;
    }

    @Override protected String inspect(Context c, File input, String name, Properties info) throws IOException {
        File stage = input.getParentFile();
        File zipFile = input;
        if (rar(input)) {
            System.loadLibrary("abyssbrewrar");
            zipFile = new File(stage, "converted.zip");
            convertRar(input.getPath(),zipFile.getPath());
        }
        Path dir = Files.createDirectory(new File(stage,"content").toPath());
        try (ZipFile zip = openZip(zipFile)) {
            List<? extends ZipEntry> entries = Collections.list(zip.entries());
            if (entries.size() > 8192) throw new IOException("Too many package entries");
            List<String> modules = new ArrayList<>();
            List<BrewManifest> manifests = new ArrayList<>();
            long remaining = MAX_BYTES;
            for (ZipEntry entry : entries) {
                if (entry.isDirectory()) continue;
                String path = entry.getName().replace('\\','/');
                Path dest = dir.resolve(path).normalize();
                if (!dest.startsWith(dir) || dest.equals(dir) || Files.exists(dest))
                    throw new IOException("Invalid or duplicate package path: " + path);
                Files.createDirectories(dest.getParent());
                try (InputStream in = zip.getInputStream(entry)) {
                    remaining -= copy(in, dest.toFile(), remaining);
                }
                if (suffix(entry,".mod")) modules.add(dir.relativize(dest).toString());
                if (suffix(entry,".mif")) manifests.add(new BrewManifest(dest));
            }
            if (modules.isEmpty()) throw new NoModule();
            String archiveName = basename(name);
            String module = null;
            BrewManifest selected = null;
            for (BrewManifest manifest : manifests) {
                if (!manifest.applet()) continue;
                String base = basename(manifest.path.getFileName().toString());
                for (String path : modules) {
                    File mod = new File(path);
                    File parent = mod.getParentFile();
                    if (modules.size() == 1 || basename(mod.getName()).equalsIgnoreCase(base) ||
                            (parent != null && parent.getName().equalsIgnoreCase(base))) {
                        if (selected == null || base.equalsIgnoreCase(archiveName)) {
                            selected = manifest;
                            module = path;
                        }
                    }
                }
            }
            if (module == null && modules.size() != 1)
                throw new IOException("Cannot identify the main applet in " + name);
            if (module == null) module = modules.get(0);
            info.setProperty("title", selected == null ? archiveName : selected.title(archiveName));
            if (selected != null) selected.icon(stage);
            info.setProperty("module",module);
            info.setProperty("format","BREW");
            // A module can be repacked with different resources. Include every payload in
            // the identity, independent of compression method, archive order and timestamps.
            MessageDigest sha;
            try { sha = MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
            try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
                Iterator<Path> files = walk.filter(Files::isRegularFile).sorted().iterator();
                byte[] buffer = new byte[32768];
                while (files.hasNext()) {
                    Path f = files.next();
                    sha.update(dir.relativize(f).toString().getBytes(StandardCharsets.UTF_8)); sha.update((byte)0);
                    sha.update(java.nio.ByteBuffer.allocate(8).putLong(Files.size(f)).array());
                    try (InputStream in = Files.newInputStream(f)) {
                        for (int n; (n=in.read(buffer))!=-1;) sha.update(buffer,0,n);
                    }
                }
            }
            StringBuilder id = new StringBuilder();
            for (byte n : sha.digest()) id.append(String.format(Locale.ROOT,"%02x",n&255));
            return id.toString();
        } finally { if (!zipFile.equals(input)) Files.deleteIfExists(zipFile.toPath()); }
    }

    private static String basename(String s) {
        int dot = s.lastIndexOf('.');
        return dot > 0 ? s.substring(0,dot) : s;
    }
}
