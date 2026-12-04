// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class DidjLibrary extends CartridgeLibrary {
    public DidjLibrary() { super("didj",DidjActivity.class); }
    @Override protected int platformId(Properties p) { return 79; }
    @Override protected String platformName(Properties p) { return "LeapFrog Didj"; }
    @Override protected String variant(Properties p) { return "Didj"; }
    @Override protected int firstCardId() { return -471000000; }
    @Override protected String filename(Properties p) { return "game.didj"; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".lfp"); }
    @Override protected String inspect(Context c,File file,String name,Properties p) throws IOException {
        Path root=file.getParentFile().toPath();
        Properties game=DidjFiles.cart(file,root.resolve("cart"));
        p.setProperty("title",game.getProperty("Name",name));
        Path dir=root.resolve("cart").resolve(game.getProperty("folder"));
        for (String key:new String[]{"Icon","LargeIcon","PreviewImage"}) {
            if (!game.containsKey(key)) continue;
            Path src=dir.resolve(ru.playsoftware.j2meloader.catalog.DidjPackage.leaf(game.getProperty(key)));
            if (Files.isRegularFile(src)) { Files.copy(src,root.resolve("icon.png")); break; }
        }
        return SourceIdentity.sha256(file);
    }
    private static Path system(Context c) { return new File(StoragePaths.library(c),"didj/system").toPath(); }
    @Override public synchronized void installSystemFile(Context c,Uri uri,String model) throws IOException {
        Path system=system(c), components=system.resolve("components");
        Files.createDirectories(components);
        Path stage=Files.createTempDirectory(components,".import-");
        try {
            Path source=stage.resolve("source");
            try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                if (in==null) throw new IOException("Cannot open Didj system file");
                Files.copy(in,source);
            }
            String digest=SourceIdentity.sha256(source.toFile());
            String key=DidjFiles.system(source.toFile(),stage);
            Files.delete(source);
            Path version=components.resolve(digest);
            if (!Files.isDirectory(version)) Files.move(stage,version,StandardCopyOption.ATOMIC_MOVE);
            Path temp=Files.createTempFile(system,".active-",null);
            try {
                Files.write(temp,Collections.singleton(digest),StandardCharsets.US_ASCII);
                Files.move(temp,system.resolve(key+".ref"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } finally { Files.deleteIfExists(temp); }
        } finally { DidjFiles.remove(stage); }
    }
    // Build links in internal cache. Imported media and saves can live on removable storage.
    static Path runtime(Context c) throws IOException {
        Path system=system(c);
        TreeMap<String,Path> parts=new TreeMap<>();
        if (Files.isDirectory(system)) try (DirectoryStream<Path> refs=Files.newDirectoryStream(system,"*.ref")) {
            for (Path ref:refs) {
                String version=new String(Files.readAllBytes(ref),StandardCharsets.US_ASCII).trim();
                if (!version.matches("[0-9a-f]{64}")) throw new IOException("Invalid Didj system reference");
                String key=ref.getFileName().toString().replaceFirst("\\.ref$","");
                parts.put(key,system.resolve("components").resolve(version).resolve("firmware"));
            }
        }
        Path out=Files.createTempDirectory(c.getCacheDir().toPath(),"didj-session-");
        try {
            Path firmware=out.resolve("firmware"), base=firmware.resolve("os/Base");
            Path data=firmware.resolve("os/Data");
            Path avatars=data.resolve("Avatars");
            Files.createDirectories(base);
            Files.createDirectories(avatars);
            for (String key:new String[]{"firmware","os","rootfs"}) {
                Path tree=parts.get(key);
                if (tree==null) continue;
                link(tree.resolve("rootfs"),firmware.resolve("rootfs"));
                children(tree.resolve("os"),firmware.resolve("os"),"Base","Data");
                children(tree.resolve("os/Data"),data,"Avatars");
                children(tree.resolve("os/Data/Avatars"),avatars);
                children(tree.resolve("os/Base"),base);
            }
            for (Map.Entry<String,Path> e:parts.entrySet()) {
                if (e.getKey().startsWith("base-")) children(e.getValue().resolve("os/Base"),base);
                if (e.getKey().startsWith("avatar-")) children(e.getValue().resolve("os/Data/Avatars"),avatars);
            }
            if (!Files.isRegularFile(firmware.resolve("rootfs/lib/libc.so.0")) ||
                    !Files.isRegularFile(base.resolve("Brio/lib/libDisplayMPI.so")) ||
                    !Files.isDirectory(base.resolve("lib"))) throw new IOException("Add the Didj root filesystem, Brio and Base_lib in the platform library.");
            return out;
        } catch (IOException ex) { DidjFiles.remove(out); throw ex; }
    }
    private static void children(Path src,Path dst,String... skip) throws IOException {
        if (Files.isDirectory(src)) try (DirectoryStream<Path> items=Files.newDirectoryStream(src)) {
            for (Path p:items) if (!Arrays.asList(skip).contains(p.getFileName().toString())) link(p,dst.resolve(p.getFileName()));
        }
    }
    private static void link(Path src,Path dest) throws IOException {
        if (!Files.exists(src)) return;
        Files.deleteIfExists(dest);
        Files.createSymbolicLink(dest,src.toAbsolutePath());
    }
}
