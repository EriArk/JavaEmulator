// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

final class BrewManifest {
    final Path path;
    private final ByteBuffer data;
    BrewManifest(Path path) throws IOException {
        this.path=path;
        data = ByteBuffer.wrap(Files.size(path) <= 1024*1024 ? Files.readAllBytes(path) : new byte[0])
                .order(ByteOrder.LITTLE_ENDIAN);
    }
    private int word(int offset) { return data.getShort(offset) & 65535; }
    private byte[] resource(int type, int id) {
        if (data.limit()<32 || word(0)!=17) return null;
        int groups=data.getInt(8), bytes=data.getInt(12), offsets=data.getInt(16), count=data.getInt(20);
        if (groups<0 || bytes<0 || bytes%8!=0 || (long)groups+bytes>data.limit() ||
                offsets<0 || count<0 || offsets+(count+1L)*4>data.limit()) return null;
        for (int at=groups; at<groups+bytes; at+=8) {
            int first=word(at+2), index=word(at+6)+id-first;
            if (word(at)!=type || id<first || id>first+word(at+4) || index>=count) continue;
            int start=data.getInt(offsets+index*4), end=data.getInt(offsets+(index+1)*4);
            if (start<0 || end<start || end>data.limit()) return null;
            return Arrays.copyOfRange(data.array(),start,end);
        }
        return null;
    }
    private int titleId() {
        byte[] record=resource(0x5000,2);
        if (record==null || record.length<12) return -1;
        return ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN).getInt(8) & 65535;
    }
    boolean applet() { return titleId()>=0; }
    String title(String fallback) {
        byte[] text=resource(1,titleId());
        if (text==null || text.length<2) return fallback;
        String name=text[0]==(byte)255 && text[1]==(byte)254
                ? new String(text,2,text.length-2, StandardCharsets.UTF_16LE)
                : new String(text,StandardCharsets.UTF_8);
        name=name.replace("\u0000","").trim();
        return name.isEmpty()?fallback:name;
    }
    void icon(File directory) throws IOException {
        byte[] img=resource(6,titleId()+1);
        if (img==null || img.length<3) return;
        int start=(img[0]&255)|(img[1]&255)<<8;
        if (start>=img.length) return;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(img,start,img.length-start,options);
        if(options.outWidth<=0 || options.outHeight<=0 || options.outWidth>1024 || options.outHeight>1024) return;
        Bitmap bitmap=BitmapFactory.decodeByteArray(img,start,img.length-start);
        if (bitmap==null) return;
        try (OutputStream out=new FileOutputStream(new File(directory,"icon.png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
        } finally { bitmap.recycle(); }
    }
}
