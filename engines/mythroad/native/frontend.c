// SPDX-License-Identifier: GPL-3.0-only
#include <aaudio/AAudio.h>
#include <jni.h>
#include <android/log.h>
#include <stdbool.h>
#include <stdint.h>
#include <string.h>
#include "skyengine.h"

#define JNI_FN(name) Java_io_github_eriark_abyssme_mythroad_MythroadCore_##name
static AAudioStream *audio;
static bool playing;

static aaudio_data_callback_result_t render(AAudioStream *stream, void *context, void *buffer, int32_t count) {
    (void)stream;
    (void)context;
    memset(buffer, 0, (size_t)count * 2 * sizeof(int16_t));
    skyengine_api_audio_render_s16le(buffer, count);
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

static void close_audio(void) {
    if (audio) {
        AAudioStream_close(audio);
        audio = NULL;
    }
}

static void open_audio(void) {
    if (audio) return;
    AAudioStreamBuilder *builder = NULL;
    if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK) return;
    AAudioStreamBuilder_setUsage(builder, AAUDIO_USAGE_GAME);
    AAudioStreamBuilder_setSampleRate(builder, skyengine_api_audio_sample_rate());
    AAudioStreamBuilder_setChannelCount(builder, 2);
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setDataCallback(builder, render, NULL);
    aaudio_result_t status = AAudioStreamBuilder_openStream(builder, &audio);
    if (status == AAUDIO_OK) status = AAudioStream_requestStart(audio);
    if (status != AAUDIO_OK) {
        __android_log_print(ANDROID_LOG_WARN, "AbyssMythroad", "Audio output: %s", AAudio_convertResultToText(status));
        close_audio();
    }
    AAudioStreamBuilder_delete(builder);
}

JNIEXPORT jboolean JNICALL JNI_FN(start)(JNIEnv *env, jclass cls, jstring file, jstring directory, jint w, jint h) {
    const char *path = (*env)->GetStringUTFChars(env, file, NULL);
    if (!path) return JNI_FALSE;
    const char *work = (*env)->GetStringUTFChars(env, directory, NULL);
    bool ok = work && !skyengine_api_init(w,h) && !skyengine_api_set_work_dir(work)
            && !skyengine_api_start(path, "start.mr", NULL);
    if (work) (*env)->ReleaseStringUTFChars(env, directory, work);
    (*env)->ReleaseStringUTFChars(env, file, path);
    return ok;
}
JNIEXPORT void JNICALL JNI_FN(stop)(JNIEnv *env, jclass cls) {
    playing = false;
    close_audio();
    skyengine_api_destroy();
}
JNIEXPORT void JNICALL JNI_FN(pause)(JNIEnv *env, jclass cls, jboolean paused) {
    playing = !paused;
    if (paused) {
        skyengine_api_pause();
        close_audio();
    } else {
        skyengine_api_resume();
        open_audio();
    }
}
JNIEXPORT void JNICALL JNI_FN(event)(JNIEnv *env, jclass cls, jint type, jint a, jint b) {
    skyengine_api_event(type, a, b);
}
JNIEXPORT jboolean JNICALL JNI_FN(frame)(JNIEnv *env, jclass cls, jintArray target) {
    if (playing && audio && AAudioStream_getState(audio) == AAUDIO_STREAM_STATE_DISCONNECTED) {
        close_audio();
        open_audio();
    }
    if (!skyengine_api_get_screen_dirty()) return JNI_FALSE;
    int count = (*env)->GetArrayLength(env, target);
    if (count != skyengine_api_get_screen_width() * skyengine_api_get_screen_height()) return JNI_FALSE;
    const uint16_t *source = skyengine_api_get_screen_buffer();
    if (!source) return JNI_FALSE;
    jint *out = (*env)->GetIntArrayElements(env, target, NULL);
    if (!out) return JNI_FALSE;
    for (int i=0; i<count; i++) {
        uint32_t p = source[i], r = p >> 11, g = (p >> 5) & 63, b = p & 31;
        out[i] = 0xff000000u | ((r << 3 | r >> 2) << 16) | ((g << 2 | g >> 4) << 8) | (b << 3 | b >> 2);
    }
    (*env)->ReleaseIntArrayElements(env, target, out, 0);
    return JNI_TRUE;
}
JNIEXPORT jboolean JNICALL JNI_FN(exited)(JNIEnv *env, jclass cls) { return !skyengine_api_is_running(); }
JNIEXPORT jstring JNICALL JNI_FN(error)(JNIEnv *env, jclass cls) {
    const char *message = skyengine_api_last_error();
    return message && *message ? (*env)->NewStringUTF(env, message) : NULL;
}
