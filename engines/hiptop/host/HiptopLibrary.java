// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.hiptop;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import ru.playsoftware.j2meloader.catalog.HiptopPackage;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class HiptopLibrary extends ManagedGameLibrary {
    public HiptopLibrary() { super("hiptop", HiptopActivity.class); }
    protected String platformName(Properties p) { return "Danger Hiptop / Sidekick"; }
    protected int platformId(Properties p) { return 68; }
    protected String variant(Properties p) { return p.getProperty("format"); }
    protected String filename(Properties p) { return "game.pkg"; }
    protected int firstCardId() { return -868000000; }

    static String digest(InputStream stream) throws IOException {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            for (int n; (n = stream.read(buf)) != -1;) hash.update(buf, 0, n);
            return hex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static String hex(byte[] bytes) {
        StringBuilder hex = new StringBuilder();
        for (byte b : bytes) hex.append(String.format(Locale.ROOT,"%02x",b & 255));
        return hex.toString();
    }
    static String bundleName(InputStream input, long size, boolean handset) throws IOException {
        byte[] h = new byte[256];
        new DataInputStream(input).readFully(h);
        ByteBuffer v = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        String magic = new String(h,0,8,StandardCharsets.US_ASCII);
        if (!(magic.equals("BNDLV1.d") || (!handset && magic.equals("BNDLV2.4"))) ||
                v.getInt(8) != size || (v.getInt(180) > 0) != handset)
            throw new IOException("Unsupported or incomplete Hiptop game package");
        int end = 48;
        while (end < 112 && h[end] != 0) end++;
        String name = new String(h,48,end-48,StandardCharsets.US_ASCII);
        if (!name.matches("[A-Za-z0-9_.$-]+")) throw new IOException("Invalid Danger bundle name");
        return name;
    }
    @Override protected String inspect(Context c, File file, String filename, Properties info) throws IOException {
        if (filename.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            File original = new File(file.getParentFile(),"original");
            try (ZipFile zip = new ZipFile(file)) {
                if (!HiptopPackage.simulator(zip)) {
                    ZipEntry entry = HiptopPackage.wrapped(zip);
                    if (entry == null) throw new IOException("Select an individual Hiptop game bundle or simulator JAR");
                    try (InputStream in = zip.getInputStream(entry)) { Files.copy(in,original.toPath()); }
                }
            }
            if (original.isFile()) Files.move(original.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        String name;
        boolean raw;
        try (InputStream in = new FileInputStream(file)) { raw = in.read() == 'B'; }
        if (raw) {
            try (InputStream in = new FileInputStream(file)) { name = bundleName(in,file.length(),true); }
            try (InputStream in = new BufferedInputStream(new FileInputStream(file))) { HiptopResources.read(in,file.length(),file.getParentFile(),info); }
        } else try (ZipFile zip = new ZipFile(file)) {
            ZipEntry app = zip.getEntry("application.dat");
            if (app == null || zip.stream().noneMatch(e -> e.getName().endsWith(".class")))
                throw new IOException("Choose a Hiptop simulator game with application.dat and Java classes");
            try (InputStream in = zip.getInputStream(app)) { name = bundleName(in,app.getSize(),false); }
            try (InputStream in = zip.getInputStream(app)) { HiptopResources.read(in,app.getSize(),file.getParentFile(),info); }
        }
        info.setProperty("bundle", name);
        info.setProperty("format", raw ? "Handset" : "Simulator");
        try (InputStream in = new FileInputStream(file)) { return digest(in); }
    }
    static File system(Context c) { return new File(StoragePaths.library(c),"hiptop/system/runtime.zip"); }
    private static String handsetMap(File game) {
        // Match player.js even for older cards without format metadata. Simulator JARs use classes.
        if (!game.isFile()) return null;
        byte[] header = new byte[48];
        try (DataInputStream in = new DataInputStream(new FileInputStream(game))) {
            in.readFully(header);
        } catch (IOException unavailable) {
            return null; // Replacing the system pack cannot repair a missing game.
        }
        return header[0] == 'B' ? "maps/" + hex(Arrays.copyOfRange(header, 32, 48)) + ".json" : null;
    }
    @Override protected String missingSystemFile(Context c, String id, String format) {
        String missing = "Hiptop system pack (.zip)";
        File pack = system(c);
        if (!pack.isFile()) return missing;
        try (ZipFile zip = new ZipFile(pack)) {
            verifyEntries(zip);
            String map = handsetMap(new File(new File(root(c), id), "game.pkg"));
            if (map != null) {
                ZipEntry entry = zip.getEntry(map);
                if (entry == null || entry.isDirectory() || entry.getSize() <= 0) return missing;
            }
            // Bound work on the launcher thread. Startup still verifies large manifests and the worker.
            ZipEntry manifest = zip.getEntry("hiptop.json");
            if (manifest.getSize() <= 0) return missing;
            if (manifest.getSize() <= 64 * 1024) {
                try (DataInputStream in = new DataInputStream(zip.getInputStream(manifest))) {
                    byte[] bytes = new byte[(int) manifest.getSize()];
                    in.readFully(bytes);
                    verifyManifest(zip, bytes, map);
                }
            }
            return null;
        } catch (IOException | IllegalArgumentException | SecurityException unavailable) {
            return missing;
        }
    }
    static Properties details(File dir) throws IOException { return load(dir); }
    static final String WORKER = "99c8af39df55ff5b1e61d67d10f8dd0df7d37ac676d0fc59ba4929c952cc07a3";
    private static void verifyEntries(ZipFile zip) throws IOException {
        for (String name : new String[]{"hiptop.json","worker.js","library.jar","websim.jar","simulator.jar","rt-pack.dat","rt.json",
                "jre-lib/tzdb.dat","jre-lib/currency.data","jre-lib/calendars.properties","state/FLASH.Settings.out","state/DangerM2SimulatorProperties"}) {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null || entry.isDirectory()) throw new IOException("Incomplete Hiptop runtime: missing " + name);
        }
    }
    static void verify(ZipFile zip) throws IOException {
        verifyEntries(zip);
        try (InputStream in = zip.getInputStream(zip.getEntry("worker.js"))) {
            if (!WORKER.equals(digest(in))) throw new IOException("Choose the Hiptop system pack for this AbyssME version");
        }
        try (InputStream in = zip.getInputStream(zip.getEntry("hiptop.json"))) {
            verifyManifest(zip, ru.playsoftware.j2meloader.util.IOUtils.toByteArray(in), null);
        }
    }
    private static void verifyManifest(ZipFile zip, byte[] bytes, String map) throws IOException {
        try {
            JSONObject manifest = new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            if (manifest.getInt("version") != 1) throw new IOException("Unsupported Hiptop system pack");
            JSONArray files = manifest.getJSONArray("files");
            boolean matched = map == null;
            for (int i = 0; i < files.length(); i++) {
                String name = files.getString(i);
                if (zip.getEntry(name) == null) throw new IOException("Missing " + name);
                if (name.equals(map)) matched = true;
            }
            if (!matched) throw new IOException("Missing " + map);
        } catch(JSONException malformed) { throw new IOException("Invalid Hiptop system manifest",malformed); }
    }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        File target = system(c);
        Files.createDirectories(target.getParentFile().toPath());
        Path stage = Files.createTempFile(target.getParentFile().toPath(),"runtime-", ".tmp");
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if(in == null) throw new IOException("Cannot open Hiptop system pack");
            Files.copy(in,stage,StandardCopyOption.REPLACE_EXISTING);
            try (ZipFile zip = new ZipFile(stage.toFile())) { verify(zip); }
            Files.move(stage,target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(stage); }
    }
}
