/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gp32;

import android.content.Context;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.NewPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

public final class Gp32Library extends ManagedGameLibrary {
    public Gp32Library() { super("gp32", Gp32GameActivity.class); }

    @Override public java.io.Closeable reserveSaveData(Context context) throws IOException {
        return BuildConfig.GP32_PORTABLE ? Gp32SaveLock.acquire(context) : null;
    }

    @Override public boolean canCreateSaveCard(Context context, String itemPath) throws IOException {
        try {
            return saveCardDirectory(context, itemPath) != null && Gp32SaveLock.available(context);
        } catch (IOException e) {
            return false;
        }
    }

    @Override public void createSaveCard(Context context, String itemPath) throws IOException {
        if (!homebrewItem(itemPath)) throw new IOException("Invalid GP32 homebrew item");
        try (Gp32SaveLock guard = Gp32SaveLock.acquire(context)) {
            Path saves = saveCardDirectory(context, itemPath);
            if (saves == null) throw new IOException("GP32 save card setup is unavailable");
            // Only these two components may be missing before the first launch.
            for (Path dir : new Path[]{saves.getParent(), saves}) {
                if (Files.notExists(dir, NOFOLLOW_LINKS)) Files.createDirectory(dir);
                if (!realDirectory(dir)) throw new IOException("Invalid GP32 save directory");
            }
            Gp32SaveCard.create(saves);
        }
    }

    private static boolean homebrewItem(String path) {
        return BuildConfig.GP32_PORTABLE && path != null && path.matches("gp32/[0-9a-f]{64}");
    }

    private static boolean realDirectory(Path path) throws IOException {
        return Files.isDirectory(path, NOFOLLOW_LINKS) && path.equals(path.toRealPath());
    }

    private static boolean singleFile(Path path) throws IOException {
        return Files.isRegularFile(path, NOFOLLOW_LINKS) && path.equals(path.toRealPath())
                && Integer.valueOf(1).equals(Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS));
    }

    /** Read the installed package without AtomicFile recovery or any save directory writes. */
    private Path saveCardDirectory(Context context, String itemPath) throws IOException {
        if (!homebrewItem(itemPath) || !StoragePaths.available(context) || StoragePaths.moving(context)) return null;
        String id = itemPath.substring("gp32/".length());
        Path packages = root(context).toPath();
        Path dir = packages.resolve(id);
        Path metadata = dir.resolve("card.properties");
        if (!realDirectory(dir) || !singleFile(metadata)
                || !Files.notExists(dir.resolve("card.properties.bak"), NOFOLLOW_LINKS)
                || !Files.notExists(dir.resolve("card.properties.new"), NOFOLLOW_LINKS)) return null;
        Properties info = new Properties();
        try (InputStream in = Files.newInputStream(metadata, NOFOLLOW_LINKS)) {
            info.load(in);
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        if (!variant(info).matches("gxb|fxe")) return null;
        Path game = dir.resolve(filename(info));
        if (!singleFile(game)) return null;
        byte[] header = new byte[32];
        try (DataInputStream in = new DataInputStream(Files.newInputStream(game, NOFOLLOW_LINKS))) {
            in.readFully(header);
            checkRaw(ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN), Files.size(game));
        }
        // archiveSha256 may describe the source ZIP. The directory ID identifies the extracted bytes.
        if (!id.equals(SourceIdentity.sha256(game.toFile())) || !StoragePaths.available(context)
                || StoragePaths.moving(context) || !packages.equals(root(context).toPath())) return null;
        Path data = packages.getParent().resolve("data");
        Path saves = data.resolve(id);
        if (Files.notExists(data, NOFOLLOW_LINKS)) return Files.isWritable(data.getParent()) ? saves : null;
        if (!realDirectory(data)) return null;
        if (Files.notExists(saves, NOFOLLOW_LINKS)) return Files.isWritable(data) ? saves : null;
        return Gp32SaveCard.canCreate(saves) ? saves : null;
    }

    @Override protected void imported(Context context, String id, Properties info) throws IOException {
        if (!"bin".equals(variant(info))) return;
        Path system = new File(StoragePaths.library(context), "gp32/system").toPath();
        Files.createDirectories(system);
        Path staging = Files.createTempFile(system, ".bios-", ".tmp");
        try {
            Files.copy(installed(context, id).toPath(), staging, StandardCopyOption.REPLACE_EXISTING);
            Files.move(staging, system.resolve("gp32166m.bin"), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    @Override protected boolean acceptsNewPackage(NewPackage expected) {
        String name = expected.displayName;
        return BuildConfig.GP32_PROBE && BuildConfig.GP32_PORTABLE && expected.platform == 9
                && name.length() > 4 && name.toLowerCase(Locale.ROOT).endsWith(".gxb")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0;
    }

    @Override protected String inspectNew(Context context, File file, String name, Properties info) throws IOException {
        // Never inherit a competing FXE filename or trigger AtomicFile recovery on its card.
        checkRaw(header(file), file.length());
        info.setProperty("format", "gxb");
        return SourceIdentity.sha256(file);
    }

    private static ByteBuffer header(File file) throws IOException {
        byte[] head = new byte[(int)Math.min(file.length(), 1124)];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) { in.readFully(head); }
        return ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            name = Gp32Archive.unpack(file, BuildConfig.GP32_PORTABLE);
            int dot = name.lastIndexOf('.');
            if (dot > 0) info.setProperty("title", name.substring(0, dot));
        }
        String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        ByteBuffer b = header(file);
        byte[] head = b.array();
        switch (ext) {
            case "bin":
                if (head.length < 32 || file.length() > 512 * 1024) throw new IOException("Invalid GP32 BIOS size");
                int vector = b.getInt(0);
                if ((vector & 0x0e000000) != 0x0a000000 && (vector & 0x0f7ff000) != 0x051ff000)
                    throw new IOException("Missing GP32 BIOS reset vector");
                break;
            case "gxb":
            case "fxe":
                if (BuildConfig.GP32_PORTABLE) {
                    checkRaw(b, file.length());
                    break;
                }
                if ("gxb".equals(ext)) throw new IOException("GXB files require the portable GP32 core");
                if (head.length >= 32 && (b.getInt(0) & 0x0f000000) == 0x0a000000) {
                    long base = Integer.toUnsignedLong(b.getInt(4));
                    long bss = Integer.toUnsignedLong(b.getInt(12));
                    if (base >= 0x0c000000 && base < 0x0e000000 && Integer.toUnsignedLong(b.getInt(8)) >= base
                            && bss >= base && Integer.toUnsignedLong(b.getInt(16)) >= bss) break;
                }
                if (head.length < 1124 || b.getInt(0) != 0x20657866 || b.getInt(8) != 0x454 ||
                        b.getInt(1116) < 32 || b.getInt(1120) <= 0 ||
                        1124L + b.getInt(1116) + b.getInt(1120) > file.length())
                    throw new IOException("Invalid GP32 FXE header");
                int end = 12;
                while (end < 44 && head[end] >= 32 && head[end] < 127) end++;
                if (end > 12 && (end == 44 || head[end] == 0)) {
                    String title = new String(head, 12, end - 12, StandardCharsets.US_ASCII).trim();
                    if (!title.isEmpty()) info.setProperty("title", title);
                }
                break;
            case "fpk":
                if (BuildConfig.GP32_PORTABLE) throw new IOException("FPK packages require the original GP32 core");
                if (head.length < 0x90 || b.getInt(0) != 0x474b5047) throw new IOException("Missing GP32 GPKG header");
                break;
            case "smc":
                long length = file.length();
                if (BuildConfig.GP32_PORTABLE) {
                    checkCard(head, length);
                    break;
                }
                boolean nand = length >= 528 * 32 && length % (528 * 32) == 0;
                boolean header = length > 1024 && (head[0] == (byte)0xec || head[0] == (byte)0x98)
                        && (length - 1024) % 264 == 0;
                boolean fat = length >= 512 && length % 512 == 0 && head[510] == 0x55 && head[511] == (byte)0xaa;
                if (!nand && !header && !fat) throw new IOException("Unrecognized SmartMedia card geometry");
                break;
            default: throw new IOException(BuildConfig.GP32_PORTABLE ? "Choose a GP32 .gxb, .smc or BIOS .bin file"
                    : "Choose a GP32 .fxe, .fpk, .smc or BIOS .bin file");
        }
        String id = SourceIdentity.sha256(file);
        if (BuildConfig.GP32_PORTABLE) {
            File dir = new File(root(context), id);
            if (new File(dir, "card.properties").isFile()) {
                // A raw program can be reimported under either extension. Keep the
                // installed filename so the shared importer updates the same card.
                String previous = variant(load(dir));
                if (ext.matches("gxb|fxe") && previous.matches("gxb|fxe")) ext = previous;
                else if (!ext.equals(previous)) throw new IOException("Already installed as another GP32 format");
            }
        }
        info.setProperty("format", ext);
        return id;
    }

    @Override protected boolean refreshContentOnImport(Properties info) {
        // Repair a missing or damaged package before copying a reimported BIOS.
        // Writable cards and checkpoints are stored separately under data/.
        return BuildConfig.GP32_PORTABLE;
    }

    static void checkRaw(ByteBuffer header, long length) throws IOException {
        if (length >= 32 && header.limit() >= 32 && header.getInt(0) >>> 24 == 0xea) {
            long base = Integer.toUnsignedLong(header.getInt(4));
            long end = Integer.toUnsignedLong(header.getInt(8));
            long bss = Integer.toUnsignedLong(header.getInt(12));
            long limit = Integer.toUnsignedLong(header.getInt(16));
            if (base >= 0x0c000000 && (base & 3) == 0 && base + length <= 0x0c800000
                    && base <= end && end <= base + length && base <= bss && bss <= limit
                    && limit <= 0x0c800000) return;
        }
        throw new IOException("Choose a standalone raw GP32 GXB program");
    }

    static void checkCard(byte[] head, long length) throws IOException {
        int[] models = {0xe3, 0xe6, 0x73, 0x75, 0x76, 0x79};
        for (int i = 0; i < models.length; i++) {
            long size = (528L * 8192) << i;
            if (length == size || (length == size + 1024 && head.length >= 2
                    && (head[0] == (byte)0xec || head[0] == (byte)0x98) && (head[1] & 255) == models[i])) return;
        }
        throw new IOException("Choose a 4–128 MiB raw SmartMedia image with 512-byte pages and 16 spare bytes per page");
    }

    @Override protected void extractInstalledArt(File game, File dir) throws IOException {
        if (!game.getName().endsWith(".fxe") || game.length()<1124) return;
        try (RandomAccessFile f=new RandomAccessFile(game,"r")) {
            if (f.readInt()!=0x66786520) return;
            f.seek(92);
            byte[] icon=new byte[1024];
            f.readFully(icon);
            int[] levels={0,51,84,102,127,168,204,255}, blue={0,84,168,255};
            int[] pixels=new int[1024];
            for (int x=0;x<32;x++) for (int y=0;y<32;y++) {
                int index=icon[x*32+31-y]&255;
                pixels[y*32+x]=0xff000000 | levels[index>>5]<<16 | levels[(index>>2)&7]<<8 | blue[index&3];
            }
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(pixels,32,32,android.graphics.Bitmap.Config.ARGB_8888);
            try { ru.playsoftware.j2meloader.applist.GameArtwork.writeBitmap(new File(dir,"icon.png"),bitmap); }
            finally { bitmap.recycle(); }
        }
    }
    File installed(Context c, String id) throws IOException {
        if (id == null || !id.matches("[0-9a-f]{64}")) throw new IOException("Invalid GP32 game identity");
        File dir = new File(root(c), id);
        return new File(dir, filename(load(dir)));
    }
    @Override protected void configureProfile(ProfileModel profile) { LibretroKeys.defaultMappings(profile); }
    @Override protected String variant(Properties p) { return p.getProperty("format", ""); }
    @Override protected String filename(Properties p) {
        String ext = variant(p);
        return ext.matches("gxb|fxe|fpk|smc|bin") ? "game." + ext : "unknown";
    }
    @Override protected int firstCardId() { return -1700000000; }
    @Override protected int platformId(Properties p) { return 9; }
    @Override protected String platformName(Properties p) { return "GamePark GP32"; }
}
