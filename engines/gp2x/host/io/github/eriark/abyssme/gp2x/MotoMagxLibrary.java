// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.Properties;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.MotoMagxPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

public final class MotoMagxLibrary extends Gp2xLibrary {
    public MotoMagxLibrary() { super("motomagx"); }
    @Override protected int platformId(Properties info) { return MotoMagxPackage.SHELF; }
    @Override protected String platformName(Properties info) { return "Motorola MotoMAGX"; }
    @Override protected String variant(Properties info) { return "MAGX"; }
    @Override protected String filename(Properties info) { return "game.mgx"; }
    @Override protected int firstCardId() { return -488000000; }
    @Override protected void updateImport(Properties existing, Properties info) {
        super.updateImport(existing,info);
        for (String key : info.stringPropertyNames())
            if (key.startsWith("key.")) existing.setProperty(key,info.getProperty(key));
    }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            File raw = new File(file.getParent(),"wrapped.mgx");
            try (ZipFile zip = new ZipFile(file)) {
                ZipEntry item = MotoMagxPackage.wrapped(zip);
                if (item == null) throw new IOException("No MotoMAGX package in ZIP");
                try (InputStream in = zip.getInputStream(item)) { Files.copy(in,raw.toPath()); }
            }
            Files.move(raw.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }
        MotoMagxPackage.scan(file,new File(file.getParent(),"payload.zip"),info);
        info.setProperty("archive","true");
        return SourceIdentity.sha256(file);
    }
}
