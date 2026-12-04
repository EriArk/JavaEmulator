// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.InflaterInputStream;

/** Reads little-endian JFFS2 dirents and inode fragments from the LF1000 system package. */
final class DidjRootfs {
    private final byte[] image;
    private final ByteBuffer fields;
    private final Map<Integer, List<Integer>> files = new HashMap<>();
    private final Map<Integer, Map<String,Integer>> directories = new HashMap<>();

    private DidjRootfs(byte[] image) {
        this.image = image;
        fields = ByteBuffer.wrap(image).order(ByteOrder.LITTLE_ENDIAN);
    }
    static void unpack(byte[] image, Path out) throws IOException {
        DidjRootfs fs = new DidjRootfs(image);
        fs.index();
        fs.write(1,out,new HashSet<>());
        if (!Files.isRegularFile(out.resolve("lib/libc.so.0"))) throw new IOException("Missing Didj root filesystem");
    }
    private int word(int at) { return fields.getInt(at); }
    private void index() throws IOException {
        for (int at=0; at+12<=image.length;) {
            if ((fields.getShort(at)&65535)!=0x1985) { at+=4; continue; }
            int len=word(at+4);
            if (len<12 || len>image.length-at) throw new IOException("Damaged JFFS2 node");
            int type=fields.getShort(at+2)&65535;
            if (type==0xe001 && len>=40) {
                int size=image[at+28]&255;
                if (size>len-40) throw new IOException("Invalid JFFS2 name");
                String name=new String(image,at+40,size,StandardCharsets.UTF_8);
                ru.playsoftware.j2meloader.catalog.DidjPackage.leaf(name);
                Map<String,Integer> children=directories.computeIfAbsent(word(at+12), k->new HashMap<>());
                Integer old=children.get(name);
                if (old==null || word(old+16)<word(at+16)) children.put(name,at);
            } else if (type==0xe002 && len>=68) {
                files.computeIfAbsent(word(at+12), k->new ArrayList<>()).add(at);
            }
            at+=(len+3)&~3;
        }
    }
    private void write(int inode, Path path, Set<Integer> parents) throws IOException {
        List<Integer> parts=files.get(inode);
        if (parts==null && inode!=1) throw new IOException("Missing JFFS2 inode");
        if (parts!=null) parts.sort(Comparator.comparingInt(at->word(at+16)));
        int latest=parts==null ? 0 : parts.get(parts.size()-1);
        int type=inode==1 ? 0040000 : word(latest+20)&0170000;
        if (type==0040000) {
            if (!parents.add(inode) || parents.size()>64) throw new IOException("Invalid JFFS2 directory");
            Files.createDirectories(path);
            for (Map.Entry<String,Integer> e:directories.getOrDefault(inode,Collections.emptyMap()).entrySet()) {
                int child=word(e.getValue()+20);
                if (child!=0) write(child,path.resolve(e.getKey()),parents);
            }
            parents.remove(inode);
        } else if (type==0100000 || type==0120000) {
            // The guest loader resolves link target text inside the firmware. No host symlinks.
            try (RandomAccessFile out=new RandomAccessFile(path.toFile(),"rw")) {
                for (int at:parts) {
                    int size=word(at+28), offset=word(at+44), packed=word(at+48), raw=word(at+52);
                    if (size<0 || size>64*1024*1024 || offset<0 || raw<0 || raw>size-offset ||
                            packed<0 || packed>word(at+4)-68) throw new IOException("Invalid Didj rootfs fragment");
                    out.setLength(size);
                    out.seek(offset);
                    int method=image[at+56]&255;
                    if (method==1) { out.write(new byte[raw]); continue; }
                    if (method!=0 && method!=6) throw new IOException("Unsupported JFFS2 compression " + method);
                    InputStream in=new ByteArrayInputStream(image,at+68,packed);
                    try (DataInputStream data=new DataInputStream(method==6 ? new InflaterInputStream(in) : in)) {
                        byte[] buffer=new byte[Math.min(raw,8192)];
                        for (int left=raw;left>0;) {
                            int n=Math.min(left,buffer.length);
                            data.readFully(buffer,0,n); out.write(buffer,0,n); left-=n;
                        }
                    }
                }
            }
        }
    }
}
