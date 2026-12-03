// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.ArchiveInputStream;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream;
import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.CompressorException;
import org.apache.commons.compress.compressors.CompressorStreamFactory;
import org.apache.commons.compress.utils.IOUtils;

/** Reads Qt launchers and prepares a private copy of Sharp's factory disk archive. */
public final class ZaurusMedia {
    private static final String SEED = "hdd1/.sys/hdimage2.tgz";
    private static final String START = "hdd2/QtPalmtop/qpe.sh";
    private static final String FONT = "hdd1/usr/QtPalmtop.rom/lib/fonts/";
    private static final int MAX_SEED = 64 * 1024 * 1024;
    private static String path(String name) {
        while (name.startsWith("./")) name = name.substring(2);
        return name;
    }
    private static BufferedInputStream buffered(InputStream in) { return new BufferedInputStream(in, 65536); }
    private static InputStream borrowed(InputStream in) {
        return new FilterInputStream(in) { @Override public void close() {} };
    }
    private static InputStream decoded(BufferedInputStream in) throws IOException {
        in.mark(2);
        int first = in.read(), second = in.read();
        in.reset();
        return first == 31 && second == 139 ? new GZIPInputStream(in, 65536) : in;
    }
    private static TarArchiveInputStream tar(File file) throws IOException {
        BufferedInputStream in = buffered(new FileInputStream(file));
        try { return new TarArchiveInputStream(decoded(in)); }
        catch (IOException ex) { in.close(); throw ex; }
    }
    private static byte[] bytes(InputStream in, long size, int limit) throws IOException {
        if (size < 0 || size > limit) throw new IOException("Archive member is too large");
        byte[] b = new byte[(int) size];
        new DataInputStream(in).readFully(b);
        return b;
    }

    private interface PayloadReader { void read(TarArchiveInputStream payload) throws IOException; }
    private static void payload(InputStream source, PayloadReader reader) throws IOException {
        try (BufferedInputStream raw = buffered(source)) {
            raw.mark(1);
            int first = raw.read(); raw.reset();
            try (ArchiveInputStream<?> pkg = first == '!' ? new ArArchiveInputStream(raw) : new TarArchiveInputStream(decoded(raw))) {
                ArchiveEntry part;
                while ((part = pkg.getNextEntry()) != null) {
                    String data = path(part.getName());
                    if (!data.equals("data.tar") && !data.startsWith("data.tar.")) continue;
                    BufferedInputStream content = buffered(borrowed(pkg));
                    try (TarArchiveInputStream tar = new TarArchiveInputStream(data.equals("data.tar") ? content :
                            new CompressorStreamFactory().createCompressorInputStream(content))) {
                        reader.read(tar);
                    } catch (CompressorException ex) { throw new IOException("Unreadable IPK payload",ex); }
                    return;
                }
            }
        }
        throw new IOException("No application payload in IPK");
    }
    public static Properties launcher(InputStream source, File artwork) throws IOException {
        Properties desktop = new Properties();
        Map<String,byte[]> images = new LinkedHashMap<>();
        payload(source, payload -> {
            long imageBytes = 0;
            TarArchiveEntry e;
            while ((e = payload.getNextEntry()) != null) {
                if (!e.isFile()) continue;
                String name = path(e.getName());
                if (desktop.isEmpty() && name.contains("QtPalmtop/apps/") && name.endsWith(".desktop")) {
                    Properties candidate = new Properties();
                    candidate.load(new InputStreamReader(new ByteArrayInputStream(bytes(payload,e.getSize(),65536)),StandardCharsets.UTF_8));
                    String exec = candidate.getProperty("Exec","");
                    if (!exec.isEmpty()) desktop.putAll(candidate);
                } else if (artwork != null && name.contains("QtPalmtop/pics/") && name.endsWith(".png") &&
                        e.getSize() <= 512 * 1024 && imageBytes + e.getSize() <= 2 * 1024 * 1024) {
                    images.put(name.substring(name.indexOf("QtPalmtop/pics/") + "QtPalmtop/pics/".length()),
                            bytes(payload,e.getSize(),512*1024));
                    imageBytes += e.getSize();
                }
            }
        });
        if (desktop.isEmpty()) throw new IOException("No Sharp Zaurus Qtopia launcher in this IPK");
        if (artwork != null) {
            String icon = desktop.getProperty("Icon","");
            byte[] data = images.get(icon.endsWith(".png") ? icon : icon + ".png");
            if (data != null) Files.write(artwork.toPath(),data);
        }
        return desktop;
    }

    private static void put(TarArchiveOutputStream out, TarArchiveEntry entry, InputStream in) throws IOException {
        out.putArchiveEntry(entry);
        if (in != null) IOUtils.copy(in, out);
        out.closeArchiveEntry();
    }
    private static void putBytes(TarArchiveOutputStream out, TarArchiveEntry entry, byte[] b) throws IOException {
        TarArchiveEntry replacement = new TarArchiveEntry(entry.getName());
        replacement.setMode(entry.getMode()); replacement.setUserId(entry.getLongUserId());
        replacement.setGroupId(entry.getLongGroupId()); replacement.setModTime(entry.getModTime());
        replacement.setSize(b.length);
        put(out,replacement,new ByteArrayInputStream(b));
    }
    private static TarArchiveOutputStream output(OutputStream out) throws IOException {
        TarArchiveOutputStream tar = new TarArchiveOutputStream(new GZIPOutputStream(out,65536));
        tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
        return tar;
    }
    private static String quote(String value) { return "'" + value.replace("'", "'\\''") + "'"; }

    private static String gamePath(TarArchiveEntry entry) {
        String name = path(entry.getName());
        if (!entry.isFile() || name.contains("/../") || name.endsWith("/..")) return null;
        for (String prefix : new String[]{"opt/QtPalmtop/","home/QtPalmtop/","usr/QtPalmtop/"})
            if (name.startsWith(prefix)) return "hdd2/QtPalmtop/" + name.substring(prefix.length());
        return null;
    }
    private static void parents(TarArchiveOutputStream out, String file, Set<String> dirs) throws IOException {
        int slash = file.lastIndexOf('/');
        if (slash < 0) return;
        String parent = file.substring(0,slash);
        if (dirs.add(parent)) {
            parents(out,parent,dirs);
            TarArchiveEntry dir = new TarArchiveEntry(parent + "/");
            dir.setMode(0755);
            put(out,dir,null);
        }
    }
    private static byte[] install(byte[] source, File game, List<String> args) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        boolean hook = false;
        Set<String> installed = new HashSet<>();
        Set<String> dirs = new HashSet<>();
        payload(new FileInputStream(game), data -> {
            TarArchiveEntry entry;
            while ((entry = data.getNextEntry()) != null) {
                String target = gamePath(entry);
                if (target != null) installed.add(target);
            }
        });
        try (TarArchiveInputStream in = new TarArchiveInputStream(new GZIPInputStream(new ByteArrayInputStream(source)));
             TarArchiveOutputStream out = output(result)) {
            TarArchiveEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.isDirectory()) dirs.add(path(e.getName()).replaceFirst("/+$",""));
                if (!path(e.getName()).equals(START)) {
                    if (!installed.contains(path(e.getName()))) put(out,e,e.isFile() ? in : null);
                    continue;
                }
                String script = new String(bytes(in,e.getSize(),131072),StandardCharsets.UTF_8);
                String marker = "nice survive -l 6 runqpe $QPEUSER $QPEGROUP >/dev/null 2>&1";
                int pos = script.indexOf(marker);
                if (pos < 0) throw new IOException("Unrecognized Sharp Qtopia startup script");
                StringBuilder cmd = new StringBuilder("export QWS_SIZE=640x480\n");
                cmd.append("if ! command -v ").append(quote(args.get(0))).append(" >/dev/null 2>&1; then\n")
                        .append("    ipkg -force-defaults install /hdd2/abyss-game.ipk >/dev/ttyS0 2>&1\nfi\n");
                for (String arg : args) cmd.append(quote(arg)).append(' ');
                cmd.append("-qws >/dev/ttyS0 2>&1\n").append(marker);
                putBytes(out,e,(script.substring(0,pos) + cmd + script.substring(pos + marker.length())).getBytes(StandardCharsets.UTF_8));
                hook = true;
            }
            if (!hook) throw new IOException("Sharp factory seed is missing its Qtopia startup script");
            payload(new FileInputStream(game), data -> {
                TarArchiveEntry entry;
                while ((entry = data.getNextEntry()) != null) {
                    String target = gamePath(entry);
                    if (target == null) continue;
                    parents(out,target,dirs);
                    TarArchiveEntry copy = new TarArchiveEntry(target);
                    copy.setMode(entry.getMode()); copy.setSize(entry.getSize());
                    put(out,copy,data);
                }
            });
            TarArchiveEntry ipk = new TarArchiveEntry("hdd2/abyss-game.ipk");
            ipk.setSize(game.length()); ipk.setMode(0644);
            try (InputStream data = new FileInputStream(game)) { put(out,ipk,data); }
        }
        return result.toByteArray();
    }
    public static void checkSystem(File file) throws IOException {
        boolean seed = false, list = false;
        try (TarArchiveInputStream in = tar(file)) {
            TarArchiveEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (!e.isFile() || e.getSize() == 0) continue;
                String n = path(e.getName());
                seed |= n.equals(SEED);
                list |= n.equals("hdd1/.sys/hdlist1.dat");
            }
        }
        if (!seed || !list) throw new IOException("Use a complete SL-C3000 HDD1 archive containing .sys/hdimage2.tgz and .sys/hdlist1.dat");
    }
    public static void prepare(File firmware, File game, List<String> args, File target) throws IOException {
        TreeMap<Integer,byte[]> latin = new TreeMap<>();
        try (TarArchiveInputStream in = tar(firmware)) {
            TarArchiveEntry e;
            while ((e = in.getNextEntry()) != null) {
                String n = path(e.getName());
                if (n.startsWith(FONT + "helvetica_") && n.endsWith("_50_t10.qpf") && e.isFile()) {
                    String size = n.substring((FONT+"helvetica_").length(),n.length()-"_50_t10.qpf".length());
                    if (size.matches("[0-9]{1,4}")) latin.put(Integer.parseInt(size),bytes(in,e.getSize(),512*1024));
                }
            }
        }
        boolean seed = false;
        try (TarArchiveInputStream in = tar(firmware); TarArchiveOutputStream out = output(new FileOutputStream(target))) {
            TarArchiveEntry e;
            while ((e = in.getNextEntry()) != null) {
                String n = path(e.getName());
                if (n.equals(SEED) && e.isFile()) {
                    putBytes(out,e,install(bytes(in,e.getSize(),MAX_SEED),game,args));
                    seed = true;
                } else if (e.isFile() && e.getSize() <= 10 && !latin.isEmpty() &&
                        n.startsWith(FONT+"lcfont_") && n.endsWith("_50_t10.qpf")) {
                    String size = n.substring((FONT+"lcfont_").length(),n.length()-"_50_t10.qpf".length());
                    if (!size.matches("[0-9]{1,4}")) { put(out,e,in); continue; }
                    int height = Integer.parseInt(size);
                    int nearest = Collections.min(latin.keySet(), Comparator.comparingInt(k -> Math.abs(k-height)));
                    putBytes(out,e,latin.get(nearest));
                } else put(out,e,e.isFile() ? in : null);
            }
            if (!seed) throw new IOException("Use the complete SL-C3000 HDD1 archive with .sys/hdimage2.tgz");
        }
    }
    static boolean matches(InputStream in) {
        if (in == null) return false;
        try { launcher(in,null); return true; }
        catch (IOException | RuntimeException invalid) { return false; }
    }
    public static List<String> arguments(Properties desktop) throws IOException {
        return Arrays.asList(LinuxPhoneDeb.arguments(desktop.getProperty("Exec"),desktop).split("\n"));
    }
    private ZaurusMedia() {}
}
