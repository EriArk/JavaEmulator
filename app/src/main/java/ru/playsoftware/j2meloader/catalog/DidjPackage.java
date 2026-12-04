// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.nio.file.*;
import java.util.zip.*;

public final class DidjPackage {
    private DidjPackage() {}
    public static String leaf(String name) throws IOException {
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/") || name.contains("\\") || name.indexOf(0)>=0)
            throw new IOException("Invalid Didj filename");
        return name;
    }
    static boolean imageName(String name) {
        return name.endsWith(".img") || name.endsWith(".bin") || name.indexOf('.')<0;
    }

    public static Properties metadata(InputStream in) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n = in.read(buf)) != -1;) {
            if (data.size() + n > 65536) throw new IOException("Didj metadata is too large");
            data.write(buf,0,n);
        }
        Properties p = new Properties();
        for (String line : data.toString(StandardCharsets.UTF_8.name()).split("\n")) {
            int equals = line.indexOf('=');
            if (equals < 1) continue;
            String value = line.substring(equals + 1).trim();
            if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\""))
                value = value.substring(1,value.length() - 1);
            p.setProperty(line.substring(0,equals).trim(),value);
        }
        return p;
    }
    public static boolean game(Properties p) {
        return "Didj".equalsIgnoreCase(p.getProperty("Device")) && "Application".equalsIgnoreCase(p.getProperty("Type"));
    }
    public static boolean gameStream(InputStream in) throws IOException {
        if (in == null) return false;
        try (ZipInputStream zip = new ZipInputStream(in)) {
            for (ZipEntry e; (e=zip.getNextEntry())!=null;)
                if (e.getName().endsWith("/meta.inf") && game(metadata(zip))) return true;
        }
        return false;
    }
    /** Returns a caller-owned copy of a wrapped FAT cartridge, after checking its own manifest. */
    public static Path wrappedCartridge(ZipFile zip,Path cache) throws IOException {
        for (ZipEntry e:Collections.list(zip.entries())) {
            if (e.isDirectory() || e.getSize()<512 || e.getSize()>(256L<<20)) continue;
            String name=new File(e.getName()).getName().toLowerCase(Locale.ROOT);
            if (!imageName(name) && !name.endsWith(".didj")) continue;
            try (DataInputStream in=new DataInputStream(zip.getInputStream(e))) {
                byte[] boot=new byte[512];
                in.readFully(boot);
                if (boot[510]!=0x55 || boot[511]!=(byte)0xaa || boot[11]!=0 ||
                        !((boot[12]&255)==2 || (boot[12]&255)==4 || (boot[12]&255)==8 || (boot[12]&255)==16)) continue;
                Path tmp=Files.createTempFile(cache,"didj-fat-",".img");
                boolean found=false;
                try {
                    try (OutputStream out=Files.newOutputStream(tmp)) {
                        out.write(boot);
                        byte[] buffer=new byte[32768];
                        for (int n;(n=in.read(buffer))!=-1;) out.write(buffer,0,n);
                    }
                    try (FileInputStream image=new FileInputStream(tmp.toFile())) { found=DidjFat.game(image.getChannel()); }
                    if (found) return tmp;
                } finally { if (!found) Files.deleteIfExists(tmp); }
            }
        }
        return null;
    }
    public static boolean containsGame(ZipFile zip) throws IOException {
        for (Enumeration<? extends ZipEntry> it=zip.entries(); it.hasMoreElements();) {
            ZipEntry e=it.nextElement();
            if (e.getName().endsWith("/meta.inf")) {
                try (InputStream in=zip.getInputStream(e)) {
                    if (game(metadata(in))) return true;
                }
            } else if (e.getName().toLowerCase(Locale.ROOT).endsWith(".lfp")) {
                try (InputStream in=zip.getInputStream(e)) {
                    if (gameStream(in)) return true;
                }
            }
        }
        return false;
    }
}
