/* SPDX-License-Identifier: GPL-3.0-only */
#include "runtime.h"

enum { W = 320, H = 240, RATE = 48000 };
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_DIRECT_CORE
#define FRONTEND_XRGB8888
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_gp2x_Gp2xCore_##name
#define CORE_TAG "AbyssGamePark"
#include "../../handheld/native/frontend.h"

static uint32_t image[W*H];
static atomic_uint stylus, analog;

static bool load_image(const char *path) {
    atomic_store(&analog,0);
    atomic_store(&stylus,0);
    return gph_open(path,save_dir);
}
static bool flush_image(void) { return gph_flush(); }
static void release_image(void) { gph_close(); }

static void run_machine_frame(void) {
    static int16_t samples[2*(RATE/60)];
    static const uint8_t bits[15]={13,15,9,8,0,4,2,6,12,14,10,11,16,17,18};
    poll();
    uint32_t mask=0;
    for (unsigned i=0; i<15; ++i) if (polled_buttons&(1u<<i)) mask|=1u<<bits[i];
    if ((mask&5)==5) mask|=2;
    if ((mask&20)==20) mask|=8;
    if ((mask&80)==80) mask|=32;
    if ((mask&65)==65) mask|=128;
    unsigned point=atomic_load(&stylus), axis=atomic_load(&analog);
    gph_touch(point ? (int)(point&65535) : -1, (point>>16)&32767);
    gph_axes((int16_t)axis,(int16_t)(axis>>16));
    if (gph_frame(mask,image,samples)) video(image,W,H,4*W);
    if (gph_done()) {
        if (!gph_flush()) __android_log_print(ANDROID_LOG_ERROR,CORE_TAG,"Could not save game files");
        atomic_store(&exited,true);
    } else pcm(samples,RATE/60);
}

JNIEXPORT void JNICALL JNI_METHOD(pen)(JNIEnv *env,jclass cls,jint x,jint y) {
    unsigned point=x<0 || y<0 ? 0 : 0x80000000u|((unsigned)y<<16)|((unsigned)x&65535);
    atomic_store(&stylus,point);
}
JNIEXPORT void JNICALL JNI_METHOD(axes)(JNIEnv *env,jclass cls,jint x,jint y) {
    atomic_store(&analog,((unsigned)y<<16)|((unsigned)x&65535));
}
JNIEXPORT jboolean JNICALL JNI_METHOD(checkpoint)(JNIEnv *env,jclass cls,jboolean save) {
    pthread_mutex_lock(&core_lock);
    bool ok=running && !atomic_load(&exited) && gph_checkpoint(save);
    if (ok && !save && gph_screen(image)) video(image,W,H,4*W);
    pthread_mutex_unlock(&core_lock);
    return ok;
}
JNIEXPORT jstring JNICALL JNI_METHOD(error)(JNIEnv *env,jclass cls) {
    pthread_mutex_lock(&core_lock);
    const char *text=gph_error();
    jstring result=text && *text ? (*env)->NewStringUTF(env,text) : NULL;
    pthread_mutex_unlock(&core_lock);
    return result;
}
