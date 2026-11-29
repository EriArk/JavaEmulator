/* SPDX-License-Identifier: GPL-3.0-only */
#include <dlfcn.h>
#include <jni.h>
#include <stdint.h>

#define JNI(name) Java_io_github_eriark_abyssme_playdate_PlaydateCore_##name
static void *runtime;
static int (*start)(const char *,const char *), (*status)(void), (*step)(void);
static void (*stop)(void), (*suspend_game)(uint32_t), (*buttons)(uint32_t), (*turn)(float,int);
static void (*last_error)(char*,uint32_t), (*lockstep)(int);
static float (*rate)(void);
static uint32_t (*menu_items)(char*,uint32_t);
static void (*menu_open)(int);
static int (*menu_select)(uint32_t,int);
static uint32_t (*frame)(uint8_t*,uint32_t), (*audio)(int16_t*,uint32_t);

JNIEXPORT jstring JNICALL JNI(open)(JNIEnv *env,jclass cls,jstring path) {
    if (runtime) return NULL;
    const char *file=(*env)->GetStringUTFChars(env,path,NULL);
    if (!file) return NULL;
    runtime=dlopen(file,RTLD_NOW | RTLD_LOCAL);
    (*env)->ReleaseStringUTFChars(env,path,file);
    if (!runtime) return (*env)->NewStringUTF(env,dlerror());
#define LOAD(target,symbol) if (!(target=dlsym(runtime,"crank_" #symbol))) { dlclose(runtime); runtime=NULL; return (*env)->NewStringUTF(env,"Missing Playdate runtime function: " #symbol); }
    LOAD(menu_items,copy_menu) LOAD(menu_open,set_menu_open) LOAD(menu_select,menu_select)
    LOAD(start,start) LOAD(stop,stop) LOAD(status,status) LOAD(suspend_game,set_suspended)
    LOAD(buttons,set_buttons) LOAD(turn,add_crank) LOAD(frame,copy_frame) LOAD(audio,copy_audio)
    LOAD(last_error,last_error) LOAD(step,step) LOAD(lockstep,set_lockstep) LOAD(rate,refresh_rate)
    return NULL;
}
JNIEXPORT jboolean JNICALL JNI(start)(JNIEnv *env,jclass cls,jstring path,jstring data) {
    const char *p=(*env)->GetStringUTFChars(env,path,NULL), *d=(*env)->GetStringUTFChars(env,data,NULL);
    lockstep(1);
    int ok=p && d && start(p,d);
    if (d) (*env)->ReleaseStringUTFChars(env,data,d);
    if (p) (*env)->ReleaseStringUTFChars(env,path,p);
    return ok;
}
JNIEXPORT void JNICALL JNI(stop)(JNIEnv *env,jclass cls) { stop(); }
JNIEXPORT void JNICALL JNI(pause)(JNIEnv *env,jclass cls,jboolean paused) { suspend_game(paused); }
JNIEXPORT void JNICALL JNI(buttons)(JNIEnv *env,jclass cls,jint mask) { buttons(mask); }
JNIEXPORT void JNICALL JNI(turn)(JNIEnv *env,jclass cls,jfloat delta,jboolean docked) { turn(delta,docked); }
JNIEXPORT jint JNICALL JNI(status)(JNIEnv *env,jclass cls) { return status(); }
JNIEXPORT jfloat JNICALL JNI(rate)(JNIEnv *env,jclass cls) { return rate(); }
JNIEXPORT void JNICALL JNI(step)(JNIEnv *env,jclass cls) { step(); }
JNIEXPORT jstring JNICALL JNI(error)(JNIEnv *env,jclass cls) {
    char text[2048]={0}; last_error(text,sizeof(text));
    return (*env)->NewStringUTF(env,text[0]?text:"Playdate runtime stopped");
}
JNIEXPORT jint JNICALL JNI(frame)(JNIEnv *env,jclass cls,jintArray pixels) {
    // The runtime emits grayscale RGBA. These bytes are also Android ARGB ints on ARM64.
    jint *out=(*env)->GetIntArrayElements(env,pixels,NULL);
    if (!out) return 0;
    uint32_t serial=frame((uint8_t*)out,(*env)->GetArrayLength(env,pixels)*4);
    (*env)->ReleaseIntArrayElements(env,pixels,out,0);
    return serial;
}
JNIEXPORT jint JNICALL JNI(audio)(JNIEnv *env,jclass cls,jshortArray samples) {
    jshort *out=(*env)->GetShortArrayElements(env,samples,NULL);
    if (!out) return 0;
    uint32_t n=audio(out,(*env)->GetArrayLength(env,samples));
    (*env)->ReleaseShortArrayElements(env,samples,out,0); return n;
}
JNIEXPORT jstring JNICALL JNI(menu)(JNIEnv *env,jclass cls) {
    char text[32768]={0};
    menu_items(text,sizeof(text));
    return (*env)->NewStringUTF(env,text);
}
JNIEXPORT void JNICALL JNI(menuOpen)(JNIEnv *env,jclass cls,jboolean value) { menu_open(value); }
JNIEXPORT void JNICALL JNI(select)(JNIEnv *env,jclass cls,jint id,jint value) { menu_select(id,value); }
