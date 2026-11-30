// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.commons.compress.archivers.ar.*;
import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.*;

public final class LinuxPhoneDeb {
    public static final int MAEMO = 63, HARMATTAN = 64;
    public final Properties desktop = new Properties();
    public final Set<Integer> platforms = new LinkedHashSet<>();
    public String arch;
    public byte[] icon;
    private static final int MAX_FIELD = 512 * 1024;

    private LinuxPhoneDeb() {}

    public static LinuxPhoneDeb read(InputStream source, boolean artwork) throws IOException {
        LinuxPhoneDeb game = new LinuxPhoneDeb();
        Map<String,byte[]> icons = new LinkedHashMap<>();
        boolean hildon = false, harmattan = false;
        try (ArArchiveInputStream ar = new ArArchiveInputStream(source)) {
            ArArchiveEntry member;
            while ((member = ar.getNextEntry()) != null) {
                String part = member.getName();
                if (!part.startsWith("control.tar") && !part.startsWith("data.tar")) continue;
                InputStream slice = new BufferedInputStream(new FilterInputStream(ar) {
                    @Override public void close() {}
                });
                try (TarArchiveInputStream tar = new TarArchiveInputStream(part.endsWith(".tar") ? slice :
                        new CompressorStreamFactory().createCompressorInputStream(slice))) {
                    TarArchiveEntry entry;
                    long total = 0;
                    while ((entry = tar.getNextEntry()) != null) {
                        long size = entry.getSize();
                        if (size < 0 || size > (256L << 20) - total) throw new IOException("Package exceeds guest storage");
                        total += size;
                        if (!entry.isFile() || size > MAX_FIELD) continue;
                        String path = entry.getName().replaceFirst("^(?:\\./)+", "");
                        if (part.startsWith("control.") && path.equals("control")) {
                            String control = new String(bytes(tar, size), StandardCharsets.UTF_8);
                            for (String line : control.split("\n")) {
                                if (line.startsWith("Architecture:")) game.arch = line.substring(13).trim();
                                if (!line.startsWith(" ") && line.toLowerCase(Locale.ROOT).contains("harmattan")) harmattan = true;
                            }
                        } else if (part.startsWith("data.") && path.startsWith("usr/share/applications/") && path.endsWith(".desktop")) {
                            Properties item = new Properties();
                            boolean main = false;
                            String text = new String(bytes(tar,size), StandardCharsets.UTF_8);
                            for (String line : text.split("\r?\n")) {
                                if (line.startsWith("[")) main = line.equals("[Desktop Entry]");
                                int eq = line.indexOf('=');
                                if (main && eq > 0) item.setProperty(line.substring(0,eq),line.substring(eq+1).trim());
                            }
                            if (!item.containsKey("Exec") || "true".equals(item.getProperty("NoDisplay"))) continue;
                            if (game.desktop.isEmpty()) game.desktop.putAll(item);
                            hildon |= path.contains("/hildon/");
                            harmattan |= item.getProperty("Exec","").contains("invoker") || item.containsKey("X-Maemo-Service") && item.containsKey("X-MeeGo-Logical-Id");
                        } else if (artwork && part.startsWith("data.") && path.endsWith(".png") &&
                                (path.startsWith("usr/share/icons/") || path.startsWith("usr/share/pixmaps/")) && icons.size()<32) {
                            icons.put(path, bytes(tar,size));
                        }
                    }
                } catch (CompressorException e) { throw new IOException("Unsupported Debian package compression",e); }
            }
        }
        if (!"armel".equals(game.arch) && !"all".equals(game.arch)) throw new IOException("Choose an ARM handset package");
        if (game.desktop.isEmpty()) throw new IOException("No application launcher found in this package");
        if (!harmattan) game.platforms.add(MAEMO);
        if (harmattan || !hildon) game.platforms.add(HARMATTAN);
        String name = new File(game.desktop.getProperty("Icon","")).getName().replaceFirst("(?i)\\.png$","");
        for (Map.Entry<String,byte[]> e : icons.entrySet())
            if (e.getKey().endsWith("/"+name+".png")) game.icon=e.getValue();
        return game;
    }
    private static byte[] bytes(InputStream in, long size) throws IOException {
        byte[] out = new byte[(int)size];
        new DataInputStream(in).readFully(out);
        return out;
    }

    // Desktop Entry Exec supports quoted arguments and field codes. No shell is involved.
    public String arguments() throws IOException { return arguments(desktop.getProperty("Exec"),desktop); }

    static String arguments(String command, Properties desktop) throws IOException {
        List<String> args = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean quoted=false, escape=false;
        for (char ch : (command+" ").toCharArray()) {
            if (ch < 32) throw new IOException("Invalid launcher argument");
            if (escape) { token.append(ch); escape=false; }
            else if (ch=='\\') escape=true;
            else if (ch=='"') quoted=!quoted;
            else if (ch==' ' && !quoted) {
                if (token.length()>0) {
                    String arg=token.toString();
                    if ("%c".equals(arg)) args.add(desktop.getProperty("Name",""));
                    else if ("%i".equals(arg) && desktop.containsKey("Icon")) {
                        args.add("--icon");
                        args.add(desktop.getProperty("Icon"));
                    } else if (!arg.matches("%[fFuUik]")) args.add(arg.replace("%%","%"));
                    token.setLength(0);
                }
            } else token.append(ch);
        }
        if (quoted || args.isEmpty()) throw new IOException("Invalid desktop launcher");
        return String.join("\n",args);
    }
}
