/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.espboy;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.nio.file.Files;
import android.net.Uri;
import android.util.AtomicFile;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.BoardFirmware;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.BoardRuntime;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class EspboyLibrary extends ManagedGameLibrary {
    private static final int[] COLORS = {0x000000,0xede3c7,0xbe3746,0x7fb8b5,0x4a3e4f,0x6ea76c,0x273f68,0xdebb59,
            0xb48d6c,0x42595a,0xc0624d,0x333333,0x777777,0x8fab62,0x3abfd1,0xbbbbbb};
    public EspboyLibrary() { super("espboy", EspboyActivity.class); }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        byte[] input;
        boolean archive = name.toLowerCase(Locale.ROOT).endsWith(".zip");
        if (archive) {
            try (ZipFile zip = new ZipFile(file)) {
                List<ZipEntry> packed = new ArrayList<>(), raw = new ArrayList<>();
                for (Enumeration<? extends ZipEntry> it=zip.entries(); it.hasMoreElements();) {
                    ZipEntry e=it.nextElement();
                    String path=e.getName().toLowerCase(Locale.ROOT);
                    if (e.isDirectory() || path.startsWith("__macosx/")) continue;
                    if (path.endsWith(".lge")) packed.add(e);
                    else if (path.endsWith(".bin")) raw.add(e);
                }
                List<ZipEntry> games = packed.isEmpty() ? raw : packed;
                if (games.size()!=1) throw new IOException("Choose one ESPboy BIN or LGE game");
                ZipEntry e=games.get(0);
                try (InputStream in = zip.getInputStream(e)) {
                    input = readGame(in, e.getSize());
                }
                name=e.getName().substring(e.getName().lastIndexOf('/')+1);
            }
        } else {
            try (InputStream in = Files.newInputStream(file.toPath())) {
                input = readGame(in, file.length());
            }
        }
        if (BoardFirmware.isEspRom(input))
            throw new IOException(archive
                    ? "Extract the ESP8266 silicon ROM from the ZIP, then choose ESPboy → Install system files."
                    : "Use ESPboy → Install system files for the ESP8266 silicon ROM.");
        if (BoardFirmware.espHeader(input)) {
            BoardFirmware.checkEsp(input);
            Files.write(file.toPath(), input);
            info.setProperty("board", "esp8266");
            info.setProperty("title", name.replaceFirst("(?i)\\.bin$", ""));
            return SourceIdentity.sha256(file);
        }
        boolean header = LgeProgram.hasHeader(input);
        LgeProgram game=new LgeProgram(input, header || name.toLowerCase(Locale.ROOT).endsWith(".lge"));
        Files.write(file.toPath(), game.code);
        String identity=SourceIdentity.sha256(file);
        // Keep a self-identifying cartridge in backups, including raw imports.
        try (OutputStream out = new FileOutputStream(file)) {
            if (!header) out.write(new byte[]{'l','g','e',0,5});
            out.write(input);
        }
        int ext=name.lastIndexOf('.');
        info.setProperty("title", ext>0 ? name.substring(0,ext) : name);
        if (game.icon!=null) {
            int[] colors=new int[384];
            for(int i=0;i<colors.length;i++) {
                int b=game.icon[i/2]&255;
                colors[i]=0xff000000 | COLORS[(i%2==0 ? b>>4 : b&15)];
            }
            Bitmap icon=Bitmap.createBitmap(colors,24,16,Bitmap.Config.ARGB_8888);
            try(OutputStream out=new FileOutputStream(new File(file.getParentFile(),"icon.png"))) {
                icon.compress(Bitmap.CompressFormat.PNG,100,out);
            } finally { icon.recycle(); }
        }
        return identity;
    }
    @Override protected boolean refreshContentOnImport(Properties info) {
        // Native cards keep the exact BIN. Let the library replace it and record
        // the incoming BIN or ZIP digest even if only the card metadata survived.
        return "esp8266".equals(info.getProperty("board"));
    }
    @Override protected void mergePackage(File stage, File target) throws IOException {
        File packed=new File(stage,"import"), current=new File(target,"program.bin");
        if (!packed.exists()) return; // The native refresh already moved the image.
        // Preserve the embedded icon/author from the richer copy on reimport.
        try (DataInputStream old=new DataInputStream(new FileInputStream(current));
             DataInputStream fresh=new DataInputStream(new FileInputStream(packed))) {
            if(current.length()>=5 && old.readUnsignedByte()=='l' && old.readUnsignedByte()=='g' && old.readUnsignedByte()=='e') {
                old.readUnsignedByte();
                fresh.skipBytes(4);
                if (old.readUnsignedByte()>=fresh.readUnsignedByte()) return;
            }
        }
        Files.move(packed.toPath(),current.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    private static byte[] readGame(InputStream in, long size) throws IOException {
        DataInputStream stream = new DataInputStream(in);
        if (size <= 0 || size > BoardFirmware.ESP_LIMIT) throw new IOException("Invalid ESPboy image size");
        byte[] data = new byte[(int)size];
        stream.readFully(data);
        return data;
    }
    static File siliconRom(Context context) {
        return new File(StoragePaths.library(context), "espboy/system/esp8266.rom");
    }

    @Override protected String missingSystemFile(Context context, String id, String format) {
        File game = new File(new File(root(context), id), "program.bin");
        return BoardRuntime.missingEspSystem(context.getAssets()::open, game, siliconRom(context));
    }

    @Override public void installSystemFile(Context context, Uri uri, String model) throws IOException {
        byte[] rom = new byte[BoardFirmware.ESP_ROM_SIZE];
        try (InputStream source = context.getContentResolver().openInputStream(uri)) {
            if (source == null) throw new IOException("Cannot open ESP8266 ROM");
            new DataInputStream(source).readFully(rom);
            if (source.read() != -1) throw new IOException("Choose the 64 KiB ESP8266 silicon ROM");
        }
        if (!BoardFirmware.isEspRom(rom)) throw new IOException("Unrecognized ESP8266 silicon ROM");
        File target = siliconRom(context);
        Files.createDirectories(target.getParentFile().toPath());
        AtomicFile image = new AtomicFile(target);
        FileOutputStream out = image.startWrite();
        try { out.write(rom); image.finishWrite(out); }
        catch (IOException e) { image.failWrite(out); throw e; }
    }
    @Override protected String filename(Properties p) { return "program.bin"; }
    @Override protected String platformName(Properties p) { return "ESPboy"; }
    @Override protected int platformId(Properties p) { return 32; }
    @Override protected String variant(Properties p) { return p.containsKey("board") ? "ESP8266 firmware (experimental)" : "Little Game Engine"; }
    @Override protected int firstCardId() { return -1060000000; }
}
