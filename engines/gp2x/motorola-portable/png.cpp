// SPDX-License-Identifier: GPL-3.0-only
#include "handset.h"
#define STBI_ONLY_PNG
#define STBI_ONLY_BMP
#define STBI_NO_STDIO
#define STBI_NO_HDR
#define STBI_NO_LINEAR
#include "stb_image.h"

namespace gph {
// The MAGX SDL image loader reads libpng 1.2's channel count directly.
// Expand the source to RGB(A) with the pinned decoder and report that
// format consistently for both the public query and the struct field.
static constexpr U Png=0x31474e50, Reader=32;

bool pngCall(Guest &g,Name name,const U *a,U &out) {
    if (name=="png_create_read_struct") {
        out=g.alloc(Reader);
        if (out) g.write(out,Png);
        return true;
    }
    if (name=="png_destroy_read_struct") {
        if (g.valid(a[0],4)) {
            U reader=g.read(a[0]);
            if (g.valid(reader,Reader) && g.read(reader)==Png) {
                g.release(g.read(reader+8));
                g.release(reader);
            }
            g.write(a[0],0);
        }
        if (g.valid(a[1],4)) { g.release(g.read(a[1])); g.write(a[1],0); }
        return true;
    }
    U reader=a[0];
    if (!g.valid(reader,Reader) || g.read(reader)!=Png) return false;
    if (name=="png_create_info_struct") out=g.alloc(64);
    else if (name=="png_set_read_fn") g.write(reader+4,a[1]);
    else if (name=="png_get_io_ptr") out=g.read(reader+4);
    else if (name=="png_read_info") {
        auto bytes=g.resource(g.read(reader+4));
        int w,h,n;
        if (bytes.size()<33 || std::memcmp(bytes.data(),"\211PNG\r\n\032\n",8) ||
                !stbi_info_from_memory(bytes.data(),int(bytes.size()),&w,&h,&n) ||
                w<1 || h<1 || w>2048 || h>2048) {
            g.fail("Invalid Motorola PNG data");
            return true;
        }
        int channels=n==2 || n==4 ? 4 : 3;
        int width=w, height=h;
        std::unique_ptr<stbi_uc,decltype(&stbi_image_free)> pixels(stbi_load_from_memory(
            bytes.data(),int(bytes.size()),&w,&h,&n,channels),stbi_image_free);
        if (!pixels || w!=width || h!=height) { g.fail("Could not decode Motorola PNG"); return true; }
        U count=w*h*channels;
        U dest=g.alloc(count);
        if (!dest) { g.fail("No room for decoded Motorola PNG"); return true; }
        std::memcpy(g.at(dest),pixels.get(),count);
        g.write(reader+8,dest);
        g.write(reader+12,w);
        g.write(reader+16,h);
        g.write(reader+20,channels);
        g.write(a[1]+29,channels,1);
    } else if (name=="png_get_IHDR") {
        U values[]={g.read(reader+12),g.read(reader+16),8,g.read(reader+20)==4 ? 6u : 2u,0,0,0};
        for (U i=0;i<7;++i) if (a[i+2]) g.write(a[i+2],values[i]);
        out=1;
    } else if (name=="png_read_image") {
        U source=g.read(reader+8), w=g.read(reader+12), h=g.read(reader+16), channels=g.read(reader+20);
        if (!w || !h || w>2048 || h>2048 || (channels!=3 && channels!=4) ||
                !g.valid(source,w*h*channels) || !g.valid(a[1],h*4)) {
            g.fail("Invalid guest PNG buffer");
            return true;
        }
        for (U y=0;y<h;++y) {
            U row=g.read(a[1]+y*4);
            if (!g.valid(row,w*channels)) { g.fail("Invalid guest PNG row"); break; }
            std::memmove(g.at(row),g.at(source+w*y*channels),w*channels);
        }
    } else if (name=="_setjmp" || name=="png_set_strip_16" || name=="png_set_packing" ||
               name=="png_get_valid" || name=="png_read_update_info" || name=="png_read_end" ||
               name=="png_set_expand" || name=="png_set_gray_to_rgb") out=0;
    else return false;
    return true;
}
}
