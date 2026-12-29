/* SPDX-License-Identifier: GPL-3.0-only */
#include <jni.h>
#include "nokia_linux.h"

enum { H = NOKIA_HEIGHT, RATE = NOKIA_RATE, MAX_PIXELS = 854 * H };
static unsigned panel_width;
static bool open_phone(JNIEnv *,const char *,const char *,jbyteArray);
#define W panel_width
#define FRONTEND_PIXEL_CAPACITY MAX_PIXELS
#define FRONTEND_FLASH_IMAGE
#define FRONTEND_IMAGE_WITH_BOOT open_phone
#define FRONTEND_DIRECT_CORE
#define FRONTEND_XRGB8888
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_gp2x_NokiaCore_##name
#define CORE_TAG "AbyssNokia"
#include "../../handheld/native/frontend.h"

static uint32_t image[MAX_PIXELS];
struct change { int key, x, y; bool down; };
static struct change queue[128];
static size_t pending;
static bool overflow;
static pthread_mutex_t input_lock = PTHREAD_MUTEX_INITIALIZER;

static void clear_queue(void) {
    pthread_mutex_lock(&input_lock);
    pending=0;
    overflow=false;
    pthread_mutex_unlock(&input_lock);
}

static bool open_phone(JNIEnv *env,const char *path,const char *saves,jbyteArray launch) {
    if (!saves || !launch) return false;
    jsize size=(*env)->GetArrayLength(env,launch);
    if (size<2 || size>4097) return false;
    char args[4098];
    (*env)->GetByteArrayRegion(env,launch,0,size,(jbyte *)args);
    if ((*env)->ExceptionCheck(env) || memchr(args,0,size)) return false;
    args[size]=0;
    clear_queue();
    if (!nokia_open((unsigned char)args[0],path,args+1,saves)) return false;
    panel_width=nokia_width();
    return true;
}
static bool flush_image(void) { return nokia_flush(); }
static void release_image(void) { nokia_close(); }

static void run_machine_frame(void) {
    static int16_t sound[NOKIA_STEREO_SAMPLES];
    if (atomic_load(&paused)) return;
    pthread_mutex_lock(&input_lock);
    if (overflow) {
        nokia_pause(true);
        nokia_pause(false);
    }
    for (size_t i=0;i<pending;++i) {
        struct change e=queue[i];
        if (e.key) nokia_key(e.key,e.down);
        else nokia_touch(e.x,e.y,e.down);
    }
    overflow=false;
    pending=0;
    pthread_mutex_unlock(&input_lock);
    if (nokia_step(image,MAX_PIXELS,sound,NOKIA_STEREO_SAMPLES)) video(image,W,H,W*4);
    if (!nokia_done()) pcm(sound,RATE/60);
    else {
        if (!nokia_flush()) __android_log_print(ANDROID_LOG_ERROR,CORE_TAG,"Could not save game files");
        atomic_store(&exited,true);
    }
}

JNIEXPORT void JNICALL JNI_METHOD(input)(JNIEnv *env,jclass cls,jint key,jint x,jint y,jboolean down) {
    if (key<0 || key>=323 || atomic_load(&paused)) return;
    pthread_mutex_lock(&input_lock);
    if (pending==sizeof(queue)/sizeof(*queue)) {
        pending=0;
        overflow=true;
    }
    queue[pending++]=(struct change){key,x,y,down};
    pthread_mutex_unlock(&input_lock);
}

JNIEXPORT jboolean JNICALL JNI_METHOD(setPaused)(JNIEnv *env,jclass cls,jboolean value) {
    if (value) atomic_store(&paused,true);
    pthread_mutex_lock(&core_lock);
    if (value) clear_queue();
    bool ok=running && nokia_pause(value);
    if (!value && ok) atomic_store(&paused,false);
    pthread_mutex_unlock(&core_lock);
    return ok;
}
JNIEXPORT jboolean JNICALL JNI_METHOD(checkpoint)(JNIEnv *env,jclass cls,jboolean save) {
    pthread_mutex_lock(&core_lock);
    bool ok=running && !atomic_load(&exited) && nokia_checkpoint(save);
    if (ok && !save) {
        clear_queue();
        if (nokia_screen(image,MAX_PIXELS)) video(image,W,H,W*4);
    }
    pthread_mutex_unlock(&core_lock);
    return ok;
}
JNIEXPORT jstring JNICALL JNI_METHOD(error)(JNIEnv *env,jclass cls) {
    pthread_mutex_lock(&core_lock);
    const char *message=nokia_error();
    jstring result=message && *message ? (*env)->NewStringUTF(env,message) : NULL;
    pthread_mutex_unlock(&core_lock);
    return result;
}
