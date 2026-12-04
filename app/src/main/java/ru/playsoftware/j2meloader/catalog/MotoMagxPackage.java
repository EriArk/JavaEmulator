// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.sevenz.*;
import org.apache.commons.compress.archivers.tar.*;

/** The MAGX installer extension identifies the layout, not the archive codec. */
public final class MotoMagxPackage {
    public static final int SHELF = 88;
    private static final long LIMIT = 256L << 20;
    private MotoMagxPackage() {}
    public static boolean extension(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".pep") || lower.endsWith(".mgx");
    }
    public static ZipEntry wrapped(ZipFile zip) throws IOException {
        ZipEntry found = null;
        for (ZipEntry e : Collections.list(zip.entries())) {
            if (e.isDirectory() || !extension(e.getName()) || e.getSize() > LIMIT) continue;
            if (found != null) throw new IOException("Choose one Motorola MAGX package");
            found = e;
        }
        return found;
    }

    private static final class Payload implements Closeable {
        final ZipOutputStream zip;
        long total;
        int count;
        final byte[] buffer = new byte[32768];
        Payload(File file) throws IOException {
            zip = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)));
        }
        void add(String path, InputStream input) throws IOException {
            while (path.startsWith("./")) path = path.substring(2);
            if (++count > 32768 || path.contains("\\") || path.matches("(?s).*\\p{Cntrl}.*") ||
                    Arrays.stream(path.split("/",-1)).anyMatch(p -> p.isEmpty() || p.equals(".") || p.equals("..")))
                throw new IOException("Invalid file in MAGX package");
            ZipEntry entry = new ZipEntry(path);
            entry.setTime(0);
            zip.putNextEntry(entry);
            int n;
            while ((n=input.read(buffer)) != -1) {
                total += n;
                if (total > LIMIT) throw new IOException("MAGX package exceeds guest capacity");
                zip.write(buffer,0,n);
            }
            zip.closeEntry();
        }
        public void close() throws IOException { zip.close(); }
    }
    private static void unpack(File source, Payload out) throws IOException {
        int signature;
        try (DataInputStream in = new DataInputStream(new FileInputStream(source))) { signature = in.readUnsignedShort(); }
        if (signature == 0x5261) {
            File temp = File.createTempFile("magx-", ".zip", source.getParentFile());
            try {
                try { BadaPackage.unpack(source,temp); }
                catch (UnsatisfiedLinkError missing) { throw new IOException("RAR decoder unavailable",missing); }
                unpackZip(temp,out);
            } finally { Files.deleteIfExists(temp.toPath()); }
        } else if (signature == 0x504b) {
            unpackZip(source,out);
        } else if (signature == 0x1f8b) {
            try (TarArchiveInputStream tar = new TarArchiveInputStream(new GZIPInputStream(new FileInputStream(source)))) {
                TarArchiveEntry e;
                while ((e=tar.getNextTarEntry()) != null)
                    if (e.isFile() && !e.isLink() && !e.isSymbolicLink()) out.add(e.getName(),tar);
            }
        } else if (signature == 0x377a) {
            try (SevenZFile seven = new SevenZFile(source,SevenZFileOptions.builder().withMaxMemoryLimitInKb(128*1024).build())) {
                InputStream stream = new InputStream() {
                    public int read() throws IOException { return seven.read(); }
                    public int read(byte[] b,int off,int len) throws IOException { return seven.read(b,off,len); }
                };
                SevenZArchiveEntry e;
                while ((e=seven.getNextEntry()) != null)
                    if (!e.isDirectory() && !e.isAntiItem()) out.add(e.getName(),stream);
            }
        } else throw new IOException("Unknown MAGX package format");
    }
    private static void unpackZip(File file, Payload out) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            for (ZipEntry e : Collections.list(zip.entries())) {
                if (!e.isDirectory()) try (InputStream in = zip.getInputStream(e)) { out.add(e.getName(),in); }
            }
        }
    }
    private static String folder(String name) { return name.substring(0,name.lastIndexOf('/')+1); }
    private static boolean arm(ZipFile zip, ZipEntry e) throws IOException {
        if (e.isDirectory() || e.getSize() < 52) return false;
        byte[] head = new byte[52];
        try (DataInputStream in = new DataInputStream(zip.getInputStream(e))) { in.readFully(head); }
        return head[0]==127 && head[1]=='E' && head[2]=='L' && head[3]=='F' && head[4]==1 &&
                head[5]==1 && head[16]==2 && head[17]==0 && head[18]==40 && head[19]==0 && head[39]>=4;
    }
    private static String executable(ZipFile zip,String dir,String requested) throws IOException {
        List<String> programs = new ArrayList<>();
        for (ZipEntry e : Collections.list(zip.entries())) {
            String path = e.getName();
            if (!folder(path).equals(dir) || !arm(zip,e)) continue;
            programs.add(path);
        }
        String stem = requested.replaceFirst("^\\./","").replaceFirst("(?i)\\.(lin|sh)$","");
        for (String name : new String[]{requested,stem,new File(dir).getName()})
            for (String program : programs) if (program.equalsIgnoreCase(dir+name)) return program;
        return programs.size()==1 ? programs.get(0) : null;
    }
    public static void scan(File file,File normalized,Properties info) throws IOException {
        try (Payload out = new Payload(normalized)) { unpack(file,out); }
        try (ZipFile zip = new ZipFile(normalized)) {
            for (ZipEntry e : Collections.list(zip.entries())) {
                String path = e.getName(), prefix = folder(path);
                boolean pep = path.endsWith("description.ini");
                if ((!pep && !path.toLowerCase(Locale.ROOT).endsWith(".cfg")) || e.getSize()>65536) continue;
                Properties fields = new Properties();
                boolean section = !pep;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(e),"UTF-8"))) {
                    String line;
                    while ((line=reader.readLine()) != null) {
                        if (pep && line.startsWith("[")) section = line.trim().equalsIgnoreCase("[InstallApp]");
                        int eq = line.indexOf('=');
                        if (section && eq>0) fields.setProperty(line.substring(0,eq).trim(),line.substring(eq+1).trim());
                    }
                }
                if (!fields.containsKey("Exec") || !fields.containsKey("Name")) continue;
                String program = executable(zip,prefix+(pep ? "app/" : ""),fields.getProperty("Exec"));
                if (program == null) continue;
                ZipEntry bindings = zip.getEntry(folder(program)+"mySDL.cfg");
                if (bindings != null && bindings.getSize() <= 65536) {
                    Properties keys = new Properties();
                    try (InputStream in = zip.getInputStream(bindings)) { keys.load(in); }
                    for (String key : new String[]{"Up","Down","Left","Right","Center","LeftSoftkey","RightSoftkey","Call","Red","SideKey","VolumeUp","VolumeDown","C","Asterisk","Numeral","0","1","2","3","4","5","6","7","8","9"})
                        if (keys.containsKey(key)) info.setProperty("key."+key,keys.getProperty(key).trim());
                }
                info.setProperty("entry",program);
                info.setProperty("title",fields.getProperty("Name"));
                for (String key : new String[]{"BigIcon","Icon"}) {
                    String name = fields.getProperty(key,"");
                    ZipEntry art = zip.getEntry(prefix+name);
                    if (art == null || art.getSize()>2*1024*1024 || !name.toLowerCase(Locale.ROOT).endsWith(".png")) continue;
                    try (InputStream in = zip.getInputStream(art)) {
                        Files.copy(in,new File(normalized.getParent(),"icon.png").toPath());
                    }
                    break;
                }
                return;
            }
        }
        throw new IOException("Choose a MAGX game containing a launcher and an ARM EABI executable");
    }
}
