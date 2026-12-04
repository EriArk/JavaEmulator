// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.flash;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.anarres.lzo.LzoDecompressor1x_safe;
import org.anarres.lzo.lzo_uintp;

/** Reads the committed simple-key UBIFS index in Explorer factory UBI images. */
final class ExplorerFirmware {
    private static final int MAGIC = 0x06101831;
    private static final long LIMIT = 192L << 20;
    private final ByteBuffer image;
    private final Map<Integer,Integer> lebs = new HashMap<>();
    private final Map<Integer,Map<String,Entry>> children = new HashMap<>();
    private final Map<Integer,Integer> sizes = new HashMap<>();
    private final Map<Long,Integer> data = new HashMap<>();
    private final Set<Integer> visited = new HashSet<>();
    private final Set<Integer> directories = new HashSet<>();
    private int lebSize;
    private long written;
    private static final class Entry {
        final int ino, type;
        Entry(int ino, int type) { this.ino=ino; this.type=type; }
    }
    private static IOException invalid() { return new IOException("Invalid or unsupported Explorer factory filesystem"); }
    private ExplorerFirmware(ByteBuffer buffer) throws IOException {
        image=buffer.order(ByteOrder.BIG_ENDIAN);
        int peb=65536;
        while (peb <= (2<<20) && (peb+64 > image.limit() || image.getInt(peb)!=0x55424923)) peb*=2;
        if (peb > (2<<20) || image.limit()%peb!=0) throw invalid();
        for (int off=0; off<image.limit(); off+=peb) {
            if (image.getInt(off)!=0x55424923) continue;
            int vid=image.getInt(off+16), start=image.getInt(off+20);
            if (vid<64 || vid>peb-64 || start<vid+64 || start>=peb) throw invalid();
            if (image.getInt(off+vid)!=0x55424921 || image.getInt(off+vid+8)!=0) continue;
            if (lebSize!=0 && lebSize!=peb-start) throw invalid();
            lebSize=peb-start;
            if (lebs.put(image.getInt(off+vid+12),off+start)!=null) throw invalid();
        }
        image.order(ByteOrder.LITTLE_ENDIAN);
        int sb=node(0,0,0);
        if (image.get(sb+20)!=6 || image.get(sb+27)!=0 || image.getInt(sb+36)!=lebSize) throw invalid();
        int master=node(1,0,0);
        if (image.get(master+20)!=7 || (image.getInt(master+40)&1)!=0) throw invalid();
        walk(node(image.getInt(master+48),image.getInt(master+52),image.getInt(master+56)),0);
    }
    private int node(int leb,int offset,int expected) throws IOException {
        Integer start=lebs.get(leb);
        if (start==null || offset<0 || offset>lebSize-24) throw invalid();
        int p=start+offset, size=image.getInt(p+16);
        if (image.getInt(p)!=MAGIC || size<24 || size>lebSize-offset || (expected!=0 && size!=expected)) throw invalid();
        CRC32 crc=new CRC32();
        ByteBuffer part=image.duplicate();
        part.position(p+8).limit(p+size);
        crc.update(part);
        if ((~(int)crc.getValue())!=image.getInt(p+4)) throw invalid();
        return p;
    }
    private void walk(int p,int depth) throws IOException {
        if (depth>16 || !visited.add(p) || visited.size()>250000) throw invalid();
        int size=image.getInt(p+16), type=image.get(p+20)&255;
        if (type==9) {
            if (size<28) throw invalid();
            int count=image.getShort(p+24)&65535;
            if (size!=28+20*count || count==0) throw invalid();
            for (int i=0; i<count; i++) {
                int branch=p+28+20*i;
                walk(node(image.getInt(branch),image.getInt(branch+4),image.getInt(branch+8)),depth+1);
            }
            return;
        }
        if (size<48) throw invalid();
        int ino=image.getInt(p+24);
        if (type==0) {
            if (size<56) throw invalid();
            long len=image.getLong(p+48);
            if (len<0 || len>Integer.MAX_VALUE) throw invalid();
            sizes.put(ino,(int)len);
        } else if (type==1) {
            data.put(blockKey(ino,image.getInt(p+28)&0x1fffffff),p);
        } else if (type==2) {
            if (size<56) throw invalid();
            int len=image.getShort(p+50)&65535;
            if (len<1 || len>255 || len>size-56) throw invalid();
            byte[] bytes=bytes(p+56,len);
            String name=new String(bytes,StandardCharsets.UTF_8);
            if (name.contains("/") || name.contains("\\") || name.indexOf(0)>=0 || name.equals(".") || name.equals("..")) throw invalid();
            children.computeIfAbsent(ino,k->new TreeMap<>()).put(name,new Entry(image.getInt(p+40),image.get(p+49)&255));
        }
    }
    private static long blockKey(int ino,int index) { return ((long)ino<<32)|(index&0xffffffffL); }
    private byte[] bytes(int p,int len) {
        byte[] b=new byte[len]; ByteBuffer copy=image.duplicate(); copy.position(p); copy.get(b); return b;
    }
    private void file(int ino,ZipOutputStream zip) throws IOException {
        Integer size=sizes.get(ino);
        if (size==null || (written+=size)>LIMIT) throw invalid();
        for (int pos=0; pos<size; pos+=4096) {
            int count=Math.min(4096,size-pos);
            Integer p=data.get(blockKey(ino,pos/4096));
            byte[] out=new byte[count];
            if (p!=null) {
                int actual=image.getInt(p+40), comp=image.getShort(p+44)&65535;
                if (actual<1 || actual>count) throw invalid();
                byte[] packed=bytes(p+48,image.getInt(p+16)-48);
                if (comp==0 && packed.length==actual) System.arraycopy(packed,0,out,0,actual);
                else if (comp==1) {
                    lzo_uintp n=new lzo_uintp(actual);
                    if (LzoDecompressor1x_safe.decompress(packed,0,packed.length,out,0,n,null)!=0 || n.value!=actual) throw invalid();
                } else if (comp==2) {
                    try (DataInputStream in=new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(packed)))) {
                        in.readFully(out,0,actual);
                        if (in.read()!=-1) throw invalid();
                    }
                } else throw invalid();
            }
            zip.write(out);
        }
    }
    private int directory(int parent,String name) throws IOException {
        Entry entry=children.getOrDefault(parent,Collections.emptyMap()).get(name);
        if (entry==null || entry.type!=1) throw invalid();
        return entry.ino;
    }
    private void resources(int dir,String prefix,ZipOutputStream zip,int depth) throws IOException {
        if (depth>32 || !directories.add(dir)) throw invalid();
        for (Map.Entry<String,Entry> row:children.getOrDefault(dir,Collections.emptyMap()).entrySet()) {
            String path=prefix+row.getKey();
            Entry e=row.getValue();
            if (e.type==1) resources(e.ino,path+"/",zip,depth+1);
            else if (e.type==0 && path.toLowerCase(Locale.ROOT).matches(".*\\.(swf|mp3|wav|xml|json|png|gif|jpe?g|ttf|txt|inf|csv|dat)$")) {
                zip.putNextEntry(new ZipEntry(path)); file(e.ino,zip); zip.closeEntry();
            }
        }
    }
    static void convert(ZipFile firmware, ZipEntry ubi, Path output) throws IOException {
        if (ubi.getSize()<65536 || ubi.getSize()>LIMIT) throw invalid();
        Path tmp=Files.createTempFile(output.getParent(),".root-",".ubi");
        try {
            try (InputStream in=firmware.getInputStream(ubi); OutputStream out=Files.newOutputStream(tmp)) {
                byte[] buf=new byte[65536]; long count=0;
                for (int n;(n=in.read(buf))!=-1;) {
                    if ((count+=n)>ubi.getSize()) throw invalid();
                    out.write(buf,0,n);
                }
                if (count!=ubi.getSize()) throw invalid();
            }
            try (FileChannel channel=FileChannel.open(tmp); ZipOutputStream zip=new ZipOutputStream(Files.newOutputStream(output))) {
                ExplorerFirmware fs=new ExplorerFirmware(channel.map(FileChannel.MapMode.READ_ONLY,0,channel.size()));
                fs.resources(fs.directory(fs.directory(1,"LF"),"Base"),"LF/Base/",zip,0);
                if (fs.written==0) throw invalid();
            }
        } finally { Files.deleteIfExists(tmp); }
    }
}
