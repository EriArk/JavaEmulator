/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.graphics.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.tukaani.xz.LZMAInputStream;

/** Source projects and the image cartridge format used by the Arcade editor. */
public final class MakeCodeProject {
    private static final int LIMIT = 24 * 1024 * 1024;
    private static final int MAGIC = 1496611453, HEADER = 36;
    private MakeCodeProject() {}
    private static byte[] read(InputStream stream, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n=stream.read(buf)) != -1;) {
            if (n > limit-out.size()) throw new IOException("Arcade project exceeds the import size limit");
            out.write(buf,0,n);
        }
        return out.toByteArray();
    }
    private static JSONObject json(String text) throws IOException {
        try { return new JSONObject(text); } catch (JSONException e) { throw new IOException("Invalid MakeCode project JSON",e); }
    }
    private static boolean arcade(JSONObject config) {
        JSONArray targets = config.optJSONArray("supportedTargets");
        if (targets != null && targets.length() > 0) {
            for(int i=0;i<targets.length();i++) if ("arcade".equals(targets.optString(i))) return true;
            return false;
        }
        JSONObject versions=config.optJSONObject("targetVersions"), deps=config.optJSONObject("dependencies");
        return versions!=null && "arcade".equals(versions.optString("targetId")) || deps!=null && deps.has("device");
    }
    public static ZipEntry manifest(ZipFile zip) throws IOException {
        ZipEntry found = null;
        for (Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();) {
            ZipEntry e=it.nextElement();
            String n=e.getName();
            if (!(n.equals("pxt.json") || n.endsWith("/pxt.json")) || ("/"+n).contains("/pxt_modules/") || e.getSize()>1024*1024) continue;
            try (InputStream in=zip.getInputStream(e)) {
                if (!arcade(json(new String(read(in,1024*1024),StandardCharsets.UTF_8)))) continue;
            } catch (IOException invalid) { continue; }
            if (found!=null) throw new IOException("Select one Arcade project from this collection");
            found=e;
        }
        return found;
    }
    public static JSONObject zipFiles(ZipFile zip) throws IOException, JSONException {
        ZipEntry entry=manifest(zip);
        if(entry==null) throw new IOException("Missing Arcade pxt.json");
        String prefix=entry.getName().substring(0,entry.getName().length()-8);
        JSONObject files=new JSONObject(), config;
        try(InputStream in=zip.getInputStream(entry)){
            String text=new String(read(in,1024*1024),StandardCharsets.UTF_8);
            files.put("pxt.json",text); config=json(text);
        }
        Set<String> wanted=new HashSet<>();
        JSONArray names=config.optJSONArray("files");
        if(names!=null) for(int i=0;i<names.length();i++) wanted.add(names.getString(i));
        int remaining=LIMIT;
        for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();) {
            ZipEntry e=it.nextElement();
            if(e.isDirectory() || !e.getName().startsWith(prefix)) continue;
            String path=e.getName().substring(prefix.length());
            if(!wanted.contains(path) && !path.startsWith("pxt_modules/")) continue;
            try(InputStream in=zip.getInputStream(e)) {
                byte[] bytes=read(in,remaining); remaining-=bytes.length;
                files.put(path,new String(bytes,StandardCharsets.UTF_8));
            }
        }
        return files;
    }
    public static JSONObject export(InputStream in) throws IOException {
        BufferedInputStream input=new BufferedInputStream(in);input.mark(1);int first=input.read();input.reset();
        try(InputStream text=first=='{' ? input : new LZMAInputStream(input,64*1024)) {
            JSONObject obj=json(new String(read(text,LIMIT),StandardCharsets.UTF_8));
            Object source=obj.opt("source");
            return source instanceof JSONObject ? (JSONObject)source : source instanceof String ? json((String)source) : obj;
        }
    }
    public static JSONObject config(JSONObject files) throws IOException {
        JSONObject config=json(files.optString("pxt.json"));
        if(!arcade(config) || !files.has("main.ts") && !files.has("main.py")) throw new IOException("Expected an Arcade source project with main.ts or main.py");
        return config;
    }
    // PXT stores low bits of each RGB component, skipping alpha, with a separately aligned header.
    private static int decode(int[] pixels,int start,int bits,byte[] dst,int offset,int length) throws IOException {
        int value=0,count=0,mask=(1<<bits)-1;
        for(int i=offset;i<offset+length;i++) {
            while(count<8) {
                if(start/3>=pixels.length)throw new IOException("Truncated Arcade image cartridge");
                int channel=pixels[start/3] >> (16-8*(start%3));
                value|=(channel&mask)<<count;count+=bits;start++;
            }
            dst[i]=(byte)value;value>>>=8;count-=8;
        }
        return start;
    }
    private static int bits(int pixel) { return (pixel>>16&1) | (pixel>>8&1)<<1 | (pixel&1)<<2; }
    private static ByteBuffer header(int[] pixels) throws IOException {
        int bits=bits(pixels[0]);
        if(bits<1 || bits>5)throw new IOException("Not an Arcade image cartridge");
        byte[] h=new byte[HEADER];decode(pixels,3,bits,h,0,h.length);
        ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        if(b.getInt()!=MAGIC) throw new IOException("Missing Arcade image cartridge header");
        return b;
    }
    public static boolean cartridge(InputStream in) {
        if(in==null)return false;
        try {
            BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(in,false);
            if(decoder==null)return false;
            try {
                int w=Math.min(decoder.getWidth(),100), h=Math.min(decoder.getHeight(),(100+w-1)/w);
                Bitmap b=decoder.decodeRegion(new Rect(0,0,w,h),null);
                if(b==null)return false;
                try { int[] p=new int[w*h];b.getPixels(p,0,w,0,0,w,h);header(p);return true; }
                finally { b.recycle(); }
            } finally {decoder.recycle();}
        } catch(IOException | RuntimeException invalid){return false;}
    }
    public static JSONObject image(File file,File art) throws IOException {
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.toString(),o);
        if(o.outWidth<=0 || o.outHeight<=0 || (long)o.outWidth*o.outHeight>8*1024*1024) throw new IOException("Invalid Arcade cartridge dimensions");
        Bitmap b=BitmapFactory.decodeFile(file.toString());
        if(b==null)throw new IOException("Cannot read Arcade cartridge");
        try {
            int w=b.getWidth(),h=b.getHeight();int[] p=new int[w*h];b.getPixels(p,0,w,0,0,w,h);
            ByteBuffer head=header(p);int length=head.getInt(),extra=head.getInt(),bits=bits(p[0]);
            if(length<=0 || length>LIMIT || extra<0 || extra>=h)throw new IOException("Invalid Arcade cartridge length");
            byte[] bytes=new byte[length];
            int first=extra==0 ? length : (int)(((long)(w*(h-extra)-1)*3*bits)/8)-HEADER;
            if(first<0 || first>length)throw new IOException("Invalid Arcade image data rows");
            decode(p,3+(HEADER*8+bits-1)/bits,bits,bytes,0,first);
            if(extra>0)decode(p,w*(h-extra)*3,8,bytes,first,length-first);
            JSONObject files=export(new ByteArrayInputStream(bytes));config(files);
            Bitmap cover=Bitmap.createBitmap(b,0,0,w,h-extra);
            try(OutputStream out=new FileOutputStream(art)){cover.compress(Bitmap.CompressFormat.PNG,100,out);}
            finally{if(cover!=b)cover.recycle();}
            return files;
        }finally{b.recycle();}
    }
}
