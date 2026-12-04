// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.flash;

import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.InflaterInputStream;

/** Explorer uses a linker sprite to expose sibling exports for AVM1 attachMovie. */
final class ExplorerSymbols {
    interface Resources { InputStream open(String path) throws IOException; }
    private static final int LIMIT=32<<20;
    private final byte[] movie;
    private final int start;
    private ExplorerSymbols(InputStream in) throws IOException {
        DataInputStream header=new DataInputStream(in);
        int encoding=header.readUnsignedByte();
        if ((encoding!='F' && encoding!='C') || header.readUnsignedShort()!=0x5753) throw new IOException("Invalid SWF");
        int version=header.readUnsignedByte(), length=Integer.reverseBytes(header.readInt());
        if (length<15 || length>LIMIT) throw new IOException("Invalid SWF length");
        movie=new byte[length];
        movie[0]='F'; movie[1]='W'; movie[2]='S'; movie[3]=(byte)version;
        new DataInputStream(encoding=='C'?new InflaterInputStream(header):header).readFully(movie,8,length-8);
        start=8+(5+4*((movie[8]&255)>>>3)+7)/8+4;
        if (start>length) throw new IOException("Invalid SWF rectangle");
    }
    private int u16(int p) { return (movie[p]&255)|((movie[p+1]&255)<<8); }
    private interface Visitor { void tag(int offset,int type,int data,int end) throws IOException; }
    private void visit(Visitor visitor) throws IOException {
        for (int p=start; p+2<=movie.length;) {
            int tag=u16(p), at=p+2, len=tag&63;
            if (len==63) {
                if (at+4>movie.length) throw new IOException("Incomplete SWF tag");
                len=u16(at)|(u16(at+2)<<16); at+=4;
            }
            if (len<0 || len>movie.length-at) throw new IOException("Invalid SWF tag");
            visitor.tag(p,tag>>>6,at,at+len); p=at+len;
            if ((tag>>>6)==0) break;
        }
    }
    private int nul(int p,int end) throws IOException {
        while (p<end && movie[p]!=0) p++;
        if (p==end) throw new IOException("Invalid SWF symbol name");
        return p;
    }
    private Map<String,Integer> symbols(int at,int end) throws IOException {
        Map<String,Integer> result=new LinkedHashMap<>();
        if (end-at<2) throw new IOException("Incomplete SWF symbol table");
        int count=u16(at); at+=2;
        for (int i=0;i<count;i++) {
            if (end-at<3) throw new IOException("Incomplete SWF symbol");
            int id=u16(at); at+=2;
            int next=nul(at,end);
            result.put(new String(movie,at,next-at,StandardCharsets.UTF_8),id);
            at=next+1;
        }
        return result;
    }
    private static void le(ByteArrayOutputStream out,int value,int bytes) {
        for (int i=0;i<bytes;i++) out.write(value>>>(8*i));
    }
    private ByteArrayInputStream link(String path,Resources resources) throws IOException {
        Set<Integer> used=new HashSet<>();
        Set<String> names=new HashSet<>();
        visit((off,type,at,end)->{
            // Character definitions start with their ID. Reserving the first word of other tags is harmless.
            if (end-at>=2) used.add(u16(at));
            if (type==56 || type==76) names.addAll(symbols(at,end).keySet());
            if (type==57 || type==71) {
                Map<String,Integer> imports=symbols(nul(at,end)+1+(type==71?2:0),end);
                used.addAll(imports.values()); names.addAll(imports.keySet());
            }
        });
        ByteArrayOutputStream out=new ByteArrayOutputStream(movie.length);
        out.write(movie,0,start);
        int[] id={65535};
        visit((off,type,at,end)->{
            if (type==57 || type==71) {
                int after=nul(at,end)+1, table=after+(type==71?2:0);
                String url=new String(movie,at,after-at-1,StandardCharsets.UTF_8);
                URI resolved;
                try { resolved=URI.create(path).resolve(url).normalize(); }
                catch (IllegalArgumentException e) { resolved=null; }
                if (resolved!=null && resolved.getAuthority()==null && resolved.getScheme()==null &&
                        resolved.getPath().startsWith("/LF/Base/")) {
                    Set<String> exports=new LinkedHashSet<>();
                    try (InputStream input=resources.open(resolved.getPath())) {
                        ExplorerSymbols lib=new ExplorerSymbols(input);
                        lib.visit((pos,t,a,b)->{ if (t==56) exports.addAll(lib.symbols(a,b).keySet()); });
                    } catch (FileNotFoundException ignored) { /* The player reports missing optional resource packs. */ }
                    exports.removeAll(names);
                    if (!exports.isEmpty()) {
                        ByteArrayOutputStream extra=new ByteArrayOutputStream();
                        for (String name:exports) {
                            while (id[0]>0 && used.contains(id[0])) id[0]--;
                            if (id[0]==0) throw new IOException("Explorer movie has no free character IDs");
                            le(extra,id[0]--,2);
                            extra.write(name.getBytes(StandardCharsets.UTF_8)); extra.write(0);
                        }
                        le(out,(type<<6)|63,2); le(out,end-at+extra.size(),4);
                        out.write(movie,at,table-at); le(out,u16(table)+exports.size(),2);
                        out.write(movie,table+2,end-table-2); extra.writeTo(out); names.addAll(exports);
                        return;
                    }
                }
            }
            out.write(movie,off,end-off);
        });
        byte[] result=out.toByteArray();
        for (int i=0;i<4;i++) result[4+i]=(byte)(result.length>>>(8*i));
        return new ByteArrayInputStream(result);
    }
    // AVM1 looks up a child clip's attachments in the dictionary that defined the clip.
    // Explorer firmware splits its vector animations and their attachable parts across libraries.
    static InputStream animation(InputStream original, Collection<String> libraries, Resources resources) throws IOException {
        ExplorerSymbols anim;
        try (InputStream owned=original) { anim=new ExplorerSymbols(owned); }
        int[] highest={0};
        anim.visit((off,t,a,b)->{
            if ((t==2 || t==22 || t==32 || t==83 || t==39) && b-a>=2) highest[0]=Math.max(highest[0],anim.u16(a));
        });
        ByteArrayOutputStream defs=new ByteArrayOutputStream();
        for (String path:libraries) {
            ExplorerSymbols parts;
            try (InputStream in=resources.open(path)) { parts=new ExplorerSymbols(in); }
            int base=highest[0];
            parts.visit((off,t,a,b)->{
                if (t==0 || t==1 || t==9 || t==69 || t==77) return;
                if (t==56) {
                    int pos=a+2;
                    for (int n=parts.u16(a);n>0;n--) {
                        parts.translate(pos,b,base);
                        pos=parts.nul(pos+2,b)+1;
                    }
                } else if (t==2 || t==22 || t==32 || t==83 || t==39) {
                    highest[0]=Math.max(highest[0],parts.translate(a,b,base));
                    if (t==39) parts.translateTimeline(a+4,b,base);
                } else throw new IOException("Unsupported Explorer parts library");
                defs.write(parts.movie,off,b-off);
            });
        }
        ByteArrayOutputStream joined=new ByteArrayOutputStream(anim.movie.length+defs.size());
        joined.write(anim.movie,0,anim.start);
        boolean[] added={false};
        anim.visit((off,t,a,b)->{
            if (!added[0] && t!=9 && t!=69 && t!=77) { defs.writeTo(joined); added[0]=true; }
            joined.write(anim.movie,off,b-off);
        });
        byte[] result=joined.toByteArray();
        for (int i=0;i<4;i++) result[4+i]=(byte)(result.length>>>(i*8));
        return new ByteArrayInputStream(result);
    }
    private int translate(int p,int end,int base) throws IOException {
        if (p+2>end) throw new IOException("Incomplete Explorer character reference");
        int id=base+u16(p);
        if (id>65535) throw new IOException("Explorer character table exceeds SWF limits");
        movie[p]=(byte)id; movie[p+1]=(byte)(id>>>8);
        return id;
    }
    private void translateTimeline(int p,int end,int base) throws IOException {
        while (p+2<=end) {
            int tag=u16(p), t=tag>>>6, len=tag&63;
            p+=2;
            if (len==63) {
                if (p+4>end) throw new IOException("Incomplete Explorer sprite tag");
                len=u16(p)|(u16(p+2)<<16); p+=4;
            }
            if (len<0 || len>end-p) throw new IOException("Invalid Explorer sprite tag");
            if (t==26 && len>=3) {
                if ((movie[p]&2)!=0) translate(p+3,p+len,base);
            } else if (t!=0 && t!=1 && t!=28 && t!=43) throw new IOException("Unsupported Explorer sprite control");
            p+=len;
        }
    }
    static InputStream open(InputStream in,String path,Resources resources) throws IOException {
        try (InputStream owned=in) { return new ExplorerSymbols(owned).link(path,resources); }
    }
}
