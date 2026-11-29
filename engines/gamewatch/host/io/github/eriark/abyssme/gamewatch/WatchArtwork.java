/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamewatch;

import android.graphics.Bitmap;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

final class WatchArtwork {
    // MGW uses a V7 tar directory with blank checksums. Its two cabinet image variants
    // are RGB565 RLE. Prefer the open view on folding handhelds.
    static void inspect(File file,File dir) throws IOException {
        boolean main=false;
        byte[] art=null,header=new byte[512];
        int priority=0;
        try (BufferedInputStream raw=new BufferedInputStream(new FileInputStream(file))) {
            raw.mark(4);
            boolean packed=raw.read()=='B' && raw.read()=='Z' && raw.read()=='h';
            raw.reset();
            try (DataInputStream in=new DataInputStream(packed ? new BZip2CompressorInputStream(raw) : raw)) {
                long total=0;
                while (true) {
                    in.readFully(header);
                    if (header[0]==0) break;
                    String name=field(header,0,100);
                    int size;
                    try { size=Integer.parseInt(field(header,124,12).trim(),8); }
                    catch (NumberFormatException invalid) { throw new IOException("Invalid MGW directory",invalid); }
                    total+=(long)size+512;
                    if (size<0 || total>128L*1024*1024) throw new IOException("Invalid MGW entry size");
                    if (name.equals("main.bs") && size>0) main=true;
                    int score=name.equals("im_background_open.rle") ? 3 : name.equals("im_background.rle") ? 2 :
                            name.equals("im_background_closed.rle") ? 1 : 0;
                    if (score>priority && size<=16*1024*1024) {
                        art=new byte[size]; in.readFully(art); priority=score;
                    } else skip(in,size);
                    skip(in,(512-size%512)%512);
                }
            }
        }
        if (!main) throw new IOException("Missing simulator program (main.bs).");
        if (art!=null) {
            Bitmap cover=decode(art);
            if (cover!=null) try (OutputStream out=Files.newOutputStream(new File(dir,"cover.png").toPath())) {
                cover.compress(Bitmap.CompressFormat.PNG,100,out);
            }
        }
    }
    private static String field(byte[] b,int offset,int limit) {
        int end=offset; while (end<offset+limit && b[end]!=0) end++;
        return new String(b,offset,end-offset,StandardCharsets.US_ASCII);
    }
    private static void skip(DataInputStream in,int size) throws IOException {
        while (size>0) { int n=in.skipBytes(size); if(n==0) { in.readByte(); n=1; } size-=n; }
    }
    private static Bitmap decode(byte[] bytes) {
        if (bytes.length<12) return null;
        ByteBuffer b=ByteBuffer.wrap(bytes);
        int w=b.getShort()&65535,h=b.getShort()&65535;
        if (w==0 || h==0 || (long)w*h>4_000_000 || bytes.length<8+4*h) return null;
        int step=Math.max(1,(Math.max(w,h)+383)/384);
        int tw=(w+step-1)/step,th=(h+step-1)/step;
        int[] pixels=new int[tw*th];
        try {
            for(int y=0;y<h;y+=step) {
                int row=8+4*h+b.getInt(8+4*y);
                b.position(row);
                b.position(row+2*(b.getShort()&65535));
                int runs=b.getShort()&65535,x=0;
                for(int r=0;r<runs;r++) {
                    int word=b.getShort()&65535,mode=word>>>13,n=word&8191;
                    if (mode>4 || n>w-x) return null;
                    for(int i=0;i<n;i++,x++) {
                        if (mode==0) continue;
                        int c=b.getShort()&65535;
                        if(x%step==0) pixels[(y/step)*tw+x/step]=(mode*255/4<<24) |
                                ((c>>11)*255/31<<16) | (((c>>5)&63)*255/63<<8) | (c&31)*255/31;
                    }
                }
                if(x!=w) return null;
            }
            return Bitmap.createBitmap(pixels,tw,th,Bitmap.Config.ARGB_8888);
        } catch(IllegalArgumentException | BufferUnderflowException | IndexOutOfBoundsException invalid) {
            return null;
        }
    }
}
