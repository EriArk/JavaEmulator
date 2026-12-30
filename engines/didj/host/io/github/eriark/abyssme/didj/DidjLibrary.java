// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import java.io.*;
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

    private enum Part {
        ROOT("rootfs", "rootfs", "rootfs/lib/libc.so.0", "Didj LF1000 root filesystem LFP (erootfs.jffs2)"),
        BRIO("base-Brio", "os/Base/Brio", "os/Base/Brio/lib/libDisplayMPI.so", "Didj Brio LFP (libDisplayMPI.so)"),
        BASE("base-lib", "os/Base/lib", null, "Didj Base_lib LFP (shared libraries)");

        final String key, hint;
        final Path directory, marker;
        Part(String key, String directory, String marker, String hint) {
            this.key = key;
            this.directory = Paths.get(directory);
            this.marker = marker == null ? null : Paths.get(marker);
            this.hint = hint;
        }

        boolean suppliedBy(String name) {
            return key.equals(name) || "firmware".equals(name) || (this != ROOT && "os".equals(name));
        }

        boolean present(Path tree) {
            if (tree == null) return false;
            if (marker != null)
                return DidjFiles.directory(tree, marker.getParent()) != null && DidjFiles.nonempty(tree.resolve(marker));
            Path lib = DidjFiles.directory(tree, directory);
            if (lib == null) return false;
            // Base_lib also contains meta.inf. Look for a payload, without walking the tree on Play.
            try (DirectoryStream<Path> files = Files.newDirectoryStream(lib)) {
                int remaining = 256;
                for (Path file : files) {
                    if (--remaining < 0) break;
                    String name = file.getFileName().toString();
                    if ((name.endsWith(".so") || name.contains(".so.")) && DidjFiles.nonempty(file)) return true;
                }
            } catch (IOException | DirectoryIteratorException unreadable) { return false; }
            return false;
        }
    }

    // A broken higher-priority reference still selects that component. Never silently use an older copy.
    private static final class Selection {
        final Map<Part, Path> selected = new EnumMap<>(Part.class);
        final Map<String, Path> trees = new HashMap<>();

        Selection(Path system) {
            if (!DidjFiles.storeReady(system)) return;
            select(system, "firmware");
            select(system, "os");
            for (Part part : Part.values()) select(system, part.key);
        }

        private void select(Path system, String key) {
            Path ref = system.resolve(key + ".ref");
            if (Files.notExists(ref, LinkOption.NOFOLLOW_LINKS)) return;
            Path tree = DidjFiles.component(ref);
            if (tree != null) trees.put(key, tree);
            for (Part part : Part.values()) if (part.suppliedBy(key)) selected.put(part, tree);
        }

        String missing() {
            List<String> needed = new ArrayList<>();
            for (Part part : Part.values()) if (!part.present(selected.get(part))) needed.add(part.hint);
            return needed.isEmpty() ? null : String.join("\n", needed);
        }
    }

    @Override protected String missingSystemFile(Context c, String id, String format) {
        return new Selection(system(c)).missing();
    }

    @Override public synchronized void installSystemFile(Context c,Uri uri,String model) throws IOException {
        Path system=system(c), components=system.resolve("components");
        DidjFiles.createStore(system);
        Path stage=Files.createTempDirectory(components,".import-");
        try {
            Path source=stage.resolve("source");
            String digest;
            try (InputStream in=c.getContentResolver().openInputStream(uri)) {
                if (in==null) throw new IOException("Cannot open Didj system file");
                digest=SourceIdentity.copyAndHash(in,source.toFile());
            }
            Path fresh=Files.createDirectory(stage.resolve("fresh"));
            String key=DidjFiles.system(source.toFile(),fresh);
            Files.delete(source);
            for (Part part : Part.values()) {
                if (part.suppliedBy(key) && !part.present(fresh.resolve("firmware")))
                    throw new IOException("Incomplete Didj package. Choose the " + part.hint + ".");
            }
            DidjFiles.activate(system, key, digest, fresh);
        } finally { DidjFiles.remove(stage); }
    }
    // Build links in internal cache. Imported media and saves can live on removable storage.
    static Path runtime(Context c) throws IOException {
        Path system=system(c);
        Selection parts=new Selection(system);
        String missing=parts.missing();
        if (missing!=null) throw new IOException(missing);
        Path out=Files.createTempDirectory(c.getCacheDir().toPath(),"didj-session-");
        try {
            Path firmware=out.resolve("firmware"), base=firmware.resolve("os/Base");
            Path data=firmware.resolve("os/Data");
            Path avatars=data.resolve("Avatars");
            Files.createDirectories(base);
            Files.createDirectories(avatars);
            for (Part part : Part.values()) {
                link(parts.selected.get(part).resolve(part.directory),firmware.resolve(part.directory));
            }
            for (String key:new String[]{"firmware","os"}) {
                Path tree=parts.trees.get(key);
                if (tree==null) continue;
                children(tree,"os",firmware.resolve("os"),"Base","Data");
                children(tree,"os/Data",data,"Avatars");
                children(tree,"os/Data/Avatars",avatars);
                children(tree,"os/Base",base,"Brio","lib");
            }
            // Optional packages may add fonts and avatars, never replace the three checked paths.
            try (DirectoryStream<Path> refs=Files.newDirectoryStream(system,"*.ref")) {
                for (Path ref:refs) {
                    String name=ref.getFileName().toString();
                    boolean avatar=name.startsWith("avatar-");
                    if (!avatar && !name.startsWith("base-")) continue;
                    String leaf=name.substring(avatar?7:5,name.length()-4);
                    if (leaf.isEmpty() || leaf.equals(".") || leaf.equals("..") ||
                            (!avatar && (leaf.equals("Brio") || leaf.equals("lib")))) continue;
                    Path tree=DidjFiles.component(ref);
                    if (tree==null) continue;
                    Path source=DidjFiles.directory(tree,Paths.get(avatar?"os/Data/Avatars":"os/Base",leaf));
                    if (source!=null) link(source,(avatar?avatars:base).resolve(leaf));
                }
            }
            return out;
        } catch (IOException | RuntimeException ex) { DidjFiles.remove(out); throw ex; }
    }
    private static void children(Path tree,String path,Path dst,String... skip) throws IOException {
        Path src=DidjFiles.directory(tree,Paths.get(path));
        if (src!=null) try (DirectoryStream<Path> items=Files.newDirectoryStream(src)) {
            for (Path p:items) if (!Files.isSymbolicLink(p) && !Arrays.asList(skip).contains(p.getFileName().toString()))
                link(p,dst.resolve(p.getFileName()));
        }
    }
    private static void link(Path src,Path dest) throws IOException {
        Files.deleteIfExists(dest);
        Files.createSymbolicLink(dest,src.toAbsolutePath());
    }
}
