// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Read-only FAT16 system partitions and FAT32 cartridges, including VFAT long names. */
public final class DidjFat {
    private final FileChannel file;
    private final int block, clusters, rootEntries, rootCluster;
    private final long data, fat, root;
    private final boolean wide;
    private final BitSet visited=new BitSet();

    public static void extract(File src, Path out) throws IOException {
        try (RandomAccessFile file=new RandomAccessFile(src,"r")) {
            DidjFat disk=new DidjFat(file.getChannel());
            Files.createDirectories(out);
            byte[] dir=disk.wide ? disk.directory(disk.rootCluster) : disk.read(disk.root,32*disk.rootEntries);
            disk.unpack(dir,out,0);
        }
    }
    public static boolean game(FileChannel channel) throws IOException {
        DidjFat disk;
        try { disk=new DidjFat(channel); } catch (IOException ex) { return false; }
        byte[] root=disk.wide ? disk.directory(disk.rootCluster) : disk.read(disk.root,32*disk.rootEntries);
        for (int i=0;i+32<=root.length && root[i]!=0;i+=32) {
            if ((root[i]&255)==229 || root[i]=='.' || (root[i+11]&0x18)!=0x10) continue;
            byte[] dir=disk.directory(disk.cluster(root,i));
            for (int j=0;j+32<=dir.length && dir[j]!=0;j+=32) {
                String name=new String(dir,j,11,StandardCharsets.US_ASCII);
                if (!"META    INF".equalsIgnoreCase(name)) continue;
                long size=u32(dir,j+28);
                if (size>65536) continue;
                ByteArrayOutputStream info=new ByteArrayOutputStream();
                disk.chain(disk.cluster(dir,j),size,info);
                if (DidjPackage.game(DidjPackage.metadata(new ByteArrayInputStream(info.toByteArray())))) return true;
            }
        }
        return false;
    }
    private int cluster(byte[] row,int offset) {
        return u16(row,offset+26)+(wide ? u16(row,offset+20)<<16 : 0);
    }
    private static int u16(byte[] b,int p) { return (b[p]&255)|((b[p+1]&255)<<8); }
    private static long u32(byte[] b,int p) { return u16(b,p)|((long)u16(b,p+2)<<16); }
    private byte[] read(long pos,int size) throws IOException {
        ByteBuffer buf=ByteBuffer.allocate(size);
        while (buf.hasRemaining()) {
            int n=file.read(buf,pos+buf.position());
            if (n<=0) throw new EOFException("Incomplete Didj partition");
        }
        return buf.array();
    }
    private DidjFat(FileChannel file) throws IOException {
        this.file=file;
        byte[] b=read(0,512);
        int sector=u16(b,11), per=b[13]&255, copies=b[16]&255;
        if (sector<512 || sector>4096 || Integer.bitCount(sector)!=1 || per<1 || Integer.bitCount(per)!=1 ||
                copies<1 || copies>4 || u16(b,510)!=0xaa55) throw new IOException("Choose a Didj FAT cartridge or system package");
        rootEntries=u16(b,17); wide=rootEntries==0;
        long fatSectors=wide ? u32(b,36) : u16(b,22);
        long sectors=u16(b,19)!=0 ? u16(b,19) : u32(b,32);
        fat=(long)u16(b,14)*sector;
        root=fat+copies*fatSectors*sector;
        data=root+((rootEntries*32+sector-1)/sector)*sector;
        block=per*sector;
        if (sectors*sector>file.size() || data>=sectors*sector || fatSectors==0) throw new IOException("Damaged Didj FAT geometry");
        long count=(sectors*sector-data)/block;
        if (count<1 || count>Integer.MAX_VALUE-2 || (count+2)*(wide?4:2)>fatSectors*sector) throw new IOException("Invalid Didj FAT table");
        clusters=(int)count; rootCluster=(int)u32(b,44);
    }
    private void chain(int first,long size,OutputStream out) throws IOException {
        long left=size;
        int c=first;
        while (left!=0) {
            if (c<2 || c>=clusters+2 || visited.get(c)) throw new IOException("Damaged Didj FAT chain");
            visited.set(c);
            int n=left<0 ? block : (int)Math.min(block,left);
            out.write(read(data+(long)(c-2)*block,n));
            if (left>0) left-=n;
            else if (out instanceof ByteArrayOutputStream && ((ByteArrayOutputStream)out).size()>8*1024*1024)
                throw new IOException("Oversized Didj directory");
            byte[] entry=read(fat+(long)c*(wide?4:2),wide?4:2);
            c=wide ? (int)(u32(entry,0)&0x0fffffff) : u16(entry,0);
            if (c>=(wide?0x0ffffff8:0xfff8)) {
                if (left>0) throw new IOException("Incomplete Didj file");
                return;
            }
        }
    }
    private byte[] directory(int first) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream(); chain(first,-1,out); return out.toByteArray();
    }
    private void unpack(byte[] dir,Path folder,int depth) throws IOException {
        if (depth>64) throw new IOException("Invalid Didj directories");
        String longName="";
        for (int i=0;i+32<=dir.length;i+=32) {
            if (dir[i]==0) break;
            if ((dir[i]&255)==229) { longName=""; continue; }
            int attr=dir[i+11]&255;
            if (attr==15) {
                if ((dir[i]&64)!=0) longName="";
                StringBuilder part=new StringBuilder();
                for (int j:new int[]{1,3,5,7,9,14,16,18,20,22,24,28,30}) {
                    char ch=(char)u16(dir,i+j); if (ch==0 || ch==0xffff) break; part.append(ch);
                }
                longName=part+longName;
                if (longName.length()>255) throw new IOException("Invalid VFAT name");
                continue;
            }
            String name=longName; longName="";
            if ((attr&8)!=0) continue;
            if (name.isEmpty()) {
                String stem=new String(dir,i,8,StandardCharsets.ISO_8859_1).trim();
                String ext=new String(dir,i+8,3,StandardCharsets.ISO_8859_1).trim();
                if ((dir[i+12]&8)!=0) stem=stem.toLowerCase(Locale.ROOT);
                if ((dir[i+12]&16)!=0) ext=ext.toLowerCase(Locale.ROOT);
                name=ext.isEmpty()?stem:stem+"."+ext;
            }
            if (name.equals(".") || name.equals("..")) continue;
            Path dst=folder.resolve(DidjPackage.leaf(name));
            int c=cluster(dir,i);
            if ((attr&16)!=0) { Files.createDirectory(dst); unpack(directory(c),dst,depth+1); }
            else try (OutputStream out=Files.newOutputStream(dst,StandardOpenOption.CREATE_NEW)) { chain(c,u32(dir,i+28),out); }
        }
    }
}
