// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import android.content.Context;
import android.util.Xml;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import ru.playsoftware.j2meloader.catalog.BadaPackage;

/** Only Bin, Info and read-only Res from a single Wave package. */
final class OspArchive {
    static final int WIDTH = 800, HEIGHT = 480;
    private static final int MIB = 1024 * 1024;
    private final SortedMap<String, ZipEntry> files = new TreeMap<>();
    private final ZipEntry executable;

    static boolean nativeGame(Properties info) {
        return "osp".equals(info.getProperty("badaEngine"));
    }

    private OspArchive(ZipFile zip, BadaPackage wave) throws IOException {
        if (wave == null || wave.nativeExecutable == null)
            throw new IOException("Choose a native Samsung bada package.");
        String path = wave.nativeExecutable;
        String prefix = path.substring(0, path.lastIndexOf('/') - 3);
        long bytes = 0;
        if (zip.size() > 16384) throw new IOException("Too many files in the bada package.");
        Set<String> names = new HashSet<>();
        for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            if (entry.isDirectory() || !name.regionMatches(true, 0, prefix, 0, prefix.length())) continue;
            String relative = name.substring(prefix.length());
            int slash = relative.indexOf('/');
            if (slash == -1) continue;
            String group = relative.substring(0, slash).toLowerCase(Locale.ROOT);
            if (!group.equals("bin") && !group.equals("res") && !group.equals("info")) continue;
            for (String component : name.split("/", -1)) {
                if (component.isEmpty() || component.equals(".") || component.equals("..")
                        || component.contains("\\") || component.contains(":") || component.indexOf(0) >= 0)
                    throw new IOException("Invalid bada package path");
            }
            if (group.equals("bin")) {
                if (relative.toLowerCase(Locale.ROOT).endsWith(".exe") && !name.equals(path))
                    throw new IOException("Choose a bada package with one native executable.");
                if (!name.equals(path)) continue;
                relative = "Bin/application.exe";
            } else if (group.equals("info")) relative = relative.toLowerCase(Locale.ROOT);
            else relative = "Res" + relative.substring(slash);
            int max = group.equals("bin") ? 64 * MIB : group.equals("info") ? MIB : 128 * MIB;
            if (entry.getSize() < 0 || entry.getSize() > max || (bytes += entry.getSize()) > 512 * MIB)
                throw new IOException("Unsupported bada package size");
            if (!names.add(relative.toLowerCase(Locale.ROOT))) throw new IOException("Duplicate bada package path");
            files.put(relative, entry);
        }
        executable = files.get("Bin/application.exe");
        if (executable == null) throw new IOException("Missing bada executable.");
    }

    private static void copy(ZipFile zip, ZipEntry entry, OutputStream out) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            byte[] block = new byte[32768];
            long left = entry.getSize();
            for (int n; (n = in.read(block)) != -1;) {
                if ((left -= n) < 0) throw new IOException("Oversized bada package entry");
                out.write(block, 0, n);
            }
            if (left != 0) throw new IOException("Truncated bada package entry");
        }
    }

    private void metadata(ZipFile zip, File directory, Properties info) throws IOException {
        ZipEntry entry = files.get("info/application.xml");
        if (entry == null) return;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        copy(zip, entry, bytes);
        String icon = "Application.png";
        int inIcon = -1;
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new ByteArrayInputStream(bytes.toByteArray()), null);
            for (int e = parser.next(); e != XmlPullParser.END_DOCUMENT; e = parser.next()) {
                int depth = parser.getDepth();
                if (e == XmlPullParser.START_TAG) {
                    String tag = parser.getName();
                    if ("Name".equals(tag) && depth == 2) BadaLibrary.readName(parser, info);
                    if ("MainMenu".equals(tag)) inIcon = depth;
                } else if (e == XmlPullParser.TEXT) {
                    String text = parser.getText().trim();
                    if (text.isEmpty()) continue;
                    if (inIcon > 0 && text.toLowerCase(Locale.ROOT).endsWith(".png")) {
                        icon = text;
                        inIcon = -1;
                    }
                } else if (e == XmlPullParser.END_TAG) {
                    if (depth == inIcon) inIcon = -1;
                }
            }
        } catch (XmlPullParserException e) { throw new IOException("Invalid bada application metadata.", e); }
        ZipEntry art = files.get("Res/" + icon);
        if (art != null && art.getSize() > 0 && art.getSize() <= 4 * MIB)
            try (OutputStream out = new FileOutputStream(new File(directory, "icon.png"))) { copy(zip, art, out); }
    }

    static String inspect(Context context, ZipFile zip, BadaPackage wave, Properties info, File directory)
            throws IOException {
        OspArchive pkg = new OspArchive(zip, wave);
        Path program = Files.createTempFile(context.getCacheDir().toPath(), "bada-osp-", ".exe");
        try {
            try (OutputStream out = Files.newOutputStream(program)) { copy(zip, pkg.executable, out); }
            info.setProperty("badaFloat", OspCore.inspect(program.toString()) ? "hard" : "soft");
        } catch (LinkageError error) {
            throw new IOException("The native bada player is unavailable in this build.", error);
        } finally { Files.deleteIfExists(program); }
        pkg.metadata(zip, directory, info);
        info.setProperty("badaEngine", "osp");
        info.setProperty("width", Integer.toString(WIDTH));
        info.setProperty("height", Integer.toString(HEIGHT));
        // A wrapper, ZIP ordering, recompression or an OAP suffix must not split saves.
        MessageDigest hash;
        try { hash = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        OutputStream discard = new OutputStream() {
            @Override public void write(int b) {}
            @Override public void write(byte[] b, int off, int len) {}
        };
        try (DataOutputStream out = new DataOutputStream(new DigestOutputStream(discard, hash))) {
            out.writeUTF("Samsung bada OSP");
            for (Map.Entry<String, ZipEntry> file : pkg.files.entrySet()) {
                out.writeUTF(file.getKey());
                out.writeLong(file.getValue().getSize());
                copy(zip, file.getValue(), out);
            }
        }
        StringBuilder id = new StringBuilder();
        for (byte b : hash.digest()) id.append(String.format(Locale.ROOT, "%02x", b & 255));
        return id.toString();
    }

    static File stage(File archive, File session) throws IOException {
        Path root = session.toPath();
        Files.createDirectory(root.resolve("Res"));
        try (ZipFile zip = new ZipFile(archive)) {
            OspArchive pkg = new OspArchive(zip, BadaPackage.inspect(zip));
            for (Map.Entry<String, ZipEntry> file : pkg.files.entrySet()) {
                if (file.getKey().startsWith("info/")) continue;
                Path path = root.resolve(file.getKey()).normalize();
                if (!path.startsWith(root)) throw new IOException("Invalid OSP file.");
                Files.createDirectories(path.getParent());
                try (OutputStream out = Files.newOutputStream(path, java.nio.file.StandardOpenOption.CREATE_NEW)) {
                    copy(zip, file.getValue(), out);
                }
            }
        }
        return new File(session, "Bin/application.exe");
    }
}
