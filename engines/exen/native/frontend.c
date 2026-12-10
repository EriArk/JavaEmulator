// SPDX-License-Identifier: GPL-3.0-only
#include <limits.h>
#include <sys/system_properties.h>
#include <math.h>
#include <zlib.h>
#include <stdint.h>
#include <stdbool.h>
#include <stdatomic.h>
#include <stddef.h>
static int lcd_w = 132, lcd_h = 176;
static atomic_int geometry = (132 << 16) | 176;
static bool open_game(const char *, const char *);
static void close_game(void);
#define W lcd_w
#define H lcd_h
#define RATE 44100
#define FRONTEND_DIRECT_CORE
#define FRONTEND_OPEN_CARTRIDGE open_game
#define FRONTEND_CLOSE_CARTRIDGE close_game
#define FRONTEND_PIXEL_CAPACITY (320 * 320)
#define FRONTEND_XRGB8888
#define CORE_TAG "AbyssExEn"
#define JNI_METHOD(n) Java_io_github_eriark_abyssme_exen_ExenCore_##n
#include "../../handheld/native/frontend.h"

extern bool exen_open(const char *), exen_done(void), exen_restore(const uint8_t *,size_t);
extern void exen_close(void), exen_step(unsigned), exen_key(int,bool);
extern unsigned exen_period(void);
extern const uint32_t *exen_lcd(unsigned *,unsigned *);
extern size_t exen_capacity(void), exen_save(uint8_t *,size_t);

enum { MAX_STATE = 64 << 20, BLOCK = RATE / 60 };
#include "melody.h"
static struct { uint32_t elapsed60, previous; } clock_state;
static const char *identity;
static bool loaded, trace_melodies;

void exen_melody(const uint8_t *bytes, size_t length) {
    if (trace_melodies) {
        __android_log_print(ANDROID_LOG_INFO, CORE_TAG, "playMelody bytes=%zu first=%02x %02x",
                length, length ? bytes[0] : 0, length > 1 ? bytes[1] : 0);
    }
    load_melody(bytes, length);
}
static void render_audio(void) {
    int16_t samples[BLOCK * 2];
    synthesize(samples, BLOCK);
    pcm(samples, BLOCK);
}
static bool write_atomic(const char *file,const char *tmp,const void *data,size_t len) {
    FILE *f = fopen(tmp,"wb");
    if (!f) return false;
    bool ok = fwrite(data,1,len,f)==len && fflush(f)==0 && fsync(fileno(f))==0;
    if (fclose(f)) ok=false;
    if (ok && rename(tmp,file)==0) return true;
    unlink(tmp); return false;
}
bool exen_store_eeprom(const uint8_t *data) { return write_atomic("eeprom.dat","eeprom.tmp",data,2048); }
bool exen_read_eeprom(uint8_t *data) {
    FILE *f=fopen("eeprom.dat","rb");
    if (!f) f=fopen("../../system/eeprom.dat","rb");
    if (!f) { memset(data,0,2048); return exen_store_eeprom(data); }
    bool ok=fread(data,1,2048,f)==2048 && fgetc(f)==EOF; fclose(f);
    return ok && exen_store_eeprom(data);
}
static bool open_game(const char *path,const char *dir) {
    if (chdir(dir)) return false;
    identity=strrchr(dir,'/');
    if (!identity || strlen(++identity)!=64) return false;
    char trace[PROP_VALUE_MAX] = {0};
    __system_property_get("log.tag.AbyssExEn", trace);
    trace_melodies = !strcmp(trace, "DEBUG") || !strcmp(trace, "D");
    if (trace_melodies) __android_log_print(ANDROID_LOG_INFO, CORE_TAG, "Tracing game melody calls");
    clock_state.elapsed60=clock_state.previous=0;
    exen_silence();
    return loaded=exen_open(path);
}
static void close_game(void) { if (loaded) exen_close(); loaded=false; }
static void present(void) {
    unsigned w,h;
    const uint32_t *src=exen_lcd(&w,&h);
    if (!src || !w || !h || w>320 || h>320) return;
    pthread_mutex_lock(&frame_lock);
    for (size_t i=0;i<w*h;i++) {
        uint32_t c=src[i];
        pixels[i]=0xff000000 | (c&255)<<16 | (c&0xff00) | (c>>16&255);
    }
    lcd_w=w; lcd_h=h;
    atomic_store(&geometry,w<<16|h);
    fresh=true;
    pthread_mutex_unlock(&frame_lock);
}
static void run_machine_frame(void) {
    static const int codes[16]={'5','*',-7,-8,'2','8','4','6',-7,'#','1','3','7','9','0',0};
    clock_state.elapsed60+=1000;
    unsigned ms=exen_period();
    while (clock_state.elapsed60>=ms*60) {
        polled_buttons = atomic_load(&buttons) | atomic_exchange(&pressed_since_poll, 0);
        for (unsigned i=0;i<15;i++) {
            unsigned bit=1u<<i;
            if ((polled_buttons^clock_state.previous)&bit) exen_key(codes[i],(polled_buttons&bit)!=0);
        }
        clock_state.previous=polled_buttons;
        exen_step(ms);
        clock_state.elapsed60-=ms*60;
        ms=exen_period();
    }
    present(); render_audio();
    if (exen_done()) atomic_store(&exited,true);
}
JNIEXPORT jint JNICALL JNI_METHOD(geometry)(JNIEnv *env,jclass cls) { return atomic_load(&geometry); }

typedef struct {
    char magic[8], game[64];
    uint32_t display, length, elapsed60, previous;
} Header;
static bool checkpoint(bool save) {
    Header h={0};
    const size_t fields = sizeof(Voice) - offsetof(Voice, length);
    bool ok=false;
    const char *path="slot.exnstate", *tmp="slot.exnstate.tmp";
    if (save) {
        size_t capacity=exen_capacity();
        if (!capacity || capacity>MAX_STATE) return false;
        uint8_t *data=malloc(capacity);
        if (!data) return false;
        memcpy(h.magic,"EXEN-H02",8); memcpy(h.game,identity,64);
        h.display=atomic_load(&geometry); h.length=exen_save(data,capacity);
        h.elapsed60=clock_state.elapsed60; h.previous=clock_state.previous;
        gzFile f=gzopen(tmp,"wb1");
        if (f) {
            ok=h.length && gzwrite(f,&h,sizeof h)==sizeof h && gzwrite(f,&voice.length,fields)==(int)fields
                && gzwrite(f,voice.events,voice.length)==(int)voice.length
                && gzwrite(f,data,h.length)==(int)h.length;
            if (gzclose(f)!=Z_OK) ok=false;
            ok=ok && !rename(tmp,path);
        }
        if (!ok) unlink(tmp);
        free(data);
    } else {
        gzFile f=gzopen(path,"rb");
        if (!f) return false;
        Voice sound = {0};
        bool header_ok = gzread(f,&h,sizeof h)==sizeof h;
        bool legacy = header_ok && !memcmp(h.magic,"EXEN-H01",8);
        bool sound_ok = false;
        if (legacy) {
            // H01 stored 8192 event bytes and the seven fields preceding tempo_ms.
            size_t old_fields = offsetof(Voice, tempo_ms) - offsetof(Voice, length);
            sound.tempo_ms = 15;
            sound_ok = gzread(f,sound.events,8192)==8192 &&
                gzread(f,&sound.length,old_fields)==(int)old_fields && sound.length<=8192;
        } else if (header_ok && !memcmp(h.magic,"EXEN-H02",8)) {
            sound_ok = gzread(f,&sound.length,fields)==(int)fields && sound.length<=UINT16_MAX &&
                gzread(f,sound.events,sound.length)==(int)sound.length;
        }
        if (sound_ok && sound.tempo_ms > 0 && sound.tempo_ms <= 1875 && !memcmp(h.game,identity,64)
                && h.display==(unsigned)atomic_load(&geometry) && h.length>2048 && h.length<=MAX_STATE
                && sound.length<=UINT16_MAX && sound.offset<=sound.length
                && sound.balance <= 255 && sound.volume <= 10455 && h.elapsed60<=60000*60) {
            uint8_t *data=malloc(h.length);
            uint8_t end;
            ok=data && gzread(f,data,h.length)==(int)h.length && gzread(f,&end,1)==0 && gzeof(f)
                && exen_restore(data,h.length);
            free(data);
        }
        gzclose(f);
        if (ok) { voice=sound; clock_state.elapsed60=h.elapsed60; clock_state.previous=h.previous; present(); }
    }
    return ok;
}
JNIEXPORT jboolean JNICALL JNI_METHOD(checkpoint)(JNIEnv *env,jclass cls,jstring dir,jboolean save) {
    pthread_mutex_lock(&core_lock);
    bool ok=loaded && checkpoint(save);
    pthread_mutex_unlock(&core_lock);
    return ok;
}

extern size_t exen_icon(const char *,uint32_t *,size_t);
JNIEXPORT jintArray JNICALL JNI_METHOD(icon)(JNIEnv *env,jclass cls,jstring file) {
    const char *path=(*env)->GetStringUTFChars(env,file,NULL);
    if (!path) return NULL;
    size_t cap=2+512*512;
    uint32_t *buf=malloc(cap*sizeof(*buf));
    size_t n=buf ? exen_icon(path,buf,cap) : 0;
    (*env)->ReleaseStringUTFChars(env,file,path);
    if (n < 2 || n > cap || !buf[0] || buf[0] > 512 || !buf[1] || buf[1] > 512
            || n != 2 + (size_t)buf[0] * buf[1]) n = 0;
    jintArray result=n ? (*env)->NewIntArray(env,n) : NULL;
    if (result) (*env)->SetIntArrayRegion(env,result,0,n,(const jint *)buf);
    free(buf);
    return result;
}
