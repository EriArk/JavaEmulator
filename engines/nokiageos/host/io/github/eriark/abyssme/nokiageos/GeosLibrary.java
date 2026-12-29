// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nokiageos;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.nokiageos.bridge.BuildConfig;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.GeosPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class GeosLibrary extends ManagedGameLibrary {
    static final Charset DOS = Charset.forName("IBM437");
    public GeosLibrary() {
        super("nokiageos", GeosActivity.class);
    }
    protected int firstCardId() {
        return -862000000;
    }
    protected int platformId(Properties p) {
        return 62;
    }
    protected String platformName(Properties p) {
        return "Nokia Communicator";
    }
    protected String variant(Properties p) {
        return "GEOS";
    }
    protected String filename(Properties p) {
        return "game.pkg";
    }
    static String path(String name) throws IOException {
        String path = name.replace('\\', '/').toUpperCase(Locale.ROOT);
        if (BuildConfig.PORTABLE && (path.length() > 1024 || path.split("/").length > 32))
            throw new IOException("GEOS package path is too long");
        for (String part : path.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")
                || part.matches("(?s).*[\\p{Cntrl}:*?\"<>|].*"))
                throw new IOException("Invalid GEOS package path");
        return path;
    }
    static void extract(InputStream in, File to, long limit) throws IOException {
        Files.createDirectories(to.getParentFile().toPath());
        try (OutputStream out = Files.newOutputStream(to.toPath(), StandardOpenOption.CREATE_NEW)) {
            byte[] b = new byte[65536];
            long size = 0;
            int n;
            while ((n = in.read(b)) != -1) {
                size += n;
                if (size > limit)
                    throw new IOException("File exceeds guest disk capacity");
                out.write(b, 0, n);
            }
        }
    }
    protected String inspect(Context c, File input, String name, Properties info) throws IOException {
        File payload = new File(input.getParentFile(), "payload");
        String title;
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(input, DOS)) {
                title = installPackage(zip, payload);
            }
        } else {
            try (InputStream in = new FileInputStream(input)) {
                title = GeosPackage.title(in);
            }
            if (title == null)
                throw new IOException("Choose a GEOS application or installation ZIP");
            File dest = new File(payload, "WORLD/EXTRAPPS/GAME.GEO");
            try (InputStream in = new FileInputStream(input)) {
                extract(in, dest, 32L << 20);
            }
        }
        info.setProperty("title", title);
        info.setProperty("guestTitle", title);
        return SourceIdentity.sha256(input);
    }
    private static String installPackage(ZipFile zip, File payload) throws IOException {
        if (BuildConfig.PORTABLE && zip.size() > 16384)
            throw new IOException("Too many GEOS package entries");
        Map<String, ZipEntry> entries = new LinkedHashMap<>();
        ZipEntry descriptor = null;
        for (ZipEntry e : Collections.list(zip.entries())) {
            if (e.isDirectory())
                continue;
            String key = path(e.getName());
            if (entries.put(key, e) != null && BuildConfig.PORTABLE)
                throw new IOException("Duplicate GEOS package filename");
            if (key.endsWith(".INS")) {
                if (descriptor != null)
                    throw new IOException("Choose one installation package at a time");
                descriptor = e;
            }
        }
        String title = null;
        if (descriptor != null) {
            if (descriptor.getSize() < 0 || descriptor.getSize() > 65536)
                throw new IOException("Invalid INS descriptor size");
            List<String> lines = new ArrayList<>();
            try (BufferedReader r =
                     new BufferedReader(new InputStreamReader(zip.getInputStream(descriptor), DOS))) {
                String line;
                while ((line = r.readLine()) != null)
                    lines.add(line.trim());
            }
            if (lines.size() < 8 || !lines.get(0).equalsIgnoreCase("GEOS Package Description File v1.0"))
                throw new IOException("Unknown GEOS installation descriptor");
            String folder = path(descriptor.getName());
            folder = folder.substring(0, folder.lastIndexOf('/') + 1);
            int pos = 5;
            while (pos < lines.size() && lines.get(pos).isEmpty())
                pos++;
            long bytes = 0;
            while (pos < lines.size() && !lines.get(pos).isEmpty()) {
                String source = folder + path(lines.get(pos++));
                if (pos >= lines.size())
                    throw new IOException("Missing destination in installation descriptor");
                String dest = path(lines.get(pos++));
                ZipEntry e = entries.get(source);
                if (e == null)
                    throw new IOException("Missing " + source);
                if (e.getSize() < 0 || (bytes += e.getSize()) > (32L << 20))
                    throw new IOException("Package exceeds disk capacity");
                try (InputStream in = zip.getInputStream(e)) {
                    extract(in, new File(payload, dest), e.getSize());
                }
                if (title == null && dest.startsWith("WORLD/EXTRAPPS/") && dest.endsWith(".GEO"))
                    try (InputStream in = zip.getInputStream(e)) {
                        title = GeosPackage.title(in);
                    }
                while (pos < lines.size() && lines.get(pos).isEmpty())
                    pos++;
            }
        } else {
            for (Map.Entry<String, ZipEntry> item : entries.entrySet()) {
                if (!item.getKey().endsWith(".GEO"))
                    continue;
                ZipEntry e = item.getValue();
                String app;
                try (InputStream in = zip.getInputStream(e)) {
                    app = GeosPackage.title(in);
                }
                if (app == null)
                    continue;
                if (title != null)
                    throw new IOException("Choose one application or its installation package");
                title = app;
                try (InputStream in = zip.getInputStream(e)) {
                    extract(in, new File(payload, "WORLD/EXTRAPPS/GAME.GEO"), 32L << 20);
                }
            }
        }
        if (title == null)
            throw new IOException("No native Communicator application found");
        return title;
    }
    @Override
    protected String missingSystemFile(Context c, String id, String format) {
        try {
            return GeosDisk.needsSystem(c, saves(c, id)) ? c.getString(R.string.platform_files_nokiageos) : null;
        } catch (IOException invalidPath) {
            // A target ZIP cannot repair the card or its storage path. Report it at open.
            return null;
        }
    }
    @Override
    public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        GeosDisk.install(c, uri);
    }
    private static File folder(File parent, String name) throws IOException {
        File dir = new File(parent, name);
        if (!Files.notExists(dir.toPath(), LinkOption.NOFOLLOW_LINKS)
                && !Files.isDirectory(dir.toPath(), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid Communicator folder: " + name);
        return dir;
    }
    private static File shelf(Context c) throws IOException {
        return folder(StoragePaths.library(c), "nokiageos");
    }
    static File system(Context c) throws IOException {
        return folder(shelf(c), "system");
    }
    private static String cardId(String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}"))
            throw new IOException("Choose an installed game");
        return id;
    }
    static File saves(Context c, String id) throws IOException {
        return folder(folder(shelf(c), "data"), cardId(id));
    }
    File card(Context c, String id) throws IOException {
        return folder(folder(shelf(c), "packages"), cardId(id));
    }
    Properties metadata(File dir) throws IOException {
        return load(dir);
    }
}
