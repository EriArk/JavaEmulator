// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.MotoEzxPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

public final class MotoEzxLibrary extends Gp2xLibrary {
    public MotoEzxLibrary() { super("motoezx"); }
    @Override protected int platformId(Properties info) { return MotoEzxPackage.SHELF; }
    @Override protected String platformName(Properties info) { return "Motorola MotoEZX"; }
    @Override protected String variant(Properties info) { return "EZX"; }
    @Override protected String filename(Properties info) { return "game.mpkg"; }
    @Override protected int firstCardId() { return -487000000; }
    private static final String CARD_DATA = "carddata.zip";
    private static final long DATA_LIMIT = 256L << 20;

    private static void readCardData(ZipFile bundle, ZipEntry companion, File stage) throws IOException {
        File data = new File(stage,CARD_DATA);
        try (InputStream input = bundle.getInputStream(companion);
             ZipInputStream contents = new ZipInputStream(input);
             ZipOutputStream output = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(data)))) {
            byte[] buffer = new byte[32768];
            long size = 0;
            int count = 0;
            boolean hasData = false;
            ZipEntry entry;
            while ((entry = contents.getNextEntry()) != null) {
                if (++count > 32768) throw new IOException("Too many Motorola card files");
                String name = entry.getName();
                while (name.startsWith("./")) name = name.substring(2);
                if (entry.isDirectory()) continue;
                if (!name.startsWith("games/data/") || name.contains("\\")
                        || name.matches("(?s).*\\p{Cntrl}.*")
                        || Arrays.stream(name.split("/",-1)).anyMatch(part -> part.isEmpty() || part.equals(".") || part.equals("..")))
                    throw new IOException("Choose a Motorola card data ZIP with files under games/data/");
                ZipEntry target = new ZipEntry(name);
                target.setTime(0);
                output.putNextEntry(target);
                int n;
                while ((n=contents.read(buffer)) != -1) {
                    size += n;
                    if (size > DATA_LIMIT) throw new IOException("Motorola card data exceeds guest capacity");
                    output.write(buffer,0,n);
                }
                output.closeEntry();
                hasData = true;
            }
            if (!hasData) throw new IOException("Empty Motorola card data archive");
        }
    }
    @Override protected void mergePackage(File stage, File target) throws IOException {
        File data = new File(stage,CARD_DATA);
        if (data.isFile()) Files.move(data.toPath(),new File(target,CARD_DATA).toPath(),
                StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
    }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        File normalized = new File(file.getParentFile(),"payload.zip");
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            File raw = new File(file.getParentFile(),"motorola.mpkg");
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry packageFile = MotoEzxPackage.wrapped(zip);
                if (packageFile == null) throw new IOException("No Motorola EZX game package in archive");
                String path = packageFile.getName();
                ZipEntry data = zip.getEntry(path.substring(0,path.lastIndexOf('/')+1) + "data.zip");
                if (data != null) readCardData(zip,data,file.getParentFile());
                try (InputStream input = zip.getInputStream(packageFile)) { Files.copy(input,raw.toPath()); }
            }
            Files.move(raw.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        try (InputStream input = new FileInputStream(file)) { MotoEzxPackage.scan(input,normalized,info); }
        info.setProperty("archive","true");
        return SourceIdentity.sha256(normalized);
    }
}
