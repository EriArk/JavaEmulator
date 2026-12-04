// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gamebuinometa;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.catalog.HandheldFormat;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class MetaLibrary extends CartridgeLibrary {
    public MetaLibrary() { super("gamebuinometa", MetaActivity.class); }
    @Override protected String platformName(Properties p) { return "Gamebuino META"; }
    @Override protected int platformId(Properties p) { return 82; }
    @Override protected int firstCardId() { return -449000000; }
    @Override protected String variant(Properties p) { return "SAMD21"; }
    @Override protected String filename(Properties p) { return "game.bin"; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".bin"); }
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {}

    @Override protected ZipEntry selectImage(ZipFile zip) throws IOException {
        ZipEntry game = null;
        for (ZipEntry e : Collections.list(zip.entries())) {
            if (!cartridge(e.getName()) || e.isDirectory()) continue;
            try (InputStream in = zip.getInputStream(e)) {
                if (!valid(in,e.getSize())) continue;
            }
            if (game != null) throw new IOException("Choose a ZIP containing a single META game.");
            game = e;
        }
        return game;
    }

    private static boolean valid(InputStream in, long size) throws IOException {
        if (size < 96 || size > 0x3c000) return false;
        byte[] header = new byte[96];
        new DataInputStream(in).readFully(header);
        return HandheldFormat.metaVector(header,size);
    }

    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            if (!valid(in,file.length())) throw new IOException("Choose a Gamebuino META game BIN or its ZIP with SD files.");
        }
    }

    // The META SDK changes the SD working directory to the compiled sketch name at startup.
    // A distributed binary or its enclosing ZIP directory can have been renamed.
    private static String sdFolder(InputStream program, long size, String fallback) throws IOException {
        if (size < 96 || size > 0x3c000) return fallback;
        byte[] bytes = new byte[(int)size];
        new DataInputStream(program).readFully(bytes);
        String candidate = null;
        int start = 0;
        for (int end = 0; end < bytes.length; end++) {
            if (bytes[end] != 0) continue;
            int length = end - start;
            if (length > 4 && length <= 68) {
                String name = new String(bytes,start,length,java.nio.charset.StandardCharsets.US_ASCII);
                if (name.matches("[a-zA-Z0-9 _-][a-zA-Z0-9 ._-]*\\.ino")) {
                    String folder = name.substring(0,length-4);
                    if (candidate != null && !candidate.equals(folder)) return fallback;
                    candidate = folder;
                }
            }
            start = end + 1;
        }
        return candidate == null ? fallback : candidate;
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        Path sd = Files.createDirectory(file.toPath().resolveSibling("sd"));
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            String bin = new File(name).getName();
            if (bin.length() < 5 || !cartridge(bin)) throw new IOException("Choose a META BIN or ZIP.");
            String folder;
            try (InputStream in = new FileInputStream(file)) {
                folder = sdFolder(in,file.length(),bin.substring(0,bin.length()-4));
            }
            Path gameDir = sd.resolve(folder).normalize();
            if (!gameDir.startsWith(sd) || gameDir.equals(sd)) throw new IOException("Invalid game name.");
            Files.createDirectories(gameDir);
            Files.copy(file.toPath(),gameDir.resolve(bin));
            return super.inspect(context,file,name,info);
        }
        // The binary and its SD resources form one game edition. Reimporting it preserves the writable card.
        String id = SourceIdentity.sha256(file);
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry program = selectImage(zip);
            if (program == null) throw new IOException("No Gamebuino META program found.");
            String prefix = program.getName().substring(0,program.getName().lastIndexOf('/') + 1);
            String bin = new File(program.getName()).getName();
            String folder = prefix.isEmpty() ? bin.substring(0,bin.length()-4) : new File(prefix).getName();
            try (InputStream in = zip.getInputStream(program)) {
                folder = sdFolder(in,program.getSize(),folder);
            }
            Path gameDir = sd.resolve(folder).normalize();
            if (!gameDir.startsWith(sd) || gameDir.equals(sd)) throw new IOException("Invalid game directory.");
            long used = 0;
            for (ZipEntry e : Collections.list(zip.entries())) {
                if (e.isDirectory() || !e.getName().startsWith(prefix)) continue;
                String relative = e.getName().substring(prefix.length()).replace('\\','/');
                Path output = gameDir.resolve(relative).normalize();
                if (!output.startsWith(gameDir) || output.equals(gameDir)) throw new IOException("Invalid SD file path.");
                if (e.getSize() < 0 || e.getSize() > 64L * 1024 * 1024 - used)
                    throw new IOException("Game files exceed the emulated SD card capacity.");
                used += e.getSize();
                Files.createDirectories(output.getParent());
                try (InputStream in = zip.getInputStream(e)) { Files.copy(in,output); }
                if (relative.equalsIgnoreCase("icon.bmp")) {
                    GameArtwork.extractArchive(file,file.getParentFile(),e.getName(),false);
                }
            }
        }
        super.inspect(context,file,name,info);
        return id;
    }
}
