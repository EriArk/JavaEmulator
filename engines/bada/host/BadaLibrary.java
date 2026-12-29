// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bada;

import android.content.Context;
import android.util.Xml;
import io.github.eriark.abyssme.bada.bridge.BuildConfig;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.BadaPackage;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class BadaLibrary extends ManagedGameLibrary {
    public BadaLibrary() { super("bada", BadaActivity.class); }
    @Override protected String platformName(Properties p) { return "Samsung bada"; }
    @Override protected int platformId(Properties p) { return 67; }
    @Override protected String variant(Properties p) { return OspArchive.nativeGame(p) ? "Native OSP" : "Marmalade"; }
    @Override protected String activityName(Properties p) {
        return OspArchive.nativeGame(p) ? OspActivity.class.getName() : BadaActivity.class.getName();
    }
    @Override protected String filename(Properties p) { return "game.zip"; }
    @Override protected int firstCardId() { return -867000000; }
    File directory(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Choose an installed bada game");
        return new File(root(c), id);
    }
    static Properties details(File directory) throws IOException { return load(directory); }

    // Both engines can have a plain Name or a set of translated labels.
    static void readName(XmlPullParser xml, Properties info) throws IOException, XmlPullParserException {
        int depth = xml.getDepth();
        String name = null;
        boolean english = false;
        for (int e = xml.next(); e != XmlPullParser.END_DOCUMENT; e = xml.next()) {
            if (e == XmlPullParser.END_TAG && xml.getDepth() == depth) break;
            if (e == XmlPullParser.START_TAG) english = "English".equalsIgnoreCase(xml.getName());
            if (e == XmlPullParser.END_TAG) english = false;
            if (e == XmlPullParser.TEXT && (name == null || english)) {
                String text = xml.getText().trim();
                if (!text.isEmpty()) name = text;
            }
        }
        if (name != null) info.setProperty("title", name);
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        try (DataInputStream stream = new DataInputStream(new FileInputStream(file))) {
            if (stream.readInt() == 0x52617221) {
                File output = new File(file.getParentFile(), "converted.zip");
                BadaPackage.unpack(file, output);
                Files.move(output.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        try (ZipFile zip = new ZipFile(file)) {
            BadaPackage wave = BadaPackage.inspect(zip);
            if (wave == null) throw new IOException("Choose a Samsung bada game package.");
            String prefix = wave.marmaladeRoot;
            if (prefix == null) {
                if (!BuildConfig.HAS_OSP)
                    throw new IOException("This game uses native Samsung bada APIs (OSP). The installed engine supports Marmalade games.");
                return OspArchive.inspect(context, zip, wave, info, file.getParentFile());
            }
            if (!BuildConfig.HAS_MARMALADE)
                throw new IOException("This package requires the Samsung bada Marmalade player.");
            String icon = "Application.png";
            try (InputStream in = zip.getInputStream(zip.getEntry(prefix + "Info/application.xml"))) {
                XmlPullParser xml = Xml.newPullParser();
                xml.setInput(in, null);
                for (int e = xml.next(); e != XmlPullParser.END_DOCUMENT; e = xml.next()) {
                    if (e != XmlPullParser.START_TAG) continue;
                    if (xml.getName().equals("Name") && xml.getDepth() == 2) readName(xml, info);
                    else if (xml.getName().equals("Type1")) icon = xml.nextText().trim();
                }
            } catch (XmlPullParserException e) { throw new IOException("Invalid bada application manifest", e); }
            ZipEntry artwork = zip.getEntry(prefix + "Res/" + icon);
            if (artwork != null && artwork.getSize() > 0 && artwork.getSize() <= 4 * 1024 * 1024) {
                try (InputStream in = zip.getInputStream(artwork)) {
                    Files.copy(in, new File(file.getParentFile(), "icon.png").toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            // Some landscape games specify their native surface in the Marmalade resource pack name.
            Pattern resolution = Pattern.compile(".*[_-]([1-9][0-9]{2,3})x([1-9][0-9]{2,3})\\.dz", Pattern.CASE_INSENSITIVE);
            java.security.MessageDigest digest;
            try { digest = java.security.MessageDigest.getInstance("SHA-256"); }
            catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
            List<? extends ZipEntry> entries = Collections.list(zip.entries());
            entries.sort(Comparator.comparing(ZipEntry::getName));
            DataOutputStream identity = new DataOutputStream(new java.security.DigestOutputStream(
                    new OutputStream() { public void write(int b) {} }, digest));
            for (ZipEntry entry : entries) {
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) continue;
                String path = entry.getName().substring(prefix.length());
                if (!path.startsWith("Data/") && !path.startsWith("Info/")) continue;
                identity.writeUTF(path);
                identity.writeLong(entry.getSize());
                identity.writeLong(entry.getCrc());
                Matcher match = resolution.matcher(path);
                if (match.matches()) {
                    info.setProperty("width", match.group(1));
                    info.setProperty("height", match.group(2));
                }
            }
            StringBuilder id = new StringBuilder();
            for (byte b : digest.digest()) id.append(String.format(Locale.ROOT, "%02x", b & 255));
            return id.toString();
        }
    }
}
