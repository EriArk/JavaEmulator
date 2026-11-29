// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.*;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.config.ProfileModel;

/** File-backed MAME cartridge with a separately installed console BIOS. */
abstract class CartridgeFirmwareLibrary extends ManagedGameLibrary {
    private final String systemFile;
    private final String name;
    private final byte[] systemMarker;

    CartridgeFirmwareLibrary(String engine, Class<? extends android.app.Activity> activity,
                             String name, byte[] systemMarker) {
        super(engine, activity);
        this.systemFile = engine + ".system";
        this.name = name;
        this.systemMarker = systemMarker;
    }

    protected abstract boolean isImage(String filename);
    protected boolean foreignFirmware(int size, long crc) { return false; }
    protected abstract boolean installBios(Context context, Path file, int size, long crc) throws IOException;

    @Override public ExternalLibrary.Item install(Context c, Uri uri) throws IOException { return readSource(c,uri,false); }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException { readSource(c,uri,true); }

    private ExternalLibrary.Item readSource(Context c, Uri uri, boolean firmwareOnly) throws IOException {
        String name = displayName(c,uri), key = SourceIdentity.key(uri);
        ExternalLibrary.Item first = null, system = null;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Could not open cartridge file");
            if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) first = entry(c,name,key,in,firmwareOnly);
            else try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(in))) {
                for (ZipEntry e; (e = zip.getNextEntry()) != null;) {
                    if (e.isDirectory() || !isImage(e.getName())) continue;
                    ExternalLibrary.Item card = entry(c,GameComMedia.basename(e.getName()),key+"#entry="+Uri.encode(e.getName()),zip,firmwareOnly);
                    if (card != null && "BIOS".equals(card.getVersion())) system=card;
                    else if (first == null) first=card;
                }
            }
        }
        if (first != null) return first;
        if (system != null) return system;
        throw new IOException(firmwareOnly ? "Choose a " + this.name + " BIOS or its ZIP." : "Choose a " + this.name + " cartridge or BIOS.");
    }

    private ExternalLibrary.Item entry(Context c, String name, String key, InputStream in, boolean firmwareOnly) throws IOException {
        if (!isImage(name)) return null;
        Path tmp = Files.createTempFile(c.getCacheDir().toPath(),"cartridge-", ".bin");
        try {
            CRC32 crc = new CRC32();
            int size = 0;
            try (OutputStream out = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[32768];
                for (int n; (n = in.read(buf)) != -1;) {
                    size += n;
                    if (size > 16 * 1024 * 1024) throw new IOException(this.name + " cartridges can contain up to 16 MiB.");
                    crc.update(buf,0,n);
                    out.write(buf,0,n);
                }
            }
            if (installBios(c,tmp,size,crc.getValue()))
                return installStream(c,systemFile,key,new ByteArrayInputStream(systemMarker));
            if (firmwareOnly || foreignFirmware(size, crc.getValue())) return null;
            if (size < 2 || (size & 1) != 0) throw new IOException("Incomplete " + this.name + " cartridge image.");
            try (InputStream game=Files.newInputStream(tmp)) { return installStream(c,name,key,game); }
        } finally { Files.deleteIfExists(tmp); }
    }

    File cart(Context c,String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid cartridge identity.");
        File dir = new File(root(c),id);
        if (new File(dir,systemFile).isFile()) return null;
        File game = new File(dir,"game.bin");
        if (!game.isFile()) throw new IOException(this.name + " cartridge file is missing.");
        return game;
    }
    @Override protected String inspect(Context c,File file,String name,Properties p) throws IOException {
        if (systemFile.equals(name)) { p.setProperty("format","BIOS"); p.setProperty("title",this.name + " system"); }
        return SourceIdentity.sha256(file);
    }
    @Override protected void configureProfile(ProfileModel p) { LibretroKeys.defaultMappings(p); }
    @Override protected String variant(Properties p) { return p.getProperty("format","Cartridge"); }
    @Override protected String filename(Properties p) { return "BIOS".equals(variant(p)) ? systemFile : "game.bin"; }
}
