/* SPDX-License-Identifier: GPL-3.0-only */
#include <stdatomic.h>
#include <stdint.h>
#include <stddef.h>
#include <stdbool.h>
static int width,height;
static short panel_input(unsigned port,unsigned device,unsigned index,unsigned id);
static void poll_panel(int buttons);
#define JNI_METHOD(n) Java_io_github_eriark_abyssme_gamewatch_WatchCore_##n
#define CORE_TAG "AbyssGameWatch"
#define W width
#define H height
enum { RATE=44100, MAX_SIDE=960 };
#define FRONTEND_PIXEL_CAPACITY (MAX_SIDE*MAX_SIDE)
#define FRONTEND_MEMORY_ROM
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_INPUT 1
#define FRONTEND_POLL poll_panel
#define frontend_input panel_input
#include "../../handheld/native/frontend.h"

extern void *retro_get_memory_data(unsigned);
extern size_t retro_get_memory_size(unsigned);
static unsigned char *last_save;
static size_t save_size;
static char slot[4096],temporary[4096];
static int left,top,draw_w,draw_h;
static atomic_int pen_x,pen_y;
static atomic_bool pen_down,pen_edge;
static int pointer_x,pointer_y;
static bool pointer_pressed;

static void render(const void *data,unsigned w,unsigned h,size_t pitch) {
    if (!data || !w || !h || pitch/2<w) return;
    if (width==0) {
        unsigned longest=w>h ? w:h;
        width=longest>MAX_SIDE ? (int)((uint64_t)w*MAX_SIDE/longest) : (int)w;
        height=longest>MAX_SIDE ? (int)((uint64_t)h*MAX_SIDE/longest) : (int)h;
        if (!width || !height) { width=height=0; return; }
    }
    // Zoom changes the source aspect. Keep the Android surface and touch coordinates aligned.
    int dw=width,dh=(int)((int64_t)width*h/w);
    if (dh>height) { dh=height; dw=(int)((int64_t)height*w/h); }
    if (!dw || !dh) return;
    pthread_mutex_lock(&frame_lock);
    if (dw!=draw_w || dh!=draw_h) {
        for (int i=0;i<width*height;i++) pixels[i]=0xff000000;
        draw_w=dw; draw_h=dh; left=(width-dw)/2; top=(height-dh)/2;
    }
    unsigned columns[MAX_SIDE];
    for(int x=0;x<dw;x++) columns[x]=(unsigned)((uint64_t)x*w/dw);
    for(int y=0;y<dh;y++) {
        const uint16_t *row=(const uint16_t*)((const char*)data+((uint64_t)y*h/dh)*pitch);
        uint32_t *dst=pixels+(top+y)*width+left;
        for(int x=0;x<dw;x++) {
            unsigned c=row[columns[x]];
            dst[x]=0xff000000u | ((c>>11)*255/31<<16) | (((c>>5)&63)*255/63<<8) | ((c&31)*255/31);
        }
    }
    fresh=true;
    pthread_mutex_unlock(&frame_lock);
}
static void poll_panel(int buttons_unused) {
    bool edge=atomic_exchange(&pen_edge,false);
    int x=atomic_load(&pen_x)-left, y=atomic_load(&pen_y)-top;
    pointer_pressed=(edge || atomic_load(&pen_down)) && x>=0 && y>=0 && x<draw_w && y<draw_h;
    if (pointer_pressed) {
        pointer_x=x*65534/(draw_w>1 ? draw_w-1 : 1)-32767;
        pointer_y=y*65534/(draw_h>1 ? draw_h-1 : 1)-32767;
    }
}
static short panel_input(unsigned port,unsigned device,unsigned index,unsigned id) {
    if(port==2 && device==6 && !index) {
        if(id==0) return pointer_x;
        if(id==1) return pointer_y;
        if(id==2) return pointer_pressed;
    }
    return port==0 && device==1 && !index && id<16 && (polled_buttons & (1<<id));
}
static bool load_image(const char *path) {
    if (snprintf(slot,sizeof(slot),"%s/registry.sav",save_dir)>=(int)sizeof(slot) ||
            snprintf(temporary,sizeof(temporary),"%s.tmp",slot)>=(int)sizeof(temporary)) return false;
    width=height=draw_w=draw_h=0;
    atomic_store(&pen_down,false); atomic_store(&pen_edge,false);
    retro_set_video_refresh(render);
    if (!load_rom(path)) return false;
    save_size=retro_get_memory_size(0);
    unsigned char *memory=retro_get_memory_data(0);
    last_save=calloc(1,save_size);
    if (!memory || !last_save || !save_size) { retro_unload_game(); return false; }
    FILE *file=fopen(slot,"rb");
    if (file) {
        // The pinned core exposes eight fixed type/key/value slots and a trailing count.
        if (fread(last_save,1,save_size,file)!=save_size || fgetc(file)!=EOF || last_save[save_size-1]>8)
            memset(last_save,0,save_size);
        // The core treats these fixed-width fields as NUL-terminated strings.
        if (save_size==777) for (unsigned i=0;i<8;i++) {
            last_save[8+(i+1)*32-1]=0;
            last_save[8+8*32+(i+1)*64-1]=0;
        }
        fclose(file);
    }
    memcpy(memory,last_save,save_size);
    retro_run(); // The simulator publishes its cabinet dimensions on its first tick.
    if (width && height) return true;
    retro_unload_game();
    return false;
}
static bool flush_image(void) {
    unsigned char *memory=retro_get_memory_data(0);
    if (!last_save || !memcmp(last_save,memory,save_size)) return true;
    FILE *file=fopen(temporary,"wb");
    if (!file) return false;
    bool ok=fwrite(memory,1,save_size,file)==save_size && !fflush(file) && !fsync(fileno(file));
    if (fclose(file)) ok=false;
    if (ok) ok=!rename(temporary,slot);
    if (ok) memcpy(last_save,memory,save_size); else unlink(temporary);
    return ok;
}
static void release_image(void) { free(last_save); last_save=NULL; }
JNIEXPORT jint JNICALL JNI_METHOD(width)(JNIEnv *e,jclass c) { return width; }
JNIEXPORT jint JNICALL JNI_METHOD(height)(JNIEnv *e,jclass c) { return height; }
JNIEXPORT void JNICALL JNI_METHOD(pointer)(JNIEnv *e,jclass c,jint x,jint y,jboolean down) {
    if (down) { atomic_store(&pen_x,x); atomic_store(&pen_y,y); }
    if (down && !atomic_exchange(&pen_down,true)) atomic_store(&pen_edge,true);
    if (!down) atomic_store(&pen_down,false);
}
