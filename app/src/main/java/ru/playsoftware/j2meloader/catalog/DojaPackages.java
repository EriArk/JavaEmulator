// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.graphics.BitmapFactory;
import com.android.dx.cf.direct.DirectClassFile;
import com.android.dx.rop.cst.CstType;
import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.woesss.j2me.jar.Descriptor;

public final class DojaPackages {
    public static final int SHELF = 34;
    public static final int STAR_SHELF = 50;
    private static final String STAR_ENTRY = "Star-AppClass";
    private static final String ENTRY = "DoJa-AppClass";
    private DojaPackages() {}

    public static Descriptor readJam(File file) throws IOException {
        if (file.length() > 1024 * 1024) throw new IOException("DoJa descriptor is too large");
        return readJam(Files.readAllBytes(file.toPath()));
    }
    private static Descriptor readJam(byte[] bytes) throws IOException {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.indexOf('\ufffd') >= 0) text = new String(bytes, Charset.forName("Windows-31J"));
        Map<String,String> fields = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String line : text.split("[\\r\\n]+")) {
            int split = line.indexOf('=');
            if (split > 0) fields.put(line.substring(0, split).replace("\ufeff","").trim(), line.substring(split+1).trim());
        }
        boolean star = fields.containsKey("AppType");
        if (star && !"FullApp".equalsIgnoreCase(fields.get("AppType")))
            throw new IOException("Unsupported Star application type: " + fields.get("AppType"));
        String prefix = star ? "Star-" : "DoJa-";
        String main = fields.get("AppClass");
        if (main == null || main.isEmpty()) throw new IOException("Missing DoJa AppClass");
        Descriptor d = descriptor(main, fields.getOrDefault("AppName",main), fields.getOrDefault("AppVer","1.0"), star);
        for (Map.Entry<String,String> field : fields.entrySet())
            d.getAttrs().put(prefix + field.getKey(),field.getValue());
        if (fields.containsKey("DrawArea")) d.getAttrs().put("MIDlet-Original-Display-Size",fields.get("DrawArea"));
        if (fields.containsKey("SPsize")) d.getAttrs().put(prefix + "SPsize",fields.get("SPsize"));
        d.getAttrs().put(Descriptor.MIDLET_JAR_URL,fields.getOrDefault("PackageURL", main + ".jar"));
        return d;
    }
    private static Descriptor descriptor(String main,String title,String version, boolean star) throws IOException {
        Descriptor d = new Descriptor("MIDlet-Name: " + title + "\nMIDlet-Vendor: " + (star ? "Star i-appli" : "i-mode") + "\nMIDlet-Version: "
                + version + "\nMIDlet-1: " + title + ", , " + main, false);
        d.getAttrs().put(star ? STAR_ENTRY : ENTRY,main);
        return d;
    }
    public static boolean isDoja(Descriptor d) { return d != null && d.getAttrs().containsKey(ENTRY); }
    public static boolean isStar(Descriptor d) { return d != null && d.getAttrs().containsKey(STAR_ENTRY); }
    public static int indexedShelf(android.content.Context context, android.net.Uri uri) throws IOException {
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open JAM");
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] block = new byte[4096];
            for (int n; (n = in.read(block)) != -1;) {
                if (data.size() + n > 1024 * 1024) throw new IOException("JAM is too large");
                data.write(block, 0, n);
            }
            return isStar(readJam(data.toByteArray())) ? STAR_SHELF : SHELF;
        }
    }
    public static void mark(File dir, Descriptor d) throws IOException {
        File starFile = new File(dir, ".star");
        if (isStar(d)) starFile.createNewFile();
        else Files.deleteIfExists(starFile.toPath());
        File file = new File(dir, ".doja");
        if (isDoja(d)) file.createNewFile();
        else Files.deleteIfExists(file.toPath());
    }
    public static boolean installed(File dir) { return BuildConfig.DOJA_PROBE && new File(dir,".doja").isFile(); }

    /** Resolve a sibling through the provider when a folder grant includes both files. */
    public static android.net.Uri sibling(android.content.Context context, android.net.Uri uri, String leaf) {
        if (!android.provider.DocumentsContract.isTreeUri(uri) || leaf.contains("/") || leaf.contains("\\")) return null;
        try {
            android.provider.DocumentsContract.Path path = android.provider.DocumentsContract.findDocumentPath(context.getContentResolver(),uri);
            if (path == null || path.getPath().size() < 2) return null;
            List<String> ids = path.getPath();
            android.net.Uri children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(uri,ids.get(ids.size()-2));
            String[] cols = {android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME};
            try (android.database.Cursor cursor = context.getContentResolver().query(children,cols,null,null,null)) {
                while (cursor != null && cursor.moveToNext())
                    if (leaf.equalsIgnoreCase(cursor.getString(1)))
                        return android.provider.DocumentsContract.buildDocumentUriUsingTree(uri,cursor.getString(0));
            }
        } catch (IOException | RuntimeException unavailable) { /* The normal picker can request the JAR. */ }
        return null;
    }

    /** A DoJa JAR often has no MIDP manifest. Use its declared entry or its unique IApplication subclass. */
    public static Descriptor fromJar(File jar, Descriptor jam) throws IOException {
        try (ZipFile zip = new ZipFile(jar)) {
            Descriptor d = jam;
            if (d == null) {
                d = findMain(zip);
                if (d == null) return null;
            }
            String entry = d.getAttrs().get(isStar(d) ? STAR_ENTRY : ENTRY).replace('.','/') + ".class";
            if (zip.getEntry(entry) == null) throw new IOException("JAR is missing DoJa AppClass " + entry);
            String prefix = isStar(d) ? "Star-" : "DoJa-";
            String icon = d.getAttrs().get(prefix + "AppIcon");
            if (icon != null && zip.getEntry(icon) != null) d.getAttrs().put("MIDlet-Icon", icon);
            // Some early games supply full-screen title art, useful for the initial game-area preset.
            ZipEntry intro = zip.getEntry("intro.gif");
            if (intro != null) try (InputStream in = zip.getInputStream(intro)) {
                BitmapFactory.Options opt = new BitmapFactory.Options();
                opt.inJustDecodeBounds = true;
                BitmapFactory.decodeStream(in, null, opt);
                if (opt.outWidth >= 96 && opt.outHeight >= 96 && opt.outWidth <= 640 && opt.outHeight <= 640) {
                    d.getAttrs().putIfAbsent("MIDlet-Icon",intro.getName());
                    if (!d.getAttrs().containsKey(prefix + "DrawArea"))
                        d.getAttrs().put("MIDlet-Original-Display-Size", opt.outWidth + "x" + opt.outHeight);
                }
            }
            return d;
        }
    }
    private static Descriptor findMain(ZipFile zip) throws IOException {
        Descriptor candidate = null;
        long total = 0;
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            long size = entry.getSize();
            if (size < 0 || size > 16L*1024*1024 || (total += size) > 256L*1024*1024)
                throw new IOException("Invalid class size in DoJa archive");
            byte[] bytes = new byte[(int)size];
            try (DataInputStream in = new DataInputStream(zip.getInputStream(entry))) { in.readFully(bytes); }
            try {
                DirectClassFile cf = new DirectClassFile(bytes, entry.getName(), false);
                cf.setAttributeFactory(com.android.dx.cf.direct.StdAttributeFactory.THE_ONE);
                CstType parent = cf.getSuperclass();
                if (parent == null || (cf.getAccessFlags() & 0x400) != 0) continue;
                String superclass = parent.getClassType().getDescriptor();
                boolean star = "Lcom/docomostar/StarApplication;".equals(superclass);
                if (!star && !"Lcom/nttdocomo/ui/IApplication;".equals(superclass)) continue;
                if (candidate != null) throw new IOException("Select the JAM to choose the DoJa application");
                String main = cf.getThisClass().getClassType().getClassName().replace('/','.');
                candidate = descriptor(main, main.substring(main.lastIndexOf('.') + 1), "1.0", star);
            } catch (RuntimeException e) { throw new IOException("Invalid Java class " + entry.getName(), e); }
        }
        return candidate;
    }
}
