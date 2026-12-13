/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import ru.playsoftware.j2meloader.catalog.*;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.*;

public final class GameComLibrary extends ManagedGameLibrary {
    private static final String SYSTEM = "Game.com built-in applications";
    private static final String SYSTEM_FILE = "gamecom.system";
    public GameComLibrary() { super("gamecom",GameComActivity.class); }
    static File biosDir(Context context) { return new File(StoragePaths.library(context),"gamecom/system/gamecom"); }

    @Override public ExternalLibrary.Item install(Context c, Uri uri) throws IOException { return importMedia(c,uri,false); }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException { importMedia(c,uri,true); }

    private ExternalLibrary.Item importMedia(Context c, Uri uri, boolean onlyFirmware) throws IOException {
        String name = displayName(c,uri);
        String source = SourceIdentity.key(uri);
        boolean zipped = name.toLowerCase(Locale.ROOT).endsWith(".zip");
        final ExternalLibrary.Item[] first = {null};
        boolean[] firmware = {false};
        try (InputStream input = c.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Could not open Game.com file");
            if (zipped) {
                Path file = Files.createTempFile(c.getCacheDir().toPath(),"gamecom-", ".zip");
                try {
                    Files.copy(input,file,StandardCopyOption.REPLACE_EXISTING);
                    GameComMedia.readArchives(file.toFile(), (entry, stream) -> {
                        String key = source + "#entry=" + Uri.encode(entry);
                        if (importFirmware(c,entry,stream)) firmware[0] = true;
                        else if (!onlyFirmware && imageName(entry)) {
                            byte[] data = readImage(stream, 2097152);
                            ExternalLibrary.Item card = installStream(c,entry,key,new ByteArrayInputStream(data));
                            if (first[0] == null) first[0] = card;
                        }
                    });
                } finally { Files.deleteIfExists(file); }
            } else if (importFirmware(c,name,input)) firmware[0] = true;
            else if (!onlyFirmware && imageName(name)) first[0] = installStream(c,name,source,input);
        }
        if (firmware[0]) {
            ExternalLibrary.Item system = installStream(c,SYSTEM_FILE,source + "#system",
                    new ByteArrayInputStream(SYSTEM_FILE.getBytes(StandardCharsets.US_ASCII)));
            if (first[0] == null) first[0] = system;
        }
        if (first[0] == null) throw new IOException(onlyFirmware ? "Choose internal.bin, external.bin or their ZIP." : "No Game.com cartridges or firmware found.");
        return first[0];
    }

    private static byte[] readImage(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n=in.read(buffer)) != -1;) {
            if (bytes.size()+n > limit) throw new IOException("Game.com image exceeds its supported size");
            bytes.write(buffer,0,n);
        }
        return bytes.toByteArray();
    }
    private static boolean importFirmware(Context c, String name, InputStream in) throws IOException {
        String part = GameComMedia.firmware(name,-1);
        if (part == null) return false;
        int size = part.equals("internal.bin") ? 4096 : 262144;
        byte[] data = readImage(in,size);
        if (data.length != size) throw new IOException("Unexpected size for " + part);
        Path dir = biosDir(c).toPath();
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir,".bios-",null);
        try {
            Files.write(temp,data);
            Files.move(temp,dir.resolve(part), StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temp); }
        return true;
    }
    private static boolean imageName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".bin") || n.endsWith(".tgc");
    }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        if (SYSTEM_FILE.equals(name)) {
            info.setProperty("type","system");
            info.setProperty("title",SYSTEM);
        } else {
            if (!imageName(name) || !GameComMedia.cartridgeSize(file.length()))
                throw new IOException("Choose a Game.com .bin or .tgc cartridge.");
            GameComLabel.extract(file,file.getParentFile());
            info.setProperty("title",name.substring(0,name.lastIndexOf('.')).replaceFirst("\\s*\\(\\d{4}\\).*",""));
        }
        return SourceIdentity.sha256(file);
    }

    File cartridge(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid Game.com card");
        File dir = new File(root(c),id);
        if (new File(dir,SYSTEM_FILE).isFile()) return null;
        File game = new File(dir,"game.bin");
        if (!game.isFile()) throw new IOException("Game.com cartridge is missing");
        return game;
    }
    @Override protected void configureProfile(ProfileModel p) { LibretroKeys.defaultMappings(p); }
    @Override protected String filename(Properties p) { return "system".equals(p.getProperty("type")) ? SYSTEM_FILE : "game.bin"; }
    @Override protected String variant(Properties p) { return "system".equals(p.getProperty("type")) ? "Built-in" : "Cartridge"; }
    @Override protected int firstCardId() { return -960000000; }
    @Override protected int platformId(Properties info) { return GameComMedia.SHELF; }
    @Override protected String platformName(Properties info) { return "Tiger Game.com"; }

    @Override protected String missingSystemFile(Context c, String id, String format) {
        File dir = biosDir(c);
        boolean internal = new File(dir, "internal.bin").isFile();
        boolean external = new File(dir, "external.bin").isFile();
        if (internal && external) return null;
        if (internal) return "external.bin (256 KiB)";
        if (external) return "internal.bin (4 KiB)";
        return "internal.bin (4 KiB) + external.bin (256 KiB)";
    }
}
