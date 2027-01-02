// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Translate the selected card to a read-only virtual directory. Never invoke a shell. */
final class Gp2xProgram {
    private static final int MAX_ELF = 16 << 20, MAX_BYTES = 256 << 20, MAX_FILES = 2048;
    private static final Pattern START = Pattern.compile("(?:exec[ \\t]+)?\\./([A-Za-z0-9_+./-]+)");

    private static final Pattern ASSIGN = Pattern.compile("([A-Za-z_][A-Za-z_0-9]*)=(.*)");
    private static final Pattern LOCAL = Pattern.compile("\\./([A-Za-z0-9_+./-]+)");
    private static final Pattern INVOKE = Pattern.compile("(?:exec[ \\t]+)?\\$([A-Za-z_][A-Za-z_0-9]*)");

    private static void valid(String name) throws IOException {
        if (name.isEmpty() || name.getBytes(StandardCharsets.UTF_8).length > 1024 || name.indexOf('\\') >= 0)
            throw new IOException("Invalid GamePark file name");
        for (String part : name.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals(".."))
                throw new IOException("Invalid GamePark directory");
        }
        for (int i=0; i<name.length(); ++i)
            if (name.charAt(i)<32 || name.charAt(i)==127) throw new IOException("Invalid GamePark path");
    }

    private static boolean executable(InputStream stream, long size) throws IOException {
        if (size < 52 || size > MAX_ELF) return false;
        byte[] head = new byte[20];
        new DataInputStream(stream).readFully(head);
        return head[0]==127 && head[1]=='E' && head[2]=='L' && head[3]=='F' &&
                head[4]==1 && head[5]==1 && head[6]==1 && head[17]==0 &&
                (head[16]==2 || head[16]==3) && head[18]==40 && head[19]==0;
    }

    private static boolean executable(ZipFile zip, ZipEntry entry) throws IOException {
        if (entry == null) return false;
        try (InputStream in=zip.getInputStream(entry)) { return executable(in,entry.getSize()); }
    }

    private static String resolve(ZipFile zip, Map<String, ZipEntry> files, String name) throws IOException {
        ZipEntry launcher=files.get(name);
        if (launcher==null) throw new IOException("The selected launcher is missing");
        if (executable(zip,launcher)) return name;
        if (launcher.getSize()>65536) throw new IOException("Expected a 32-bit ARM executable");
        byte[] script=new byte[(int)launcher.getSize()];
        try (DataInputStream in=new DataInputStream(zip.getInputStream(launcher))) {
            in.readFully(script);
            if (in.read()!=-1) throw new IOException("Invalid launcher size");
        }
        String selected=null;
        Map<String,String> locals=new LinkedHashMap<>();
        for (String line:new String(script,StandardCharsets.ISO_8859_1).split("\n")) {
            line=line.trim();
            Matcher assignment=ASSIGN.matcher(line);
            if (assignment.matches()) {
                // Only retain literal paths. Never interpret shell code or invoke helpers.
                String key=assignment.group(1);
                Matcher local=LOCAL.matcher(assignment.group(2));
                if (local.matches()) locals.put(key,local.group(1));
                else locals.remove(key);
                continue;
            }
            Matcher command=START.matcher(line), variable=INVOKE.matcher(line);
            String path;
            if (command.matches()) path=command.group(1);
            else if (variable.matches()) path=locals.get(variable.group(1));
            else if (line.equals("$ALBION --config-file=$ALBION_CFG") &&
                    "Albion.cfg".equals(locals.get("ALBION_CFG")) &&
                    "SR-Main.exe".equals(locals.get("ALBION"))) {
                // SR-Main already defaults to Albion.cfg. Alternate configs
                // require argument support and must not silently use this one.
                path=locals.get("ALBION");
            } else continue;
            if (path==null) continue;
            valid(path);
            if (!executable(zip,files.get(path))) continue;
            if (selected!=null && !selected.equals(path))
                throw new IOException("Choose a package with one ARM game launcher");
            selected=path;
        }
        if (selected==null) throw new IOException("Choose a 32-bit ARM game or a ZIP with a simple GPE launcher");
        if (selected.equalsIgnoreCase("SR-War.exe") && !hasData(files,"FDATA/DATA.WAR"))
            throw new IOException("Warcraft needs the original 1.21 game files. Add FDATA/DATA.WAR beside Warcraft.gpe in the ZIP. For the CD edition, rename DATA to FDATA.");
        if (selected.equalsIgnoreCase("SR-Main.exe") && (!hasData(files,"SETUP.INI") ||
                files.entrySet().stream().noneMatch(e -> e.getValue().getSize()>0 &&
                        e.getKey().matches("(?i)XLDLIBS/[^/]+[.]XLD"))))
            throw new IOException("Albion needs the original 1.38 game files. Add SETUP.INI, XLDLIBS and the CD data beside Albion.gpe in the ZIP. Set SOURCE_PATH to the copied CD folder.");
        return selected;
    }

    private static boolean hasData(Map<String,ZipEntry> files,String path) {
        for (Map.Entry<String,ZipEntry> file:files.entrySet())
            if (file.getKey().equalsIgnoreCase(path) && file.getValue().getSize()>0) return true;
        return false;
    }

    private static void word(DataOutputStream out,int value) throws IOException {
        out.writeInt(Integer.reverseBytes(value));
    }

    private static void member(DataOutputStream out,String name,InputStream in,long size,long expected,
                               byte[] buffer) throws IOException {
        byte[] bytes=name.getBytes(StandardCharsets.UTF_8);
        word(out,bytes.length);
        word(out,(int)size);
        out.write(bytes);
        CRC32 crc=new CRC32();
        while (size>0) {
            int n=in.read(buffer,0,(int)Math.min(size,buffer.length));
            if (n<=0) throw new IOException("Truncated GamePark file");
            out.write(buffer,0,n);
            crc.update(buffer,0,n);
            size-=n;
        }
        if (in.read()!=-1 || (expected>=0 && expected!=crc.getValue()))
            throw new IOException("Damaged GamePark file");
    }

    private static void prepare(File card, Properties info, DataOutputStream out) throws IOException {
        String entry=info.getProperty("entry","");
        valid(entry);
        int model;
        switch (info.getProperty("machine","")) {
            case "gp2x": model=56; break;
            case "wiz": model=57; break;
            case "caanoo": model=58; break;
            default: throw new IOException("Unknown GamePark model");
        }
        byte[] buffer=new byte[32768];
        if (out!=null) { word(out,0x31485047); word(out,model); }
        if (!"true".equals(info.getProperty("archive"))) {
            try (InputStream in=new FileInputStream(card)) {
                if (!executable(in,card.length())) throw new IOException("Expected a 32-bit ARM executable");
            }
            if (out!=null) try (InputStream in=new FileInputStream(card)) {
                word(out,1);
                member(out,entry,in,card.length(),-1,buffer);
            }
            return;
        }
        try (ZipFile zip=new ZipFile(card,StandardCharsets.ISO_8859_1)) {
            String base=entry.substring(0,entry.lastIndexOf('/')+1);
            Map<String,ZipEntry> files=new LinkedHashMap<>();
            long remaining=MAX_BYTES;
            Enumeration<? extends ZipEntry> items=zip.entries();
            while (items.hasMoreElements()) {
                ZipEntry item=items.nextElement();
                if (item.isDirectory()) continue;
                String path=item.getName();
                valid(path);
                if (!path.startsWith(base)) continue;
                if (files.size()>=MAX_FILES || item.getSize()<0 || item.getSize()>remaining)
                    throw new IOException("Game exceeds standalone storage capacity");
                remaining-=item.getSize();
                if (files.put(path.substring(base.length()),item)!=null)
                    throw new IOException("Duplicate GamePark file");
            }
            String program=resolve(zip,files,entry.substring(base.length()));
            if (out==null) return;
            List<String> order=new ArrayList<>(files.keySet());
            order.remove(program);
            order.add(0,program);
            word(out,order.size());
            for (String name:order) {
                ZipEntry item=files.get(name);
                try (InputStream in=zip.getInputStream(item)) {
                    member(out,name,in,item.getSize(),item.getCrc(),buffer);
                }
            }
        }
    }

    static void validate(File card, Properties info, String machine) throws IOException {
        Properties launch=new Properties();
        launch.putAll(info);
        launch.setProperty("machine",machine);
        prepare(card,launch,null);
    }

    static File create(File card, Properties info, File cache) throws IOException {
        File output=File.createTempFile("gamepark-", ".gph",cache);
        try {
            try (DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(output)))) {
                prepare(card,info,out);
            }
            return output;
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(output.toPath());
            throw e;
        }
    }
    private Gp2xProgram() {}
}
