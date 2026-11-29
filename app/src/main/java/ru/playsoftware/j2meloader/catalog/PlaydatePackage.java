/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** A zipped PDX directory, with or without the wrapper directory. */
public final class PlaydatePackage {
    public final String prefix;
    public final Properties info;

    private PlaydatePackage(String prefix, Properties info) {
        this.prefix = prefix;
        this.info = info;
    }
    /** The same PDX keeps its library card when the ZIP wrapper or compression changes. */
    public String identity(ZipFile file) throws IOException {
        try {
            java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
            TreeMap<String,ZipEntry> sorted=new TreeMap<>();
            for (Enumeration<? extends ZipEntry> it=file.entries();it.hasMoreElements();) {
                ZipEntry entry=it.nextElement();
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) continue;
                String path=entry.getName().substring(prefix.length());
                if (path.startsWith("__MACOSX/") || path.matches("(?:.*/)?(?:\\._.*|\\.DS_Store)")) continue;
                if (sorted.put(path,entry)!=null) throw new IOException("Duplicate filename in PDX");
            }
            byte[] buffer=new byte[16384];
            for (Map.Entry<String,ZipEntry> pair:sorted.entrySet()) {
                digest.update(pair.getKey().getBytes(StandardCharsets.UTF_8));
                digest.update((byte)0);
                digest.update(java.nio.ByteBuffer.allocate(8).putLong(pair.getValue().getSize()).array());
                try (InputStream in=file.getInputStream(pair.getValue())) {
                    for (int n;(n=in.read(buffer))!=-1;) digest.update(buffer,0,n);
                }
            }
            StringBuilder result=new StringBuilder(64);
            for (byte value:digest.digest()) result.append(String.format(Locale.ROOT,"%02x",value & 255));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    public static PlaydatePackage read(ZipFile file) throws IOException {
        for (Enumeration<? extends ZipEntry> it=file.entries(); it.hasMoreElements();) {
            ZipEntry entry=it.nextElement();
            String path=entry.getName();
            if (path.startsWith("__MACOSX/") || !(path.equals("pdxinfo") || path.endsWith("/pdxinfo"))) continue;
            String prefix=path.substring(0,path.length()-7);
            if (file.getEntry(prefix+"main.pdz")==null && file.getEntry(prefix+"pdex.bin")==null) continue;
            if (entry.getSize()>65536) throw new IOException("Invalid PDX manifest");
            Properties info=new Properties();
            try (Reader reader=new InputStreamReader(file.getInputStream(entry), StandardCharsets.UTF_8)) { info.load(reader); }
            return new PlaydatePackage(prefix,info);
        }
        return null;
    }
}
