/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.util.Properties;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.catalog.TamaSet;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class TamaLibrary extends ManagedGameLibrary {
    public TamaLibrary() { super("tamagotchi", TamaActivity.class); }
    private boolean merged;
    private int preferred;
    @Override public ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item install(Context c, android.net.Uri uri) throws IOException {
        // Each import gets its own selector, including concurrent folder scans.
        TamaLibrary reader=new TamaLibrary();
        reader.preferred=1;
        ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item first=reader.installOne(c,uri);
        if (reader.merged) {
            reader.preferred=2;
            reader.installOne(c,uri);
        }
        return first;
    }
    private ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item installOne(Context c, android.net.Uri uri) throws IOException {
        return super.install(c,uri);
    }
    @Override protected String inspect(Context c, File content, String name, Properties info) throws IOException {
        byte[] rom = new byte[12288];
        int generation;
        if (TamaSet.generation(name,0)!=0 && content.length()==rom.length) {
            rom=Files.readAllBytes(content.toPath());
            CRC32 crc=new CRC32(); crc.update(rom);
            generation=TamaSet.generation(name,crc.getValue());
        } else try (ZipFile zip = new ZipFile(content)) {
            ZipEntry first=TamaSet.program(zip,1), second=TamaSet.program(zip,2);
            merged=first!=null && second!=null;
            ZipEntry program=preferred==2 || first==null ? second : first;
            if (program == null) throw new IOException("Select a Tamagotchi P1 or P2 program ZIP.");
            try (DataInputStream in = new DataInputStream(zip.getInputStream(program))) {
                in.readFully(rom);
                CRC32 crc = new CRC32();
                crc.update(rom);
                if (in.read() != -1 || crc.getValue() != program.getCrc()) throw new IOException("Damaged Tamagotchi ROM.");
            }
            generation=TamaSet.generation(program.getName(),program.getCrc());
        }
        for (int i=0;i<rom.length;i+=2) if ((rom[i]&0xf0)!=0) throw new IOException("Expected 12-bit Tamagotchi program words.");
        Files.write(content.toPath(), rom);
        info.setProperty("title", "Tamagotchi P" + generation);
        return SourceIdentity.sha256(content);
    }
    @Override protected String filename(Properties info) { return "program.bin"; }
    @Override protected String variant(Properties info) { return "Digital pet"; }
    @Override protected int firstCardId() { return -1050000000; }
    @Override protected int platformId(Properties info) { return 39; }
    @Override protected String platformName(Properties info) { return "Tamagotchi"; }
}
