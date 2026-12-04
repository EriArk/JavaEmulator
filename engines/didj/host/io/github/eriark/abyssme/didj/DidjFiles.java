// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.DidjPackage;
import ru.playsoftware.j2meloader.catalog.DidjFat;

final class DidjFiles {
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
            try (InputStream in=zip.getInputStream(e)) {
                if (Files.copy(in,dst)!=e.getSize()) throw new IOException("Incomplete Didj file");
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
