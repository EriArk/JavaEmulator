/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

import android.graphics.Bitmap;
import java.io.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.applist.GameArtwork;

final class PlaydateLabel {
    private static int word(DataInputStream in) throws IOException { return Short.reverseBytes(in.readShort()) & 65535; }
    static void write(ZipFile zip,String name,File target) {
        ZipEntry entry=zip.getEntry(name);
        if (entry==null) return;
        try (DataInputStream raw=new DataInputStream(zip.getInputStream(entry))) {
            byte[] magic=new byte[12]; raw.readFully(magic);
            if (!java.util.Arrays.equals(magic,"Playdate IMG".getBytes(java.nio.charset.StandardCharsets.US_ASCII))) return;
            boolean compressed=Integer.reverseBytes(raw.readInt())<0;
            if (compressed) { byte[] sizes=new byte[16]; raw.readFully(sizes); }
            try (DataInputStream data=compressed ? new DataInputStream(new InflaterInputStream(raw)) : raw) {
                int w=word(data),h=word(data),stride=word(data),left=word(data),right=word(data);
                int top=word(data),bottom=word(data),flags=word(data);
                int width=left+w+right,height=top+h+bottom;
                if (w==0 || h==0 || width>2048 || height>2048 || stride<(w+7)/8 || stride>512) return;
                byte[] bits=new byte[stride*h]; data.readFully(bits);
                byte[] mask=null;
                if ((flags&3)!=0) { mask=new byte[bits.length]; data.readFully(mask); }
                int[] pixels=new int[width*height];
                for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
                    int idx=y*stride+x/8,bit=128>>(x%8);
                    if (mask==null || (mask[idx]&bit)!=0)
                        pixels[(y+top)*width+left+x]=(bits[idx]&bit)==0 ? 0xff171819 : 0xfff5f4ec;
                }
                Bitmap bmp=Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888);
                try { GameArtwork.writeBitmap(target,bmp); } finally { bmp.recycle(); }
            }
        } catch (IOException ignored) { /* Gameplay capture remains available for packages without a usable launcher image. */ }
    }
}
