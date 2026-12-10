// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

final class GuestBoot {
    static Properties libraries(Context c, File run) throws IOException {
        Properties list = new Properties();
        try (InputStream in = c.getAssets().open("gp2x/libraries")) { list.load(in); }
        File nativeDir = new File(c.getApplicationInfo().nativeLibraryDir);
        for (String name : list.stringPropertyNames())
            Files.createSymbolicLink(new File(run,name).toPath(), new File(nativeDir,list.getProperty(name)).toPath());
        return list;
    }
    static void asset(Context c, String name, File target) throws IOException {
        try (InputStream in = c.getAssets().open("gp2x/" + name)) { Files.copy(in,target.toPath()); }
    }
    static void initrd(Context c, File game, Properties meta, File target) throws IOException {
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            long initial = 0;
            try (InputStream in = c.getAssets().open("gp2x/boot.img")) { initial = copy(in,out); }
            pad(out,initial);
            String machine = meta.getProperty("machine");
            boolean phone = LinuxPhoneLibrary.handset(machine);
            boolean ezx = "motoezx".equals(machine);
            if (ezx) {
                try (InputStream in = c.getAssets().open("gp2x/motoezx.img")) { pad(out,copy(in,out)); }
            } else if (phone) {
                try (InputStream in = c.getAssets().open("gp2x/phones.img")) { pad(out,copy(in,out)); }
                if ("motomagx".equals(machine))
                    try (InputStream in = c.getAssets().open("gp2x/motomagx.img")) { pad(out,copy(in,out)); }
                byte[] width = Integer.toString(LinuxPhoneLibrary.panelWidth(machine)).getBytes(StandardCharsets.US_ASCII);
                entry(out,"panel",width.length,new ByteArrayInputStream(width),4);
            }
            if ("wiz".equals(machine) || "caanoo".equals(machine)) {
                try (InputStream in = c.getAssets().open("gp2x/" + machine + ".img")) { pad(out,copy(in,out)); }
            }
            if ("webos".equals(machine)) {
                try (InputStream in = c.getAssets().open("gp2x/pdk-lib")) {
                    ByteArrayOutputStream library = new ByteArrayOutputStream();
                    copy(in, library);
                    entry(out,"lib/libpdl.so",library.size(),new ByteArrayInputStream(library.toByteArray()),5);
                }
            }
            if ("sailfish".equals(machine)) {
                try (InputStream in = c.getAssets().open("gp2x/sailfish.img")) { pad(out,copy(in,out)); }
                if ("qt".equals(meta.getProperty("runtime"))) {
                    try (InputStream in = c.getAssets().open("gp2x/sailfish-qt.img")) { pad(out,copy(in,out)); }
                    byte[] mode = meta.getProperty("qtDisplay", "landscape").getBytes(StandardCharsets.US_ASCII);
                    entry(out, "qt-display", mode.length, new ByteArrayInputStream(mode), 7);
                }
                File cpio = File.createTempFile("rpm-", ".cpio", target.getParentFile());
                try {
                    new ru.playsoftware.j2meloader.catalog.SailfishRpm(game).unpackPayload(cpio);
                    try (InputStream in = new FileInputStream(cpio)) { entry(out,"package.cpio",cpio.length(),in,1); }
                } finally { Files.deleteIfExists(cpio.toPath()); }
            } else try (InputStream in = new FileInputStream(game)) {
                entry(out,ezx || "motomagx".equals(machine) ? "source.zip" : "webos".equals(machine) ? "source.ipk" : phone ? "source.deb" : Boolean.parseBoolean(meta.getProperty("archive")) ? "source.zip" : "source.gpe",game.length(),in,1);
            }
            if (ezx) {
                File data = new File(game.getParentFile(),"carddata.zip");
                if (data.isFile()) try (InputStream in = new FileInputStream(data)) {
                    entry(out,"carddata.zip",data.length(),in,6);
                }
            }
            byte[] entryName = (meta.getProperty("entry")+"\n").getBytes(StandardCharsets.UTF_8);
            entry(out,"entry",entryName.length,new ByteArrayInputStream(entryName),2);
            entry(out,"TRAILER!!!",0,new ByteArrayInputStream(new byte[0]),3);
        }
    }
    private static long copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[32768]; long total = 0;
        for (int n; (n=in.read(buf))!=-1;) { out.write(buf,0,n); total+=n; }
        return total;
    }
    private static void pad(OutputStream out, long length) throws IOException {
        for (int i=0; i < ((-length) & 3); i++) out.write(0);
    }
    private static void entry(OutputStream out, String name, long length, InputStream in, int inode) throws IOException {
        StringBuilder h = new StringBuilder("070701");
        for (long f : new long[]{inode,0100644,0,0,1,0,length,0,0,0,0,name.length()+1,0})
            h.append(String.format(Locale.ROOT,"%08x",f));
        out.write(h.toString().getBytes(StandardCharsets.US_ASCII));
        out.write(name.getBytes(StandardCharsets.US_ASCII)); out.write(0);
        pad(out,h.length()+name.length()+1);
        if (copy(in,out)!=length) throw new IOException("Game changed during startup");
        pad(out,length);
    }
}
