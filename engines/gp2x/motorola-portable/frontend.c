/* SPDX-License-Identifier: GPL-3.0-only */
#include "handset.h"
extern unsigned moto_width(void);
static unsigned W=320, H=240;
enum { RATE=48000 };
#define FRONTEND_PIXEL_CAPACITY (320*240)
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_DIRECT_CORE
#define FRONTEND_XRGB8888
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_moto_MotoCore_##name
#define CORE_TAG "AbyssMotorola"
#include "../../handheld/native/frontend.h"

static uint32_t image[FRONTEND_PIXEL_CAPACITY];
static bool load_image(const char *path) {
    if (!save_dir || !moto_open(path,save_dir)) return false;
    W=moto_width();
    H=FRONTEND_PIXEL_CAPACITY/W;
    return true;
}
static bool flush_image(void) { return moto_flush(); }
static void release_image(void) { moto_close(); }

static void run_machine_frame(void) {
    static int16_t samples[2*(RATE/60)];
    if (atomic_load(&paused)) return;
    if (moto_frame(0,image,samples)) video(image,W,H,4*W);
    if (moto_done()) {
        if (!moto_flush()) __android_log_print(ANDROID_LOG_ERROR,CORE_TAG,"Could not save game files");
        atomic_store(&exited,true);
    } else pcm(samples,RATE/60);
}

JNIEXPORT void JNICALL JNI_METHOD(key)(JNIEnv *env,jclass cls,jint symbol,jboolean down) {
    pthread_mutex_lock(&core_lock);
    moto_key(symbol,down);
    pthread_mutex_unlock(&core_lock);
}
JNIEXPORT void JNICALL JNI_METHOD(pen)(JNIEnv *env,jclass cls,jint x,jint y) {
    pthread_mutex_lock(&core_lock);
    moto_touch(x,y);
    pthread_mutex_unlock(&core_lock);
}
JNIEXPORT jboolean JNICALL JNI_METHOD(cancel)(JNIEnv *env,jclass cls) {
    pthread_mutex_lock(&core_lock);
    moto_cancel();
    bool ok=moto_flush();
    pthread_mutex_unlock(&core_lock);
    return ok;
}
JNIEXPORT jboolean JNICALL JNI_METHOD(checkpoint)(JNIEnv *env,jclass cls,jboolean save) {
    pthread_mutex_lock(&core_lock);
    bool ok=running && !atomic_load(&exited) && moto_checkpoint(save);
    if (ok && !save) {
        moto_cancel();
        if (moto_screen(image)) video(image,W,H,4*W);
    }
    pthread_mutex_unlock(&core_lock);
    return ok;
}
JNIEXPORT jstring JNICALL JNI_METHOD(error)(JNIEnv *env,jclass cls) {
    pthread_mutex_lock(&core_lock);
    const char *text=moto_error();
    jstring result=text && *text ? (*env)->NewStringUTF(env,text) : NULL;
    pthread_mutex_unlock(&core_lock);
    return result;
}
