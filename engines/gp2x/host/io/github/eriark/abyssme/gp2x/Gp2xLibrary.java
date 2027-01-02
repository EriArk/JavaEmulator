// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

public class Gp2xLibrary extends ManagedGameLibrary {
    public Gp2xLibrary() { this("gp2x"); }
    private final String machine;
    protected Gp2xLibrary(String engine) {
        super(engine, Gp2xActivity.class);
        machine=engine;
    }
    @Override protected int platformId(Properties info) { return 56; }
    @Override protected String platformName(Properties info) { return "GP2X"; }
    @Override protected String variant(Properties info) { return "GP2X F100"; }
    @Override protected String filename(Properties info) { return "card.pkg"; }
    @Override protected int firstCardId() { return -855000000; }
    private static boolean arm(InputStream stream) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        byte[] header = new byte[20];
        try { in.readFully(header); } catch (EOFException e) { return false; }
        return header[0]==127 && header[1]=='E' && header[2]=='L' && header[3]=='F' &&
                header[4]==1 && header[5]==1 && header[18]==40 && header[19]==0;
    }
    @Override protected String inspect(Context c, File input, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            try (ZipFile zip = new ZipFile(input, StandardCharsets.ISO_8859_1)) {
                List<String> launchers = new ArrayList<>(), binaries = new ArrayList<>();
                long expanded = 0;
                for (ZipEntry e : Collections.list(zip.entries())) {
                    if (e.isDirectory()) continue;
                    String path = e.getName();
                    if (path.startsWith("/") || Arrays.asList(path.split("/")).contains("..")
                            || path.contains("\\") || path.indexOf('\n') >= 0 || path.indexOf('\r') >= 0)
                        throw new IOException("Invalid GP2X archive path");
                    if (e.getSize()<0 || (expanded += e.getSize()) > 256L*1024*1024)
                        throw new IOException("Game exceeds guest storage capacity");
                    if (path.toLowerCase(Locale.ROOT).endsWith(".gpe")) launchers.add(path);
                    else if (!path.contains("__MACOSX") && e.getSize() >= 20) {
                        try (InputStream stream = zip.getInputStream(e)) { if (arm(stream)) binaries.add(path); }
                    }
                }
                List<String> choices = launchers.isEmpty() ? binaries : launchers;
                if (choices.isEmpty()) throw new IOException("Choose a GP2X archive with a GPE launcher or ARM executable");
                // Prefer a launcher at the top of the game folder over a bundled tool.
                choices.sort(Comparator.comparingInt((String s)->s.split("/").length)
                        .thenComparing(String.CASE_INSENSITIVE_ORDER));
                String entry = choices.get(0);
                String title = new File(entry).getName().replaceFirst("(?i)\\.gpe$", "");
                if ((title.equalsIgnoreCase("run") || title.equalsIgnoreCase("start")) && new File(entry).getParentFile()!=null)
                    title = new File(entry).getParentFile().getName();
                info.setProperty("entry", entry);
                info.setProperty("archive", "true");
                info.setProperty("title", title);
            }
        } else {
            try (InputStream in = new FileInputStream(input)) {
                if (!arm(in)) throw new IOException("For a launcher script, add the ZIP with its game files");
            }
            info.setProperty("entry", "game.gpe");
        }
        if (ru.playsoftware.j2meloader.BuildConfig.GP2X_PORTABLE &&
                ("gp2x".equals(machine) || "wiz".equals(machine) ||
                ("caanoo".equals(machine) && !"true".equals(info.getProperty("archive")))))
            Gp2xProgram.validate(input,info,machine);
        // Wiz launchers can carry the same [info] artwork as Caanoo. Never
        // redirect an already validated Wiz entry through an unrelated INI.
        if ("wiz".equals(machine) && "true".equals(info.getProperty("archive")))
            CaanooLibrary.readManifest(input,info,true);
        return SourceIdentity.sha256(input);
    }
    File installed(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Choose an installed GP2X game");
        return new File(root(c), id);
    }
    Properties metadata(File installed) throws IOException { return load(installed); }
}
