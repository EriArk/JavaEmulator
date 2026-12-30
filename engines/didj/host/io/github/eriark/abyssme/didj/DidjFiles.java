// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.DidjPackage;
import ru.playsoftware.j2meloader.catalog.DidjFat;

final class DidjFiles {
    // Check each stored path segment. Guest JFFS2 links are regular files containing target text.
    static Path directory(Path root, Path relative) {
        for (Path name : relative) {
            root = root.resolve(name);
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return null;
        }
        return root;
    }

    static boolean nonempty(Path file) {
        try {
            BasicFileAttributes attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            return attrs.isRegularFile() && attrs.size() > 0;
        } catch (IOException missing) { return false; }
    }

    private static Path[] store(Path system) {
        Path shelf = system.getParent();
        return new Path[]{shelf.getParent(), shelf, system, system.resolve("components")};
    }

    static boolean storeReady(Path system) {
        for (Path dir : store(system)) if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) return false;
        return true;
    }

    static void createStore(Path system) throws IOException {
        for (Path dir : store(system)) {
            if (Files.notExists(dir, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(dir);
            if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Choose a writable Didj library without linked system folders.");
        }
    }

    static Path component(Path ref) {
        try {
            BasicFileAttributes attrs = Files.readAttributes(ref, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attrs.isRegularFile() || attrs.size() < 64 || attrs.size() > 66) return null;
            byte[] bytes = new byte[(int) attrs.size()];
            try (DataInputStream in = new DataInputStream(Files.newInputStream(ref, LinkOption.NOFOLLOW_LINKS))) {
                in.readFully(bytes);
                if (in.read() != -1) return null;
            }
            String value = new String(bytes, StandardCharsets.US_ASCII);
            if (!value.matches("[0-9a-f]{64}(\\r?\\n)?")) return null;
            return directory(ref.getParent().resolve("components"), Paths.get(value.substring(0, 64), "firmware"));
        } catch (IOException unreadable) { return null; }
    }

    // Only on reimport, on the setup worker. Leave a matching installation and its extra files alone.
    private static boolean matches(Path fresh, Path version) throws IOException {
        byte[] a = new byte[16384], b = new byte[a.length];
        try (java.util.stream.Stream<Path> paths = Files.walk(fresh)) {
            // Parents are visited before their children, including the component directory itself.
            for (Iterator<Path> it = paths.iterator(); it.hasNext();) {
                Path source = it.next(), stored = version.resolve(fresh.relativize(source));
                if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
                    if (!Files.isDirectory(stored, LinkOption.NOFOLLOW_LINKS)) return false;
                    continue;
                }
                if (!Files.isRegularFile(stored, LinkOption.NOFOLLOW_LINKS)) return false;
                long left = Files.size(source);
                if (Files.size(stored) != left) return false;
                try (DataInputStream in = new DataInputStream(Files.newInputStream(source));
                     DataInputStream old = new DataInputStream(Files.newInputStream(stored, LinkOption.NOFOLLOW_LINKS))) {
                    while (left > 0) {
                        int n = (int) Math.min(left, a.length);
                        in.readFully(a, 0, n);
                        old.readFully(b, 0, n);
                        if (!Arrays.equals(a, b)) return false;
                        left -= n;
                    }
                }
            }
        }
        return true;
    }

    // Providers are recreated by the setup queue. Serialize publication across instances.
    static synchronized void activate(Path system, String key, String digest, Path fresh) throws IOException {
        Path ref = system.resolve(key + ".ref");
        Path incoming = fresh.resolveSibling("active");
        Files.write(incoming, Collections.singleton(digest), StandardCharsets.US_ASCII);
        Path version = system.resolve("components").resolve(digest);
        // A matching source hash does not prove that the extracted copy is still complete.
        boolean exists = Files.exists(version, LinkOption.NOFOLLOW_LINKS);
        boolean replace = exists && !matches(fresh, version);
        Path previous = replace ? Files.createTempDirectory(version.getParent(), ".repair-").resolve("previous") : null;
        boolean moved = false;
        try {
            if (replace) Files.move(version, previous, StandardCopyOption.ATOMIC_MOVE);
            if (!exists || replace) {
                Files.move(fresh, version, StandardCopyOption.ATOMIC_MOVE);
                moved = true;
            }
            Files.move(incoming, ref, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            // Keep the previous copy outside staging if a storage error also prevents rollback.
            if (moved) Files.move(version, fresh, StandardCopyOption.ATOMIC_MOVE);
            if (replace && Files.exists(previous, LinkOption.NOFOLLOW_LINKS))
                Files.move(previous, version, StandardCopyOption.ATOMIC_MOVE);
            throw failure;
        } finally {
            if (replace && Files.notExists(previous, LinkOption.NOFOLLOW_LINKS))
                Files.deleteIfExists(previous.getParent());
        }
        if (replace) remove(previous.getParent());
    }

    private static Path member(Path base,String path) throws IOException {
        Path target=base;
        for (String part:path.split("/")) target=target.resolve(DidjPackage.leaf(part));
        return target;
    }
    static void remove(Path folder) throws IOException {
        if (!Files.exists(folder,LinkOption.NOFOLLOW_LINKS)) return;
        if (Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)) try (DirectoryStream<Path> children=Files.newDirectoryStream(folder)) {
            for (Path p:children) remove(p);
        }
        Files.delete(folder);
    }
    private static boolean isZip(File file) throws IOException {
        try (DataInputStream in=new DataInputStream(new FileInputStream(file))) { return in.readInt()==0x504b0304; }
    }
    private static void unzip(ZipFile zip,String prefix,Path where) throws IOException {
        long total=0;
        for (Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();) {
            ZipEntry e=it.nextElement(); String path=e.getName();
            if (e.isDirectory() || !path.startsWith(prefix)) continue;
            if (e.getSize()<0 || e.getSize()>(256L<<20) || (total+=e.getSize())>(512L<<20)) throw new IOException("Invalid Didj archive size");
            Path dst=member(where,path.substring(prefix.length()));
            Files.createDirectories(dst.getParent());
            try (CheckedInputStream in=new CheckedInputStream(zip.getInputStream(e),new CRC32())) {
                if (Files.copy(in,dst)!=e.getSize() || in.getChecksum().getValue()!=e.getCrc())
                    throw new IOException("Incomplete or damaged Didj file");
            }
        }
    }
    private static Properties meta(ZipFile z,ZipEntry e) throws IOException {
        try (InputStream in=z.getInputStream(e)) { return DidjPackage.metadata(in); }
    }
    static Properties cart(File file,Path folder) throws IOException {
        Files.createDirectories(folder);
        if (isZip(file)) {
            try (ZipFile zip=new ZipFile(file)) {
                String prefix=null; ZipEntry nested=null;
                for (ZipEntry e:Collections.list(zip.entries())) {
                    if (e.getName().endsWith("/meta.inf") && DidjPackage.game(meta(zip,e))) {
                        if (prefix!=null) throw new IOException("Choose one Didj game");
                        prefix=e.getName().substring(0,e.getName().lastIndexOf('/')+1);
                    } else if (e.getName().toLowerCase(Locale.ROOT).endsWith(".lfp")) {
                        try (InputStream in=zip.getInputStream(e)) {
                            if (DidjPackage.gameStream(in)) {
                                if (nested!=null) throw new IOException("Choose one Didj game");
                                nested=e;
                            }
                        }
                    }
                }
                if (prefix!=null) {
                    String leaf=Paths.get(prefix).getFileName().toString();
                    unzip(zip,prefix,folder.resolve(DidjPackage.leaf(leaf)));
                } else if (nested!=null) {
                    Path tmp=Files.createTempFile(folder.getParent(),"didj-",".lfp");
                    try (InputStream in=zip.getInputStream(nested)) {
                        Files.copy(in,tmp,StandardCopyOption.REPLACE_EXISTING);
                        Properties game=cart(tmp.toFile(),folder);
                        Files.move(tmp,file.toPath(),StandardCopyOption.REPLACE_EXISTING);
                        return game;
                    } finally { Files.deleteIfExists(tmp); }
                } else {
                    Path image=DidjPackage.wrappedCartridge(zip,folder.getParent());
                    if (image==null) throw new IOException("No Didj application in this package");
                    try {
                        DidjFat.extract(image.toFile(),folder);
                        Files.move(image,file.toPath(),StandardCopyOption.REPLACE_EXISTING);
                    } finally { Files.deleteIfExists(image); }
                }
            }
        } else DidjFat.extract(file,folder);
        try (DirectoryStream<Path> dirs=Files.newDirectoryStream(folder)) {
            for (Path dir:dirs) {
                Path manifest=dir.resolve("meta.inf");
                if (!Files.isRegularFile(manifest)) continue;
                Properties p;
                try (InputStream in=Files.newInputStream(manifest)) { p=DidjPackage.metadata(in); }
                if (!DidjPackage.game(p)) continue;
                Path executable=dir.resolve(DidjPackage.leaf(p.getProperty("AppSo","App.so")));
                try (DataInputStream in=new DataInputStream(Files.newInputStream(executable))) {
                    if (in.readInt()!=0x7f454c46) throw new IOException("Invalid Didj executable");
                }
                p.setProperty("folder",dir.getFileName().toString());
                return p;
            }
        }
        throw new IOException("No Didj game descriptor and executable found");
    }
    /** Returns the component key and optionally unpacks that component into a fresh runtime tree. */
    static String system(File source,Path root) throws IOException {
        if (!isZip(source)) {
            if (root!=null) {
                DidjFat.extract(source,root.resolve("firmware/os"));
                if (!Files.isDirectory(root.resolve("firmware/os/Base/Brio"))) throw new IOException("Choose the Didj OS partition");
            } else throw new IOException("Use the Didj OS partition through the system importer");
            return "os";
        }
        try (ZipFile z=new ZipFile(source)) {
            if (z.getEntry("firmware/rootfs/lib/libc.so.0")!=null && z.getEntry("firmware/os/Base/Brio/lib/libDisplayMPI.so")!=null) {
                if (root!=null) unzip(z,"firmware/",root.resolve("firmware"));
                return "firmware";
            }
            for (ZipEntry e:Collections.list(z.entries())) {
                if (!e.getName().endsWith("/meta.inf")) continue;
                Properties p=meta(z,e);
                if (!"Didj".equalsIgnoreCase(p.getProperty("Device"))) continue;
                String prefix=e.getName().substring(0,e.getName().lastIndexOf('/')+1);
                String component=DidjPackage.leaf(Paths.get(prefix).getFileName().toString());
                if ("Avatar".equalsIgnoreCase(p.getProperty("Type"))) {
                    if (root!=null) unzip(z,prefix,root.resolve("firmware/os/Data/Avatars").resolve(component));
                    return "avatar-"+component;
                }
                if (!"System".equalsIgnoreCase(p.getProperty("Type"))) continue;
                ZipEntry img=z.getEntry(prefix+"erootfs.jffs2");
                if (img!=null) {
                    if (root!=null) try (DataInputStream in=new DataInputStream(z.getInputStream(img))) {
                        if (img.getSize()<68 || img.getSize()>64L<<20) throw new IOException("Invalid Didj rootfs size");
                        byte[] bytes=new byte[(int)img.getSize()]; in.readFully(bytes);
                        CRC32 crc=new CRC32();
                        crc.update(bytes);
                        if (crc.getValue()!=img.getCrc()) throw new IOException("Damaged Didj root filesystem LFP");
                        DidjRootfs.unpack(bytes,root.resolve("firmware/rootfs"));
                    }
                    return "rootfs";
                }
                if (root!=null) unzip(z,prefix,root.resolve("firmware/os/Base").resolve(component));
                return "base-"+component;
            }
        }
        throw new IOException("Choose a Didj system LFP, OS partition or prepared firmware ZIP");
    }
}
