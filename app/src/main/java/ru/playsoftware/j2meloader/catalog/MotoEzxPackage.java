/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** Read the Motorola desktop entry and keep regular game files in a guest-only ZIP. */
public final class MotoEzxPackage {
    public static final int SHELF = 87;
    private static final long LIMIT = 256L << 20;
    private MotoEzxPackage() {}

    public static boolean extension(String name) {
        String s = name.toLowerCase(Locale.ROOT);
        return s.endsWith(".mpkg") || s.endsWith(".pkg");
    }
    public static ZipEntry wrapped(ZipFile zip) throws IOException {
        ZipEntry found = null;
        for (ZipEntry e : Collections.list(zip.entries())) {
            if (e.isDirectory() || !extension(e.getName()) || e.getSize() > LIMIT) continue;
            try (InputStream in = zip.getInputStream(e)) {
                if (!matches(in)) continue;
            }
            if (found != null) throw new IOException("Select one Motorola game package");
            found = e;
        }
        return found;
    }
    public static boolean matches(InputStream in) {
        if (in == null) return false;
        try { scan(in, null, new Properties()); return true; }
        catch (IOException invalid) { return false; }
    }
    private static String path(String path) throws IOException {
        while (path.startsWith("./")) path = path.substring(2);
        if (path.isEmpty() || path.startsWith("/") || path.contains("\\") || path.matches("(?s).*\\p{Cntrl}.*")
                || Arrays.asList(path.split("/", -1)).stream().anyMatch(s -> s.isEmpty() || s.equals("..") || s.equals(".")))
            throw new IOException("Invalid path in Motorola game package");
        return path;
    }
    public static void scan(InputStream source, File output, Properties info) throws IOException {
        Map<String, Properties> desktops = new LinkedHashMap<>();
        List<String> programs = new ArrayList<>();
        int count = 0;
        long size = 0;
        byte[] bytes = new byte[32768];
        try (TarArchiveInputStream tar = new TarArchiveInputStream(new GZIPInputStream(source));
             ZipOutputStream zip = output == null ? null : new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))) {
            TarArchiveEntry e;
            while ((e = tar.getNextTarEntry()) != null) {
                if (++count > 32768 || e.getSize() < 0 || e.getSize() > LIMIT - size)
                    throw new IOException("Motorola package exceeds import capacity");
                size += e.getSize();
                if (e.isDirectory()) continue;
                if (!e.isFile() || e.isLink() || e.isSymbolicLink()) continue;
                String file = path(e.getName());
                if (zip != null) {
                    ZipEntry dest = new ZipEntry(file);
                    dest.setTime(0);
                    zip.putNextEntry(dest);
                }
                byte[] head = new byte[(int)Math.min(e.getSize(), 52)];
                new DataInputStream(tar).readFully(head);
                if (zip != null) zip.write(head);
                if (head.length == 52 && head[0] == 127 && head[1]=='E' && head[2]=='L' && head[3]=='F'
                        && head[4]==1 && head[5]==1 && head[16]==2 && head[18]==40 && head[39]==0)
                    programs.add(file);
                boolean desktop = file.toLowerCase(Locale.ROOT).endsWith(".desktop") && e.getSize() < 65536;
                ByteArrayOutputStream text = desktop ? new ByteArrayOutputStream() : null;
                if (desktop) text.write(head);
                if (zip != null || desktop) {
                    int n;
                    while ((n = tar.read(bytes)) != -1) {
                        if (zip != null) zip.write(bytes,0,n);
                        if (desktop) text.write(bytes,0,n);
                    }
                }
                if (zip != null) zip.closeEntry();
                if (desktop) {
                    Properties fields = new Properties();
                    for (String line : text.toString("UTF-8").split("\n")) {
                        int eq = line.indexOf('=');
                        if (eq > 0) fields.setProperty(line.substring(0,eq).trim(),line.substring(eq+1).trim());
                    }
                    if (fields.containsKey("Exec")) desktops.put(file,fields);
                }
            }
        }
        for (Map.Entry<String,Properties> item : desktops.entrySet()) {
            String prefix = item.getKey().substring(0,item.getKey().lastIndexOf('/')+1);
            Properties desktop = item.getValue();
            String exec = desktop.getProperty("Exec").replaceFirst("^\\./","");
            String entry = prefix + exec;
            if (!programs.contains(entry)) {
                List<String> adjacent = new ArrayList<>();
                for (String elf : programs)
                    if (elf.substring(0,elf.lastIndexOf('/')+1).equals(prefix)) adjacent.add(elf);
                if (adjacent.size()!=1) continue;
                entry = adjacent.get(0);
            }
            info.setProperty("entry",entry);
            info.setProperty("title",desktop.getProperty("Name",new File(entry).getName()));
            if (output != null) {
                try (ZipFile zip = new ZipFile(output)) {
                    for (String key : new String[]{"BigIcon","Icon"}) {
                        String icon = desktop.getProperty(key,"");
                        ZipEntry art = zip.getEntry(prefix + icon);
                        if (art == null || art.getSize() > (2 << 20) || !icon.toLowerCase(Locale.ROOT).endsWith(".png")) continue;
                        try (InputStream in = zip.getInputStream(art)) {
                            Files.copy(in,new File(output.getParent(),"icon.png").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        }
                        break;
                    }
                }
            }
            return;
        }
        throw new IOException("Choose a Motorola EZX package containing a desktop launcher and native ARM game");
    }
}
